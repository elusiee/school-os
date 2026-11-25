#!/usr/bin/env bash
# Mocked tests for recovery-target naming and Docker label validation.
# Docker CLI is stubbed: no container, volume or Azure resource is touched.
set -Eeuo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
BIN="$TMP/bin"; mkdir -p "$BIN"
cat > "$BIN/docker" <<'STUB'
#!/usr/bin/env bash
args="$*"
if [[ "$args" == *"Labels"* ]]; then
  [[ "${TEST_LABELS:-}" == "none" ]] && { printf '\n'; exit 0; }
  case "$args" in
    *"recovery.created-by"*) printf 'backup-dr\n' ;;
    *"recovery.role"*) printf '%s\n' "${TEST_ROLE:-pitr}" ;;
    *) printf '%s\n' "${TEST_FLAG:-true}" ;;
  esac
  exit 0
fi
if [[ "$args" == *"NetworkSettings.Networks"* ]]; then printf '%s\n' "${TEST_NETWORKS:-so-recovery-net}"; exit 0; fi
if [[ "$args" == *"PortBindings"* ]]; then printf '%s\n' "${TEST_PORTS:-null}"; exit 0; fi
if [[ "$args" == *"range .Mounts"* ]]; then printf '%s\n' "${TEST_MOUNTS:-volume:so-recovery-db:/var/lib/postgresql/18/docker}"; exit 0; fi
if [[ "$1" == "container" && "$2" == "inspect" ]] || [[ "$1" == "volume" && "$2" == "inspect" ]]; then exit 0; fi
if [[ "$args" == *"mount-ok"* ]]; then printf 'mount-ok\n'; exit 0; fi
exit 0
STUB
cat > "$BIN/id" <<'STUB'
#!/usr/bin/env bash
[[ "$1" == "-u" ]] && { printf '0\n'; exit 0; }
exec /usr/bin/id "$@"
STUB
chmod +x "$BIN"/*
export PATH="$BIN:$PATH"
# shellcheck source=backup-lib.sh
source "$HERE/backup-lib.sh"

fails=0
ok(){ echo "PASS  $*"; }
bad(){ echo "FAIL  $*"; fails=$((fails+1)); }
check(){
  local label="$1" expect="$2"; shift 2
  set +e
  ( "$@" ) >/dev/null 2>&1
  local rc=$?
  set -e
  if { [[ "$expect" == pass && $rc -eq 0 ]] || [[ "$expect" == fail && $rc -ne 0 ]]; }; then
    ok "$label"
  else
    bad "$label rc=$rc"
  fi
}

check "recovery name accepted" pass backup_recovery_name_ok so-recovery-pitr
check "production volume name rejected" fail backup_recovery_name_ok school-mgt-database-data
check "arbitrary name rejected" fail backup_recovery_name_ok my-volume
check "live volume refused" fail backup_refuse_live_volume school-mgt-backend-data
check "labelled pitr volume accepted" pass backup_validate_recovery_volume so-recovery-pitr pitr
TEST_LABELS=none check "unlabelled volume rejected" fail backup_validate_recovery_volume so-recovery-pitr pitr
TEST_ROLE=files check "wrong role rejected" fail backup_validate_recovery_volume so-recovery-pitr pitr
TEST_FLAG=false check "wrong recovery flag rejected" fail backup_validate_recovery_volume so-recovery-pitr pitr
TEST_ROLE=logical-db check "labelled logical container accepted" pass backup_validate_recovery_container so-recovery-logical logical-db
TEST_MOUNTS='volume:school-mgt-database-data:/var/lib/postgresql/18/docker' check "live volume mount rejected" fail backup_validate_recovery_container so-recovery-logical logical-db
TEST_MOUNTS='volume:so-recovery-db:/tmp' check "missing PGDATA mount rejected" fail backup_validate_recovery_container so-recovery-logical logical-db
TEST_MOUNTS='bind:/host/path:/var/lib/postgresql/18/docker' check "bind mount rejected" fail backup_validate_recovery_container so-recovery-logical logical-db
TEST_NETWORKS='school-mgt-network' check "production network rejected" fail backup_validate_recovery_container_isolation so-recovery-logical
TEST_PORTS='{"5432/tcp":[{"HostIp":"0.0.0.0","HostPort":"5432"}]}' check "published port rejected" fail backup_validate_recovery_container_isolation so-recovery-logical
TEST_ROLE=logical-db check "isolated network and no ports accepted" pass backup_validate_recovery_container_isolation so-recovery-logical

echo "NOTE: mocked Docker only; real container/volume inspection not performed."
if [[ $fails -eq 0 ]]; then echo "ALL RECOVERY TARGET MOCK TESTS PASSED"; else echo "FAILURES: $fails"; fi
exit "$fails"
