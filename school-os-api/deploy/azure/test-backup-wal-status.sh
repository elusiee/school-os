#!/usr/bin/env bash
# Mocked tests for backup-wal-status.sh scenarios. Azure/PostgreSQL are mocked;
# the freshness logic is the real script under test.
set -Eeuo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"; export TMP
BIN="$TMP/bin"; mkdir -p "$BIN"
APP="$TMP/app"; mkdir -p "$APP"
printf 'BACKUP_ROOT=%s\nPGBACKREST_STANZA=school\nBACKUP_MAX_WAL_AGE_MINUTES=5\nBACKUP_WAL_ALERT_MINUTES=4\n' "$TMP" > "$APP/.env.backup"
printf 'IMAGE_REF=ghcr.io/example/app@sha256:%064d\n' 0 > "$APP/.env.deploy"
printf 'POSTGRES_USER=postgres\nDB_ADMIN_USERNAME=postgres\nDB_USERNAME=school_app\nINIT_ADMIN_DB_USERNAME=admin_app\n' > "$APP/.env.database"
printf 'DB_USERNAME=school_app\nDB_PASSWORD=x\nADMIN_DB_USERNAME=admin_app\nADMIN_DB_PASSWORD=y\n' > "$APP/.env.runtime"
printf 'BESZEL_HUB_URL=http://100.113.111.23:8090\nBESZEL_AGENT_KEY=ssh-ed25519-test\nBESZEL_AGENT_TOKEN=test\n' > "$APP/.env.monitoring"
printf '# compose\n' > "$APP/docker-compose.yml"
printf '# overlay\n' > "$APP/docker-compose.backup.yml"

cat > "$BIN/chown" <<'STUB'
#!/usr/bin/env bash
exit 0
STUB
cat > "$BIN/docker" <<'STUB'
#!/usr/bin/env bash
args="$*"
if [[ "$args" == *"SELECT coalesce(last_archived_wal"* ]]; then
  [[ "${TEST_SCENARIO:-}" == "unavailable" ]] && { echo "connection refused" >&2; exit 1; }
  printf '%s\n' "$TEST_WAL_ROW"
  exit 0
fi
if [[ "$args" == *"SHOW data_directory"* ]]; then printf '/var/lib/postgresql/18/docker\n'; exit 0; fi
if [[ "$args" == *"archive_status"* ]]; then printf '%s\n' "${TEST_BACKLOG:-0}"; exit 0; fi
exit 0
STUB
chmod +x "$BIN"/*

fails=0
ok(){ echo "PASS  $*"; }; bad(){ echo "FAIL  $*"; fails=$((fails+1)); }
now="$(date -u +%s)"
fmt(){ date -u -d "@$1" +'%Y-%m-%d %H:%M:%S+00'; }
run(){
  set +e
  PATH="$BIN:$PATH" APP_DIR="$APP" TEST_SCENARIO="$1" TEST_WAL_ROW="$2" TEST_BACKLOG="${3:-0}" \
    BACKUP_MAX_WAL_AGE_MINUTES=5 BACKUP_WAL_ALERT_MINUTES=4 \
    bash "$HERE/backup-wal-status.sh" check > "$TMP/out" 2>&1
  RC=$?
  set -e
}
walgood="000000010000000000000001|$(fmt $((now-60)))|000000010000000000000000|epoch|0|10"
walstale="000000010000000000000001|$(fmt $((now-3600)))|000000010000000000000000|epoch|0|10"
walfail="000000010000000000000001|$(fmt $((now-7200)))|000000010000000000000002|$(fmt $((now-60)))|2|10"
walnone="|epoch||epoch|0|0"

run healthy "$walgood" 0; [[ $RC -eq 0 ]] && grep -q 'healthy' "$TMP/out" && ok "healthy archive accepted" || bad "healthy rejected: $(cat "$TMP/out")"
run stale "$walstale" 0; [[ $RC -ne 0 ]] && grep -q 'STALE' "$TMP/out" && ok "stale archive detected" || bad "stale accepted"
run failed "$walfail" 0; [[ $RC -ne 0 ]] && grep -q 'FAILURE' "$TMP/out" && ok "failed archive detected" || bad "failed accepted"
run failed-check "$walfail" 0
grep -q '^last_attempt_wal=000000010000000000000002$' "$TMP/wal-status.txt" \
  && ok "inferred last attempt uses failed WAL, not archived WAL" || bad "last attempt still mislabelled"
run none "$walnone" 0; [[ $RC -ne 0 ]] && grep -q 'NEVER' "$TMP/out" && ok "no archive ever detected" || bad "no-archive accepted"
run unavailable "$walgood" 0; [[ $RC -ne 0 ]] && grep -q 'UNAVAILABLE' "$TMP/out" && ok "monitoring source unavailable detected" || bad "unavailable source accepted"
run backlog "$walgood" 5; [[ $RC -ne 0 ]] && grep -q 'backlog' "$TMP/out" && ok "archive backlog detected" || bad "backlog accepted"

# Misleading successful check with stale WAL: central status says fresh, real WAL is stale.
printf 'last_wal_epoch=%s\nlast_wal_id=stale-check\n' "$(date -u +%s)" > "$APP/backup-status.txt"
run misleading "$walstale" 0
[[ $RC -ne 0 ]] && grep -q 'STALE' "$TMP/out" \
  && ok "successful check timestamp does not mask stale WAL" || bad "misleading check accepted"

echo
if [[ $fails -eq 0 ]]; then echo "ALL WAL MONITOR TESTS PASSED"; else echo "FAILURES: $fails"; fi
exit "$fails"
