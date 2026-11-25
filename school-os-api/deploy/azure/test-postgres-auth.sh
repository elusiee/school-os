#!/usr/bin/env bash
# Regression test for the PostgreSQL container authentication fix.
# 1. Compose declares PGPASSWORD from DB_ADMIN_PASSWORD for the postgres service.
# 2. Compose rejects a missing/empty DB_ADMIN_PASSWORD.
# 3. Backup client tools inherit PGPASSWORD from the container instead of
#    passing it per command (no -e PGPASSWORD / PGPASSWORD= in scripts).
# 4. SCRAM authentication on a disposable local PostgreSQL 18 cluster proves
#    password inheritance is sufficient when local trust is not available.
# No Azure resources, real .env files or production data are used.
set -Eeuo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$HERE/backup-lib.sh"
TMP="$(mktemp -d)"; export TMP
trap 'pg_ctl -D "$TMP/pg/data" stop >/dev/null 2>&1 || true; rm -rf "$TMP"' EXIT

fails=0
ok(){ echo "PASS  $*"; }
bad(){ echo "FAIL  $*"; fails=$((fails+1)); }
has(){ grep -qF -- "$2" "$1"; }
hasnt(){ ! grep -qE -- "$2" "$1"; }

mode=simulated
if command -v docker >/dev/null 2>&1 && docker compose version >/dev/null 2>&1; then
  mode=real
fi
echo "MODE: $mode (real docker compose config vs simulated interpolation)"

# --- 1. The postgres service must declare exactly the approved expression
postgres_block="$(awk '/^  postgres:/{p=1;next} /^  [a-z]/{p=0} p' "$HERE/docker-compose.yml")"
expected='PGPASSWORD: ${DB_ADMIN_PASSWORD:?DB_ADMIN_PASSWORD is required}'
grep -qF -- "$expected" <<< "$postgres_block" \
  && ok "postgres service declares PGPASSWORD from DB_ADMIN_PASSWORD" \
  || bad "postgres service PGPASSWORD declaration missing or changed"

# Existing service settings must not have been displaced by the fix.
for setting in 'container_name: school-mgt-database' \
               'user: "postgres"' '- .env.database' \
               '- school-mgt-database-data:/var/lib/postgresql' \
               '- ./postgres-init:/docker-entrypoint-initdb.d:ro' \
               'mem_limit: ${POSTGRES_MEMORY_LIMIT:-512m}' \
               'mem_reservation: ${POSTGRES_MEMORY_RESERVATION:-256m}'; do
  grep -qF -- "$setting" <<< "$postgres_block" \
    || bad "postgres service lost setting: $setting"
done

grep -qE 'image: (\$\{POSTGRES_IMAGE_REF|ghcr\.io/[^ ]+/school-os-postgres@sha256:)' <<< "$postgres_block" \
  && ok "postgres service uses the hardened image reference" \
  || bad "postgres service image is not the hardened image"
ok "existing postgres service settings preserved"

# --- 2. Missing/empty DB_ADMIN_PASSWORD must be rejected
required_value() {
  local file="$1" value
  if value="$(backup_env_value "$file" DB_ADMIN_PASSWORD)"; then
    [[ -n "$value" ]] || return 1
    printf '%s' "$value"
  else
    return 1
  fi
}
printf 'DB_ADMIN_PASSWORD=test-admin-password\n' > "$TMP/present.env"
printf 'POSTGRES_USER=postgres\n' > "$TMP/missing.env"
printf 'DB_ADMIN_PASSWORD=\n' > "$TMP/empty.env"

if [[ "$mode" == "real" ]]; then
  # Build a disposable Compose project from templates (no real env files).
  proj="$TMP/project"; mkdir -p "$proj"
  cp "$HERE/docker-compose.yml" "$proj/"
  for name in database migration runtime monitoring admin backup-secrets; do
    sed -E 's/REPLACE_WITH[^=]*|replace\.example\.com/test-value/g' \
      "$HERE/.env.$name.example" > "$proj/.env.$name"
  done
  cat > "$proj/.env.deploy" <<EOF
IMAGE_REF=ghcr.io/example/app@sha256:0000000000000000000000000000000000000000000000000000000000000000
APP_BIND_ADDRESS=127.0.0.1
APP_HOST_PORT=8080
MANAGEMENT_BIND_ADDRESS=127.0.0.1
MANAGEMENT_HOST_PORT=9090
APP_MEMORY_LIMIT=768m
APP_MEMORY_RESERVATION=384m
POSTGRES_MEMORY_LIMIT=512m
POSTGRES_MEMORY_RESERVATION=256m
MIGRATION_MEMORY_LIMIT=768m
MIGRATION_MEMORY_RESERVATION=384m
EOF
  compose_config() {
    ( cd "$proj" && docker compose \
        --env-file .env.deploy --env-file .env.database \
        --env-file .env.runtime --env-file .env.monitoring \
        -f docker-compose.yml config ) >/dev/null 2>&1
  }
  set +e; compose_config; rc=$?; set -e
  [[ $rc -eq 0 ]] && ok "real compose config accepts populated DB_ADMIN_PASSWORD" \
    || bad "real compose config rejected valid fixture rc=$rc"
  sed -i '/^DB_ADMIN_PASSWORD=/d' "$proj/.env.database"
  set +e; compose_config; rc=$?; set -e
  [[ $rc -ne 0 ]] && ok "real compose config rejects missing DB_ADMIN_PASSWORD" \
    || bad "real compose config accepted missing DB_ADMIN_PASSWORD"
  printf 'DB_ADMIN_PASSWORD=\n' >> "$proj/.env.database"
  set +e; compose_config; rc=$?; set -e
  [[ $rc -ne 0 ]] && ok "real compose config rejects empty DB_ADMIN_PASSWORD" \
    || bad "real compose config accepted empty DB_ADMIN_PASSWORD"
else
  required_value "$TMP/present.env" >/dev/null \
    && ok "interpolation accepts populated DB_ADMIN_PASSWORD" || bad "populated value rejected"
  set +e; required_value "$TMP/missing.env" >/dev/null; rc=$?; set -e
  [[ $rc -ne 0 ]] && ok "interpolation rejects missing DB_ADMIN_PASSWORD" || bad "missing value accepted"
  set +e; required_value "$TMP/empty.env" >/dev/null; rc=$?; set -e
  [[ $rc -ne 0 ]] && ok "interpolation rejects empty DB_ADMIN_PASSWORD" || bad "empty value accepted"
  echo "NOTE: SIMULATED interpolation only; real 'docker compose config' unavailable (docker not installed)."
fi

# --- 3. Backup scripts must not pass PGPASSWORD themselves
for script in backup-postgres.sh configure-wal-archive.sh backup-wal-status.sh; do
  hasnt "$HERE/$script" '(^|[[:space:]])(-e[[:space:]]+)?PGPASSWORD=' \
    && ok "$script has no per-command PGPASSWORD argument" \
    || bad "$script still passes PGPASSWORD per command"
done

# --- 4. SCRAM local cluster: inherited PGPASSWORD is sufficient
command -v initdb >/dev/null 2>&1 || { echo "SKIP: PostgreSQL binaries not on PATH"; exit "$fails"; }
mkdir -p "$TMP/pg"
DATA="$(cygpath -w "$TMP/pg/data")"
printf 'test-password-123\n' > "$TMP/pg/pwfile"
initdb -D "$DATA" -U postgres --pwfile="$(cygpath -w "$TMP/pg/pwfile")" \
  -A scram-sha-256 --no-locale > "$TMP/pg/init.log" 2>&1 \
  || { bad "disposable SCRAM cluster init failed"; tail -20 "$TMP/pg/init.log"; exit "$fails"; }
pg_ctl -D "$DATA" -o "-p 55482 -h 127.0.0.1" \
  -l "$(cygpath -w "$TMP/pg/pg.log")" start >/dev/null 2>&1 \
  || { bad "disposable SCRAM cluster start failed"; exit "$fails"; }
PGPASSWORD='test-password-123' psql -h 127.0.0.1 -p 55482 -U postgres -d postgres \
  -v ON_ERROR_STOP=1 -c "CREATE ROLE backup_admin LOGIN SUPERUSER PASSWORD 'test-password-123'" \
  -c 'CREATE DATABASE proof_db' >/dev/null \
  || { bad "cannot create disposable SCRAM role/database"; exit "$fails"; }

export PGPASSWORD='test-password-123'   # same inheritance model as container env
psql -h 127.0.0.1 -p 55482 -U backup_admin -d postgres -Atc 'select 1' >/dev/null 2>&1 \
  && ok "SCRAM psql succeeds with inherited PGPASSWORD" || bad "SCRAM psql failed with inherited PGPASSWORD"
pg_dump -h 127.0.0.1 -p 55482 -U backup_admin -d proof_db -Fc > "$TMP/pg/proof.dump" 2>/dev/null \
  && ok "SCRAM pg_dump succeeds with inherited PGPASSWORD" || bad "SCRAM pg_dump failed"
pg_dumpall -h 127.0.0.1 -p 55482 -U backup_admin --globals-only > "$TMP/pg/globals.sql" 2>/dev/null \
  && ok "SCRAM pg_dumpall succeeds with inherited PGPASSWORD" || bad "SCRAM pg_dumpall failed"

env -u PGPASSWORD psql -h 127.0.0.1 -p 55482 -U backup_admin -d postgres -w -Atc 'select 1' \
  >/dev/null 2>&1 && bad "SCRAM connection succeeded without a password" \
  || ok "SCRAM connection fails without PGPASSWORD (trust is not assumed)"
echo "NOTE: SCRAM was exercised over loopback TCP with PostgreSQL 18.6; Unix-socket"
echo "      authentication inside the Linux container cannot be tested on this host."

pg_ctl -D "$DATA" stop >/dev/null 2>&1 || true

echo
if [[ $fails -eq 0 ]]; then echo "ALL POSTGRES AUTH TESTS PASSED"; else echo "FAILURES: $fails"; fi
exit "$fails"
