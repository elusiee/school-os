#!/usr/bin/env bash
# Mocked backup-monitor.sh test: the monitor must refresh WAL status from the
# real pg_stat_archiver timestamp, keep a continuously archived stream healthy
# across repeated runs, and detect a stale stream even when files are fresh.
set -Eeuo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"; export TMP
BIN="$TMP/bin"; mkdir -p "$BIN"
APP="$TMP/app"; mkdir -p "$APP"
ROOT="$TMP/backups"; mkdir -p "$ROOT"

printf 'BACKUP_ROOT=%s\nPGBACKREST_STANZA=school\nBACKUP_MAX_WAL_AGE_MINUTES=5\nBACKUP_WAL_ALERT_MINUTES=4\n' "$ROOT" > "$APP/.env.backup"
printf 'IMAGE_REF=ghcr.io/example/app@sha256:%064d\n' 0 > "$APP/.env.deploy"
printf 'POSTGRES_USER=postgres\nDB_ADMIN_USERNAME=postgres\nDB_USERNAME=school_app\nINIT_ADMIN_DB_USERNAME=admin_app\n' > "$APP/.env.database"
printf 'DB_USERNAME=school_app\nDB_PASSWORD=x\nADMIN_DB_USERNAME=admin_app\nADMIN_DB_PASSWORD=y\n' > "$APP/.env.runtime"
printf 'BESZEL_HUB_URL=http://100.113.111.23:8090\nBESZEL_AGENT_KEY=ssh-ed25519-test\nBESZEL_AGENT_TOKEN=test\n' > "$APP/.env.monitoring"
printf '# base\n' > "$APP/docker-compose.yml"
printf '# overlay\n' > "$APP/docker-compose.backup.yml"

cat > "$BIN/chown" <<'STUB'
#!/usr/bin/env bash
exit 0
STUB
cat > "$BIN/docker" <<'STUB'
#!/usr/bin/env bash
args="$*"
if [[ "$args" == *"SELECT coalesce(last_archived_wal"* ]]; then
  [[ "${TEST_UNAVAILABLE:-0}" == "1" ]] && { echo "connection refused" >&2; exit 1; }
  printf '%s\n' "$TEST_WAL_ROW"
  exit 0
fi
if [[ "$args" == *"SHOW data_directory"* ]]; then printf '/var/lib/postgresql/18/docker\n'; exit 0; fi
if [[ "$args" == *"archive_status"* ]]; then printf '0\n'; exit 0; fi
exit 0
STUB
chmod +x "$BIN"/*
export PATH="$BIN:$PATH"

fails=0
ok(){ echo "PASS  $*"; }
bad(){ echo "FAIL  $*"; }
run(){
  set +e
  PATH="$BIN:$PATH" APP_DIR="$APP" TEST_WAL_ROW="$1" \
    bash "$HERE/backup-monitor.sh" > "$TMP/out" 2>&1
  RC=$?
  set -e
}
now="$(date -u +%s)"
fmt(){ date -u -d "@$1" +'%Y-%m-%d %H:%M:%S+00'; }
# Seed all non-WAL categories as fresh, but seed WAL as STALE.
for kind in physical logical files upload-logical upload-files; do
  BACKUP_ROOT="$ROOT" BACKUP_ENV="$APP/.env.backup" "$HERE/backup-status.sh" \
    update "$kind" "$kind-1" "$ROOT" "$now"
done
printf 'last_wal_epoch=%s\nlast_wal_id=stale\n' "$((now-7200))" >> "$ROOT/backup-status.txt"

archived="$(fmt "$((now-10))")"
fresh="000000010000000000000001|$archived||epoch|0|1"
run "$fresh"
[[ $RC -eq 0 ]] && grep -q 'backup monitoring OK' "$TMP/out" \
  && ok "monitor refreshes fresh WAL and passes" || bad "fresh WAL rejected: $(cat "$TMP/out")"
actual_epoch="$(date -u -d "$archived" +%s)"
recorded="$(grep -E '^last_wal_epoch=' "$ROOT/backup-status.txt" | cut -d= -f2)"
[[ "$recorded" == "$actual_epoch" ]] \
  && ok "central WAL epoch is pg_stat_archiver time, not monitor time" \
  || bad "WAL epoch $recorded != archive epoch $actual_epoch"

# A second consecutive run with a newer archive must also be healthy.
archived2="$(fmt "$((now-5))")"
run "000000010000000000000002|$archived2||epoch|0|2"
[[ $RC -eq 0 ]] && ok "continuously archived WAL stays healthy across repeated runs" \
  || bad "repeated run failed: $(cat "$TMP/out")"

# Stale real WAL must fail even though the files backup is fresh.
stale="$(fmt "$((now-7200))")"
run "000000010000000000000001|$stale||epoch|0|1"
[[ $RC -ne 0 ]] && grep -q 'WAL archive STALE' "$TMP/out" \
  && ok "stale WAL detected despite fresh files backup" || bad "stale WAL accepted"

echo
if [[ $fails -eq 0 ]]; then echo "ALL BACKUP MONITOR TESTS PASSED"; else echo "FAILURES: $fails"; fi
exit "$fails"
