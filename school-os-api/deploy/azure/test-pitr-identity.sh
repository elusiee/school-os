#!/usr/bin/env bash
# Regression test for the PITR container identity check. The production block is
# EXTRACTED from backup-pitr.sh and executed against a stubbed docker command, so
# a regression in the actual implementation is caught. No container is started.
set -Eeuo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"; export TMP
BIN="$TMP/bin"; mkdir -p "$BIN"

# Extract the real identity-check code (from the docker command through the
# success log line). Do not reimplement the parsing here.
awk '/^identity_out="\$\(docker run/{p=1} p{print} /PITR container effective identity/{p=0}' \
  "$HERE/backup-pitr.sh" > "$TMP/identity-check.sh"
if [[ ! -s "$TMP/identity-check.sh" ]]; then
  echo "FAIL could not extract identity check from backup-pitr.sh"
  exit 1
fi

cat > "$BIN/docker" <<'STUB'
#!/usr/bin/env bash
args="$*"
if [[ "$args" == *"id -u; id -g"* ]]; then
  # Mirrors the real command's two-line output; %b lets the fixtures inject LF
  # or CRLF exactly as a container/transport would emit them.
  printf '%b' "$TEST_IDENTITY"
  exit 0
fi
exit 1
STUB
chmod +x "$BIN/docker"
: > "$TMP/empty.env"; chmod 0600 "$TMP/empty.env"

cat > "$TMP/run-identity.sh" <<EOF
#!/usr/bin/env bash
set -Eeuo pipefail
source "$HERE/backup-lib.sh"
PG_RUNTIME_UID=70
PG_RUNTIME_GID=70
BACKUP_ENV="$TMP/empty.env"
SECRETS_ENV="$TMP/empty.env"
IMAGE="test-image"
BACKREST_CONFIG="/etc/pgbackrest/pgbackrest.conf"
source "$TMP/identity-check.sh"
EOF

fails=0
ok(){ echo "PASS  $*"; }
bad(){ echo "FAIL  $*"; fails=$((fails+1)); }
run_identity(){
  local label="$1" expect="$2" identity="$3" rc
  set +e
  PATH="$BIN:$PATH" TEST_IDENTITY="$identity" bash "$TMP/run-identity.sh" \
    > "$TMP/out" 2>&1
  rc=$?
  set -e
  if { [[ "$expect" == pass && $rc -eq 0 ]] || [[ "$expect" == fail && $rc -ne 0 ]]; }; then
    ok "$label"
  else
    bad "$label (rc=$rc): $(tr '\n' ' ' < "$TMP/out" | cut -c1-200)"
  fi
}

run_identity "UID 70 / GID 70 (LF) passes" pass '70\n70\n'
run_identity "UID 70 / GID 70 (CRLF) passes" pass '70\r\n70\r\n'
run_identity "UID 70 / GID 71 fails" fail '70\n71\n'
run_identity "UID 71 / GID 70 fails" fail '71\n70\n'
run_identity "missing UID fails" fail '\n70\n'
run_identity "missing GID fails" fail '70\n'
run_identity "malformed UID fails" fail 'seventy\n70\n'
run_identity "malformed GID fails" fail '70\nnot-a-gid\n'
run_identity "extra identity line fails" fail '70\n70\n70\n'

echo
if [[ $fails -eq 0 ]]; then echo "ALL PITR IDENTITY REGRESSION TESTS PASSED"; else echo "FAILURES: $fails"; fi
exit "$fails"
