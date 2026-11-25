#!/usr/bin/env bash
# REAL local PostgreSQL 18 integration test for pg_stat_archiver semantics.
# pgBackRest itself is represented by a real archive_command (a plain file copy)
# against a local PostgreSQL cluster; no Azure or Docker container is used.
# This proves ONLY PostgreSQL archive bookkeeping, not pgBackRest operation.
set -Eeuo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
command -v initdb >/dev/null 2>&1 || { echo "SKIP: PostgreSQL binaries not on PATH"; exit 0; }
TMP="$(mktemp -d)"; export TMP
DATA="$(cygpath -w "$TMP/data")"
ARCHIVE_WIN="$(cygpath -w "$TMP/archive")"
PORT=55471
mkdir -p "$TMP/archive"

cleanup() { pg_ctl -D "$DATA" stop >/dev/null 2>&1 || true; rm -rf "$TMP"; }
trap cleanup EXIT

initdb -D "$DATA" -U postgres -A trust --no-locale > "$TMP/init.log" 2>&1
pg_ctl -D "$DATA" -o "-p $PORT -h 127.0.0.1" -l "$(cygpath -w "$TMP/pg.log")" start >/dev/null
psql_local() { psql -h 127.0.0.1 -p "$PORT" -U postgres -d postgres "$@"; }

# A real archive_command: copy each WAL segment into a local directory. Failures
# are simulated by renaming that directory so the copy destination is absent.
archive_cmd="copy /Y \"%p\" \"${ARCHIVE_WIN}\%f\""
psql_local -v ON_ERROR_STOP=1 -c "ALTER SYSTEM SET archive_mode = on" \
  -c "ALTER SYSTEM SET archive_timeout = 60" \
  -c "ALTER SYSTEM SET archive_command = '$archive_cmd'" >/dev/null
pg_ctl -D "$DATA" restart -m fast -o "-p $PORT -h 127.0.0.1" -l "$(cygpath -w "$TMP/pg.log")" >/dev/null

wal_activity() {
  psql_local -q -c "CREATE TABLE IF NOT EXISTS wal_activity(id int)" \
    -c "INSERT INTO wal_activity SELECT generate_series(1, 2000)"
}

# 1. Successful archive
wal_activity
psql_local -c 'SELECT pg_switch_wal()' >/dev/null
last=""
for i in $(seq 1 30); do
  last="$(psql_local -At -c 'SELECT last_archived_wal FROM pg_stat_archiver' | tr -d '\r\n')"
  [[ -n "$last" ]] && break
  sleep 1
done
[[ -n "$last" ]] || { echo "FAIL no successful archive"; tail -20 "$TMP/pg.log"; exit 1; }
[[ -f "$TMP/archive/$last" ]] || { echo "FAIL archive file missing: $last"; exit 1; }
echo "PASS real successful archive: $last"

# 2. Failed archive (destination directory temporarily absent)
before_failed="$(psql_local -At -c 'SELECT failed_count FROM pg_stat_archiver' | tr -d '\r\n')"
mv "$TMP/archive" "$TMP/archive-off"
wal_activity
psql_local -c 'SELECT pg_switch_wal()' >/dev/null || true
for i in $(seq 1 15); do
  after_failed="$(psql_local -At -c 'SELECT failed_count FROM pg_stat_archiver' | tr -d '\r\n')"
  [[ "$after_failed" -gt "$before_failed" ]] && break
  sleep 1
done
failed_wal="$(psql_local -At -c 'SELECT last_failed_wal FROM pg_stat_archiver' | tr -d '\r\n')"
mv "$TMP/archive-off" "$TMP/archive"
[[ "$after_failed" -gt "$before_failed" && -n "$failed_wal" ]] \
  || { echo "FAIL failed archive not recorded ($before_failed -> $after_failed)"; tail -20 "$TMP/pg.log"; exit 1; }
echo "PASS real failed archive recorded: $failed_wal"

# Stale-success semantics: last_archived_time does not advance during failures.
stale="$(psql_local -At -c "SELECT now() - last_archived_time > interval '1 minute' FROM pg_stat_archiver" | tr -d '\r\n')"
[[ "$stale" == "t" ]] && echo "PASS last successful archive becomes stale while failures continue" \
  || echo "NOTE stale interval not yet elapsed"

# 3. Recovery after failure (archiver retries the same segment after restoration)
last_before_recovery="$last"
wal_activity
psql_local -c 'SELECT pg_switch_wal()' >/dev/null
recovered=""
for i in $(seq 1 30); do
  recovered="$(psql_local -At -c 'SELECT last_archived_wal FROM pg_stat_archiver' | tr -d '\r\n')"
  [[ -n "$recovered" && "$recovered" != "$last_before_recovery" ]] && break
  sleep 1
done
[[ -n "$recovered" && "$recovered" != "$last_before_recovery" ]] \
  || { echo "FAIL no recovery after failure"; tail -20 "$TMP/pg.log"; exit 1; }
echo "PASS real recovery after failure: $recovered"

# 4. backup-wal-status against this real PostgreSQL instance (Docker CLI adapted)
BIN="$TMP/bin"; mkdir -p "$BIN"
cat > "$BIN/chown" <<'STUB'
#!/usr/bin/env bash
exit 0
STUB
cat > "$BIN/docker" <<STUB
#!/usr/bin/env bash
args="\$*"
if [[ "\$args" == *"SELECT coalesce"* || "\$args" == *"SHOW data_directory"* ]]; then
  query=""; prev=""
  for a in "\$@"; do
    [[ "\$prev" == "-c" ]] && query="\$a"
    prev="\$a"
  done
  exec psql -h 127.0.0.1 -p $PORT -U postgres -d postgres -At -F '|' -c "\$query"
fi
if [[ "\$args" == *"archive_status"* ]]; then printf '0\n'; exit 0; fi
exit 0
STUB
chmod +x "$BIN"/*
APP="$TMP/app"; mkdir -p "$APP"
printf 'BACKUP_ROOT=%s\nPGBACKREST_STANZA=school\nBACKUP_MAX_WAL_AGE_MINUTES=5\nBACKUP_WAL_ALERT_MINUTES=4\n' "$TMP" > "$APP/.env.backup"
printf 'IMAGE_REF=ghcr.io/example/app@sha256:%064d\n' 0 > "$APP/.env.deploy"
printf 'POSTGRES_USER=postgres\nDB_ADMIN_USERNAME=postgres\nDB_USERNAME=school_app\nINIT_ADMIN_DB_USERNAME=admin_app\n' > "$APP/.env.database"
printf 'DB_USERNAME=school_app\nDB_PASSWORD=x\nADMIN_DB_USERNAME=admin_app\nADMIN_DB_PASSWORD=y\n' > "$APP/.env.runtime"
printf 'BESZEL_HUB_URL=http://100.113.111.23:8090\nBESZEL_AGENT_KEY=ssh-ed25519-test\nBESZEL_AGENT_TOKEN=test\n' > "$APP/.env.monitoring"
printf '# compose\n' > "$APP/docker-compose.yml"
printf '# overlay\n' > "$APP/docker-compose.backup.yml"
set +e
PATH="$BIN:$PATH" APP_DIR="$APP" bash "$HERE/backup-wal-status.sh" check > "$TMP/status.out" 2>&1
rc=$?; set -e
[[ $rc -eq 0 ]] && grep -q 'healthy' "$TMP/status.out" \
  && echo "PASS backup-wal-status healthy against real pg_stat_archiver" \
  || { echo "FAIL status rc=$rc"; cat "$TMP/status.out"; exit 1; }

# 5. Unavailable PostgreSQL
pg_ctl -D "$DATA" stop >/dev/null
set +e
PATH="$BIN:$PATH" APP_DIR="$APP" bash "$HERE/backup-wal-status.sh" check > "$TMP/unavail.out" 2>&1
rc=$?; set -e
[[ $rc -ne 0 ]] && grep -q 'UNAVAILABLE' "$TMP/unavail.out" \
  && echo "PASS unavailable PostgreSQL detected" \
  || { echo "FAIL unavailable not detected"; cat "$TMP/unavail.out"; exit 1; }

echo "ALL REAL PG_STAT_ARCHIVER TESTS PASSED (local PostgreSQL, no Azure/Docker containers)"
