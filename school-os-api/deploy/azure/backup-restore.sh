#!/usr/bin/env bash
# Restore an encrypted-only published backup set into an ISOLATED target.
# Production container, volume and database names are refused. Globals are
# restored first, then both school databases. All plaintext is verified and
# securely removed before any success is reported.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
SET_DIR=""
TARGET_CONTAINER=""
SOURCE_DB=""
GPG_HOME=""
TARGET_PREFIX="so_recovery_"
DB_ADMIN_USER=""
DB_ADMIN_DATABASE="postgres"
DO_GLOBALS=0
while [[ $# -gt 0 ]]; do
  case "$1" in
    --set) SET_DIR="$2"; shift 2 ;;
    --target-container) TARGET_CONTAINER="$2"; shift 2 ;;
    --source-db) SOURCE_DB="$2"; shift 2 ;;
    --gpg-home) GPG_HOME="$2"; shift 2 ;;
    --target-prefix) TARGET_PREFIX="$2"; shift 2 ;;
    --db-admin) DB_ADMIN_USER="$2"; shift 2 ;;
    --db-admin-db) DB_ADMIN_DATABASE="$2"; shift 2 ;;
    --globals) DO_GLOBALS=1; shift ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done
[[ -n "$SET_DIR" && -n "$TARGET_CONTAINER" && -n "$SOURCE_DB" && -n "$GPG_HOME" ]] \
  || { echo "usage: backup-restore.sh --set DIR --target-container so-recovery-<name> --source-db school_db|school_admin_db|all|globals --gpg-home DIR [--target-prefix so_recovery_] [--db-admin NAME]" >&2; exit 2; }

# The target cluster's bootstrap superuser may be named something other than
# "postgres". Read the configured administrator from .env.database unless the
# caller supplies --db-admin (for an isolated target with a different name).
if [[ -z "$DB_ADMIN_USER" ]]; then
  if [[ -f "$APP_DIR/.env.database" && ! -L "$APP_DIR/.env.database" ]]; then
    DB_ADMIN_USER="$(backup_db_admin_user "$APP_DIR")"
    DB_ADMIN_DATABASE="$(backup_db_admin_database "$APP_DIR")"
  else
    backup_die "cannot determine the target administrator; pass --db-admin NAME"
  fi
fi
[[ "$DB_ADMIN_USER" =~ ^[A-Za-z0-9_]+$ ]] \
  || backup_die "invalid database administrator name: '$DB_ADMIN_USER'"
[[ "$DB_ADMIN_DATABASE" =~ ^[A-Za-z0-9_]+$ ]] \
  || backup_die "invalid maintenance database name: '$DB_ADMIN_DATABASE'"

backup_recovery_name_ok "$TARGET_CONTAINER" \
  || { echo "recovery target container must match so-recovery-<name>" >&2; exit 2; }
[[ "$TARGET_PREFIX" =~ ^so_recovery_[a-z0-9_]*$ ]] \
  || { echo "target database prefix must match ^so_recovery_[a-z0-9_]*$" >&2; exit 2; }
case "$SOURCE_DB" in
  school_db|school_admin_db|globals|all) ;;
  *) echo "invalid source: $SOURCE_DB" >&2; exit 2 ;;
esac
backup_require_root
backup_require_commands docker gpg grep cut mktemp rm sha256sum
backup_validate_recovery_container "$TARGET_CONTAINER" logical-db
backup_validate_recovery_container_isolation "$TARGET_CONTAINER"
[[ -d "$SET_DIR" && ! -L "$SET_DIR" ]] || backup_die "set directory missing or symlink"
[[ -d "$GPG_HOME" && ! -L "$GPG_HOME" ]] || backup_die "recovery keyring missing or symlink"
manifest="$SET_DIR/manifest.txt"

# Published sets contain encrypted artifacts only; verify exactly what exists.
VERIFY_ENCRYPTED_ONLY=1 backup_verify_manifest "$manifest"

plaintext_dir="$(mktemp -d "$SET_DIR/.restore.XXXXXX")" || backup_die "cannot create protected restore directory"
chmod 0700 "$plaintext_dir" || backup_die "cannot secure restore directory"
secure_remove() {
  local f
  for f in "$@"; do
    [[ -e "$f" ]] || continue
    if command -v shred >/dev/null 2>&1; then
      shred -u "$f" 2>/dev/null || rm -f "$f"
    else
      rm -f "$f"
    fi
  done
  # Directory removal is handled once by the EXIT trap, not between restores.
}
trap 'secure_remove "$plaintext_dir"/*' EXIT

decrypt_artifact() {
  local source="$1" name="$2" plain expected
  plain="$plaintext_dir/$name"
  [[ -f "$source" && ! -L "$source" ]] || backup_die "encrypted artifact missing: $source"
  GNUPGHOME="$GPG_HOME" gpg --batch --yes --decrypt --output "$plain" "$source" \
    || backup_die "decryption failed for $name (recovery key missing or artifact corrupt)"
  chmod 0600 "$plain" || backup_die "cannot protect decrypted artifact $name"
  expected="$(grep -E "^FILE_${name}_SHA256=" "$manifest" | head -n 1 | cut -d= -f2-)"
  [[ -n "$expected" ]] || backup_die "manifest has no plaintext checksum for $name"
  [[ "$(sha256sum "$plain" | awk '{print $1}')" == "$expected" ]] \
    || backup_die "decrypted checksum mismatch for $name"
  printf '%s\n' "$plain"
}

verify_dump() {
  local file="$1" name="$2" listing
  [[ -s "$file" ]] || backup_die "empty dump for $name"
  if command -v pg_restore >/dev/null 2>&1; then
    listing="$(pg_restore --list "$file" 2>&1)" \
      || backup_die "pg_restore --list failed for $name: $listing"
    grep -q 'ARCHIVE \|TABLE \|DATABASE ' <<< "$listing" \
      || backup_die "dump format check failed for $name"
  else
    docker exec -i "$TARGET_CONTAINER" pg_restore --list < "$file" >/dev/null \
      || backup_die "pg_restore --list failed for $name"
  fi
}

verify_globals() {
  local file="$1"
  [[ -s "$file" ]] || backup_die "empty globals backup"
  grep -Eq '^CREATE ROLE ' "$file" || backup_die "globals backup has no CREATE ROLE statements"
  grep -Eq '^--.*PostgreSQL database cluster dump' "$file" || true
}

restore_globals() {
  local plain filtered
  plain="$(decrypt_artifact "$SET_DIR/globals.sql.gpg" globals)"
  verify_globals "$plain"
  # The target cluster already has its bootstrap superuser (which may be named
  # anything). Recreating it would abort an otherwise valid globals restore.
  filtered="$plaintext_dir/globals-filtered.sql"
  awk -v skip="$DB_ADMIN_USER" \
      '$0 ~ ("^(CREATE|ALTER) ROLE " skip "(;| |$)") { next } { print }' \
      "$plain" > "$filtered" || backup_die "cannot filter globals backup"
  chmod 0600 "$filtered" || backup_die "cannot protect filtered globals"
  docker exec -i "$TARGET_CONTAINER" psql -v ON_ERROR_STOP=1 -U "$DB_ADMIN_USER" -d "$DB_ADMIN_DATABASE" < "$filtered" \
    || backup_die "globals restore failed (roles and grants must be restored first)"
  secure_remove "$plain" "$filtered"
}

restore_database() {
  local source="$1" target="$2" plain exists
  [[ "$target" =~ ^so_recovery_[a-z0-9_]+$ ]] \
    || backup_die "target database must match ^so_recovery_[a-z0-9_]+$: $target"
  exists="$(docker exec -i "$TARGET_CONTAINER" psql -At -U "$DB_ADMIN_USER" -d "$DB_ADMIN_DATABASE" \
    -c "SELECT 1 FROM pg_database WHERE datname = '$target'" | tr -d '\r\n')"
  if [[ "$exists" != "1" ]]; then
    docker exec -i "$TARGET_CONTAINER" psql -v ON_ERROR_STOP=1 -U "$DB_ADMIN_USER" -d "$DB_ADMIN_DATABASE" \
      -c "CREATE DATABASE $target" >/dev/null || backup_die "cannot create isolated target database $target"
  fi
  plain="$(decrypt_artifact "$SET_DIR/${source}.dump.gpg" "$source")"
  verify_dump "$plain" "$source"
  docker exec -i "$TARGET_CONTAINER" pg_restore --clean --if-exists --no-owner \
    --username "$DB_ADMIN_USER" --dbname "$target" < "$plain" \
    || backup_die "pg_restore into $target failed"
  secure_remove "$plain"
}

if [[ "$SOURCE_DB" == "all" ]]; then
  DO_GLOBALS=1
fi

if [[ "$DO_GLOBALS" -eq 1 || "$SOURCE_DB" == "globals" ]]; then
  restore_globals
fi
if [[ "$SOURCE_DB" == "globals" ]]; then
  echo "Global roles and grants restored into isolated target $TARGET_CONTAINER."
  exit 0
fi

if [[ "$SOURCE_DB" == "all" ]]; then
  restore_database school_db "${TARGET_PREFIX}school_db"
  restore_database school_admin_db "${TARGET_PREFIX}school_admin_db"
  echo "Both databases restored into isolated target $TARGET_CONTAINER with prefix $TARGET_PREFIX."
else
  restore_database "$SOURCE_DB" "${TARGET_PREFIX}${SOURCE_DB}"
  echo "Database $SOURCE_DB restored into isolated target ${TARGET_PREFIX}${SOURCE_DB}."
fi
echo "Validate schemas, roles, grants, tenant isolation and application health before any further step."
