#!/usr/bin/env bash
# Independent daily logical backups of both School OS databases and globals.
# Result: verified, encrypted, published backup set plus manifest. Upload is a
# separate, mandatory step that fails the whole backup when it fails.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
COMPOSE_FILE="$APP_DIR/docker-compose.yml"
DATABASE_ENV="$APP_DIR/.env.database"
BACKUP_ENV="$APP_DIR/.env.backup"
BACKUP_CONTAINER=school-mgt-database
DATABASES=(school_db school_admin_db)

backup_require_root
backup_require_commands docker grep sed awk wc head cp mv mkdir chmod chown mktemp date gpg

[[ -f "$COMPOSE_FILE" && ! -L "$COMPOSE_FILE" ]] \
  || backup_die "Compose file is missing or a symlink: $COMPOSE_FILE"
[[ -f "$DATABASE_ENV" && ! -L "$DATABASE_ENV" ]] \
  || backup_die "Database env file is missing or a symlink: $DATABASE_ENV"
[[ -f "$BACKUP_ENV" && ! -L "$BACKUP_ENV" ]] \
  || backup_die "Backup env file is missing or a symlink: $BACKUP_ENV"
[[ -x "$AZURE_DIR/backup-upload.sh" ]] || backup_die "backup-upload.sh is missing or not executable"
[[ -x "$AZURE_DIR/backup-status.sh" ]] || backup_die "backup-status.sh is missing or not executable"

backup_lock "${BACKUP_LOCK:-/run/school-os-deploy.lock}" "logical backup"

BACKUP_ROOT="$(backup_require_env "$BACKUP_ENV" BACKUP_ROOT 'backup config')"
GPG_RECIPIENT="$(backup_require_env "$BACKUP_ENV" BACKUP_GPG_RECIPIENT 'backup config')"
DB_ADMIN_USERNAME="$(backup_require_env "$DATABASE_ENV" DB_ADMIN_USERNAME 'database config')"
DB_ADMIN_PASSWORD="$(backup_require_env "$DATABASE_ENV" DB_ADMIN_PASSWORD 'database config')"
DB_MIGRATION_USERNAME="$(backup_require_env "$DATABASE_ENV" DB_MIGRATION_USERNAME 'database config')"
DB_RUNTIME_USERNAME="$(backup_require_env "$DATABASE_ENV" DB_USERNAME 'database config')"
[[ -n "$DB_ADMIN_PASSWORD" ]] || backup_die "DB_ADMIN_PASSWORD is empty"

compose() {
  docker compose --env-file "$DATABASE_ENV" -f "$COMPOSE_FILE" "$@"
}

container_status="$(docker inspect --format '{{.State.Status}}' "$BACKUP_CONTAINER" 2>/dev/null || true)"
[[ "$container_status" == "running" ]] \
  || backup_die "PostgreSQL container $BACKUP_CONTAINER is not running (status: '$container_status')"
container_health="$(docker inspect --format '{{.State.Health.Status}}' "$BACKUP_CONTAINER" 2>/dev/null || true)"
[[ "$container_health" == "healthy" ]] \
  || backup_die "PostgreSQL container $BACKUP_CONTAINER is not healthy (status: '$container_health')"

# Validate credentials and both target databases inside the container. The
# password already exists in the container environment; it is never passed on
# a command line or printed here.
admin_privileges="$(compose exec -T "$BACKUP_CONTAINER" psql -At -F '|' -U "$DB_ADMIN_USERNAME" -d postgres \
  -c 'SELECT rolsuper, rolcanlogin FROM pg_roles WHERE rolname = current_user' | tr -d '\r\n')"
IFS='|' read -r admin_super admin_login <<< "$admin_privileges"
[[ "$admin_login" == "t" ]] || backup_die "DB_ADMIN_USERNAME cannot log in"
[[ "$admin_super" == "t" ]] \
  || backup_die "DB_ADMIN_USERNAME is not a superuser; pg_dumpall --globals-only requires superuser privileges"
for role in "$DB_MIGRATION_USERNAME" "$DB_RUNTIME_USERNAME"; do
  [[ "$role" =~ ^[A-Za-z0-9_]+$ ]] || backup_die "invalid role name in configuration: $role"
  role_exists="$(compose exec -T "$BACKUP_CONTAINER" psql -At -U "$DB_ADMIN_USERNAME" -d postgres \
    -c "SELECT 1 FROM pg_roles WHERE rolname = '$role'" | tr -d '\r\n')"
  [[ "$role_exists" == "1" ]] || backup_die "expected role does not exist: $role"
done
for db in "${DATABASES[@]}"; do
  if ! compose exec -T "$BACKUP_CONTAINER" psql -v ON_ERROR_STOP=1 \
       -U "$DB_ADMIN_USERNAME" -d "$db" -Atc 'select 1' >/dev/null; then
    backup_die "cannot connect to database $db with the configured administrator credentials"
  fi
done

pg_version="$(compose exec -T "$BACKUP_CONTAINER" psql -Atc 'show server_version' | tr -d '\r\n')" \
  || backup_die "cannot read PostgreSQL server version"
[[ "$pg_version" =~ ^[0-9]+(\.[0-9]+)*$ ]] || backup_die "unexpected PostgreSQL version: '$pg_version'"

backup_id="$(backup_random_id)"
work_dir="$BACKUP_ROOT/.work.$backup_id"
final_dir="$BACKUP_ROOT/$backup_id"
mkdir -p "$work_dir" || backup_die "cannot create work directory $work_dir"
chmod 0700 "$work_dir" || backup_die "cannot secure work directory $work_dir"

cleanup() {
  [[ -d "$work_dir" ]] && rm -rf "$work_dir"
}
trap cleanup EXIT

manifest="$work_dir/manifest.txt"
: > "$manifest" || backup_die "cannot create manifest"
backup_manifest_add "$manifest" BACKUP_KIND logical
backup_manifest_add "$manifest" BACKUP_ID "$backup_id"
backup_manifest_add "$manifest" UTC "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
backup_manifest_add "$manifest" POSTGRES_VERSION "$pg_version"
backup_manifest_add "$manifest" DATABASES "${DATABASES[*]}"
backup_manifest_add "$manifest" BACKUP_STATUS running

# Custom-format dumps, one per database. These are independent snapshots, not
# one atomic cross-database snapshot; pgBackRest provides cluster-level PITR.
for db in "${DATABASES[@]}"; do
  dump="$work_dir/${db}.dump"
  if ! compose exec -T "$BACKUP_CONTAINER" pg_dump --format=custom --no-owner \
       --username "$DB_ADMIN_USERNAME" --dbname "$db" > "$dump"; then
    backup_die "pg_dump failed for $db"
  fi
  [[ -s "$dump" ]] || backup_die "empty dump for $db"
  if ! compose exec -T "$BACKUP_CONTAINER" pg_restore --list < "$dump" >/dev/null; then
    backup_die "pg_restore --list failed for $db dump"
  fi
  backup_manifest_add_file "$manifest" "$db" "$dump"
done

# Cluster globals including roles.
globals="$work_dir/globals.sql"
if ! compose exec -T "$BACKUP_CONTAINER" pg_dumpall --globals-only \
     --username "$DB_ADMIN_USERNAME" > "$globals"; then
  backup_die "pg_dumpall --globals-only failed"
fi
[[ -s "$globals" ]] || backup_die "empty globals backup"
for role in "$DB_ADMIN_USERNAME" "$DB_MIGRATION_USERNAME" "$DB_RUNTIME_USERNAME"; do
  grep -Eq "CREATE ROLE ${role};" "$globals" \
    || backup_die "globals backup does not contain expected role: $role"
done
backup_manifest_add_file "$manifest" globals "$globals"

backup_manifest_add "$manifest" BACKUP_STATUS complete
backup_verify_manifest "$manifest"

# Encrypt every finished artifact; only encrypted files are published/uploaded.
encrypted=()
for file in "$work_dir"/*.dump "$work_dir"/globals.sql; do
  [[ -f "$file" ]] || continue
  backup_encrypt "$file" "${file}.gpg" "$GPG_RECIPIENT"
  encrypted+=("$(basename "${file}.gpg")")
  safe_name="enc_$(basename "$file" | tr '.' '_')"
  backup_manifest_add_file "$manifest" "$safe_name" "${file}.gpg"
done
backup_manifest_add "$manifest" ENCRYPTED_FILES "${encrypted[*]}"

mkdir -p "$final_dir" || backup_die "cannot create final backup directory $final_dir"
chmod 0750 "$final_dir" || backup_die "cannot secure final backup directory"
for file in "$manifest" "${encrypted[@]/#/$work_dir/}"; do
  backup_atomic_publish "$file" "$final_dir/$(basename "$file")" empuci 0640
done

# Upload is mandatory: a failed remote copy means a failed backup.
APP_DIR="$APP_DIR" BACKUP_ENV="$BACKUP_ENV" BACKUP_SET_DIR="$final_dir" BACKUP_SKIP_LOCK=1 \
  "$AZURE_DIR/backup-upload.sh" || backup_die "upload failed for backup set $backup_id"

"$AZURE_DIR/backup-status.sh" update logical "$backup_id" "$final_dir" \
  || backup_die "cannot record logical backup status"

backup_log "logical backup complete: $backup_id"
printf '%s\n' "$final_dir"
