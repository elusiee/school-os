#!/usr/bin/env bash
# Mocked verification of backup-offline.sh drive checks. Azure and physical
# devices are mocked; the real verify_drive_mount() function text is exercised.
set -Eeuo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"; export TMP
BIN="$TMP/bin"; mkdir -p "$BIN"
DRIVE_MOUNT="$TMP/drive"; SET_DIR="$TMP/set"; mkdir -p "$DRIVE_MOUNT" "$SET_DIR"
printf data > "$SET_DIR/payload.gpg"
sed -n '/^verify_drive_mount()/,/^}/p' "$HERE/backup-offline.sh" > "$TMP/fn.sh"

cat > "$BIN/mountpoint" <<'STUB'
#!/usr/bin/env bash
[[ "${TEST_SCENARIO:-}" == "ordinary-dir" ]] && exit 1
exit 0
STUB
cat > "$BIN/findmnt" <<'STUB'
#!/usr/bin/env bash
if [[ "${@: -1}" == "/" ]]; then printf '/dev/sda1\n'; exit 0; fi
case "${TEST_SCENARIO:-}" in
  root-fs) printf '/dev/sda1 ext4\n' ;;
  unknown-fs) printf '/dev/sdb1 tmpfs\n' ;;
  *) printf '/dev/sdb1 ext4\n' ;;
esac
exit 0
STUB
cat > "$BIN/lsblk" <<'STUB'
#!/usr/bin/env bash
printf 'part\n'
STUB
cat > "$BIN/df" <<'STUB'
#!/usr/bin/env bash
if [[ "${TEST_SCENARIO:-}" == "full" ]]; then printf 'Filesystem 1024-blocks Used Available Capacity Mounted on\n/dev/sdb1 100 90 10 90%% %s\n' "$DRIVE_MOUNT"
else printf 'Filesystem 1024-blocks Used Available Capacity Mounted on\n/dev/sdb1 100 1 9999999 1%% %s\n' "$DRIVE_MOUNT"; fi
STUB
cat > "$BIN/du" <<'STUB'
#!/usr/bin/env bash
printf '100\t%s\n' "$SET_DIR"
STUB
chmod +x "$BIN"/*
export PATH="$BIN:$PATH"

backup_die(){ echo "backup: $*" >&2; exit 2; }
# shellcheck source=/dev/null
source "$TMP/fn.sh"

fails=0
run_case(){
  local scenario="$1" expect="$2"
  set +e
  (
    TEST_SCENARIO="$scenario" DRIVE_MOUNT="$DRIVE_MOUNT" SET_DIR="$SET_DIR" verify_drive_mount
  ) > "$TMP/out" 2>&1
  local rc=$?
  set -e
  if { [[ "$expect" == pass && $rc -eq 0 ]] || [[ "$expect" == fail && $rc -ne 0 ]]; }; then
    echo "PASS  $scenario ($expect)"
  else
    echo "FAIL  $scenario rc=$rc: $(cat "$TMP/out")"; fails=$((fails+1))
  fi
}
run_case valid pass
run_case ordinary-dir fail
run_case root-fs fail
run_case unknown-fs fail
run_case full fail

echo "NOTE: mocked only; no real block device, mount, free-space or Azure copy was tested."
if [[ $fails -eq 0 ]]; then echo "ALL OFFLINE DRIVE MOCK TESTS PASSED"; else echo "FAILURES: $fails"; fi
exit "$fails"
