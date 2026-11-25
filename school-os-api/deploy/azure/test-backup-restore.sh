#!/usr/bin/env bash
# Real (not mocked) restore test: creates two disposable local PostgreSQL 18
# clusters, publishes an encrypted-only backup set, then restores both
# databases plus globals through backup-restore.sh into the second cluster.
# Docker CLI is adapted to the local cluster; pg_dump/pg_restore/psql are real.
set -Eeuo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$HERE/backup-lib.sh"

command -v initdb >/dev/null 2>&1 || { echo "SKIP: PostgreSQL binaries not on PATH"; exit 0; }
TMP="$(mktemp -d)"
SRC_PORT=55451; DST_PORT=55452
export TMP
BIN="$TMP/bin"; mkdir -p "$BIN"
GNUPGHOME="$TMP/gnupg"; mkdir -p "$GNUPGHOME"; chmod 0700 "$GNUPGHOME"; export GNUPGHOME
SRC_DATA="$(cygpath -w "$TMP/src")"; DST_DATA="$(cygpath -w "$TMP/dst")"

cleanup() {
  initdb_bin="$(command -v pg_ctl || true)"
  [[ -n "$initdb_bin" ]] && {
    "$initdb_bin" -D "$SRC_DATA" stop >/dev/null 2>&1 || true
    "$initdb_bin" -D "$DST_DATA" stop >/dev/null 2>&1 || true
  }
  rm -rf "$TMP"
}
trap cleanup EXIT

gpg --batch --pinentry-mode loopback --passphrase '' \
    --quick-generate-key 'Backup Test <backup@example.test>' rsa2048 encrypt never >/dev/null 2>&1
RECIPIENT="$(gpg --list-keys --with-colons 2>/dev/null | awk -F: '/^fpr/{print $10; exit}')"
[[ -n "$RECIPIENT" ]] || { echo "FAIL: cannot create test GPG key"; exit 1; }

initdb -D "$SRC_DATA" -U postgres -A trust --no-locale > "$TMP/init-src.log" 2>&1
initdb -D "$DST_DATA" -U postgres -A trust --no-locale > "$TMP/init-dst.log" 2>&1
pg_ctl -D "$SRC_DATA" -o "-p $SRC_PORT -h 127.0.0.1" -l "$(cygpath -w "$TMP/src.log")" start >/dev/null
pg_ctl -D "$DST_DATA" -o "-p $DST_PORT -h 127.0.0.1" -l "$(cygpath -w "$TMP/dst.log")" start >/dev/null

psql_src() { psql -h 127.0.0.1 -p "$SRC_PORT" -U postgres "$@"; }
psql_dst() { psql -h 127.0.0.1 -p "$DST_PORT" -U postgres "$@"; }

psql_src -d postgres -c "CREATE ROLE app_migrate LOGIN" -c "CREATE ROLE app_runtime LOGIN" >/dev/null
psql_src -d postgres -c "CREATE DATABASE school_db" -c "CREATE DATABASE school_admin_db" >/dev/null
psql_src -d school_db -c "CREATE TABLE proof_school(value text)" \
  -c "INSERT INTO proof_school VALUES ('school-a'),('school-b')" >/dev/null
psql_src -d school_admin_db -c "CREATE TABLE proof_admin(value text)" \
  -c "INSERT INTO proof_admin VALUES ('admin-a')" >/dev/null

set="$TMP/set"; mkdir -p "$set"
pg_dump -h 127.0.0.1 -p "$SRC_PORT" -U postgres -Fc -d school_db > "$set/school_db.dump"
pg_dump -h 127.0.0.1 -p "$SRC_PORT" -U postgres -Fc -d school_admin_db > "$set/school_admin_db.dump"
pg_dumpall -h 127.0.0.1 -p "$SRC_PORT" -U postgres --globals-only > "$set/globals.sql"
manifest="$set/manifest.txt"; : > "$manifest"
backup_manifest_add "$manifest" BACKUP_KIND logical
backup_manifest_add "$manifest" BACKUP_ID test-restore
backup_manifest_add "$manifest" UTC "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
backup_manifest_add "$manifest" DATABASES 'school_db school_admin_db'
for pair in 'school_db:school_db.dump' 'school_admin_db:school_admin_db.dump' 'globals:globals.sql'; do
  name="${pair%%:*}"; file="${pair##*:}"
  backup_manifest_add_file "$manifest" "$name" "$set/$file"
  backup_encrypt "$set/$file" "$set/$file.gpg" "$RECIPIENT"
  safe="enc_$(basename "$file" | tr '.' '_')"
  backup_manifest_add_file "$manifest" "$safe" "$set/$file.gpg"
  shred -u "$set/$file"
done
backup_manifest_add "$manifest" ENCRYPTED_FILES 'school_db.dump.gpg school_admin_db.dump.gpg globals.sql.gpg'
backup_manifest_add "$manifest" BACKUP_STATUS complete

cat > "$BIN/id" <<'STUB'
#!/usr/bin/env bash
[[ "$1" == "-u" ]] && { printf '0\n'; exit 0; }
exec /usr/bin/id "$@"
STUB
cat > "$BIN/docker" <<'STUB'
#!/usr/bin/env bash
args="$*"
if [[ "$args" == *".Labels"* ]]; then
  case "$args" in
    *"recovery.created-by"*) printf 'backup-dr\n' ;;
    *"recovery.role"*) printf 'logical-db\n' ;;
    *) printf 'true\n' ;;
  esac
  exit 0
fi
if [[ "$args" == *"NetworkSettings.Networks"* ]]; then printf 'so-recovery-net\n'; exit 0; fi
if [[ "$args" == *"PortBindings"* ]]; then printf 'null\n'; exit 0; fi
if [[ "$args" == *"range .Mounts"* ]]; then
  printf 'volume:so-recovery-db:/var/lib/postgresql/18/docker\n'
  exit 0
fi
if [[ "$1" == "container" && "$2" == "inspect" ]] || [[ "$1" == "volume" && "$2" == "inspect" ]]; then
  exit 0
fi
cmd=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    exec|-i|-T|so-recovery-logical|school-mgt-database) shift ;;
    psql|pg_restore) cmd="$1"; shift; break ;;
    *) shift ;;
  esac
done
case "$cmd" in
  psql) exec psql -h 127.0.0.1 -p "$TEST_PGPORT" -U postgres "$@" ;;
  pg_restore) exec pg_restore -h 127.0.0.1 -p "$TEST_PGPORT" -U postgres "$@" ;;
  *) exit 0 ;;
esac
STUB
chmod +x "$BIN"/*

set +e
PATH="$BIN:$PATH" TEST_PGPORT="$DST_PORT" bash "$HERE/backup-restore.sh" \
  --set "$set" --gpg-home "$GNUPGHOME" --target-container so-recovery-logical \
  --source-db all --target-prefix so_recovery_ --db-admin postgres > "$TMP/restore.log" 2>&1
rc=$?
set -e
if [[ $rc -ne 0 ]]; then echo "FAIL restore rc=$rc"; cat "$TMP/restore.log"; exit 1; fi
echo "PASS encrypted-only restore completed with rc=0"

school_rows="$(psql_dst -At -d so_recovery_school_db -c 'SELECT count(*) FROM proof_school')"
admin_rows="$(psql_dst -At -d so_recovery_school_admin_db -c 'SELECT count(*) FROM proof_admin')"
roles="$(psql_dst -At -d postgres -c "SELECT count(*) FROM pg_roles WHERE rolname IN ('app_migrate','app_runtime')")"
[[ "$school_rows" == "2" ]] && echo "PASS school_db restored with 2 rows" || { echo "FAIL school rows=$school_rows"; exit 1; }
[[ "$admin_rows" == "1" ]] && echo "PASS school_admin_db restored with 1 row" || { echo "FAIL admin rows=$admin_rows"; exit 1; }
[[ "$roles" == "2" ]] && echo "PASS global roles restored" || { echo "FAIL roles=$roles"; exit 1; }
echo "ALL REAL RESTORE TESTS PASSED"
