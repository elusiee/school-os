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
# Also exercise the real ancestry helpers from backup-lib.sh.
# shellcheck source=/dev/null
source "$HERE/backup-lib.sh"
# Treat all mocked /dev paths as real block devices so the REAL ancestry loop
# in backup_physical_disk_of is exercised by every scenario.
backup_is_block_device() { [[ "$1" == /dev/* ]]; }

cat > "$BIN/mountpoint" <<'STUB'
#!/usr/bin/env bash
[[ "${TEST_SCENARIO:-}" == "ordinary-dir" ]] && exit 1
exit 0
STUB
cat > "$BIN/findmnt" <<'STUB'
#!/usr/bin/env bash
last="${@: -1}"
if [[ "$last" == "/" ]]; then printf '/dev/sda1\n'; exit 0; fi
case "${TEST_SCENARIO:-}" in
  root-fs)        printf '/dev/sda1 ext4\n' ;;
  root-descendant) printf '/dev/sda2 ext4\n' ;;
  crypt-mapper)   printf '/dev/mapper/backup-luks ext4\n' ;;
  unknown-fs)     printf '/dev/sdb1 tmpfs\n' ;;
  *)              printf '/dev/sdb1 ext4\n' ;;
esac
exit 0
STUB
# Stateful lsblk stub: TYPE and PKNAME queries are answered per scenario.
cat > "$BIN/lsblk" <<'STUB'
#!/usr/bin/env bash
dev=""
mode=""
for a in "$@"; do
  case "$a" in
    -no) ;;
    TYPE|PKNAME) mode="$a" ;;
    /dev/*) dev="$a" ;;
  esac
done
printf '%s %s\n' "$mode" "$dev" >> "${LSBLK_LOG:-/dev/null}"
scenario="${TEST_SCENARIO:-}"
if [[ "$mode" == "PKNAME" ]]; then
  case "$dev" in
    /dev/mapper/*) printf 'sdb1\n' ;;
    /dev/sda1|/dev/sda2|/dev/sdb1) base="${dev#/dev/sd}"; printf 'sd%s\n' "${base%%[0-9]*}" ;;
    *) printf '' ;;
  esac
  exit 0
fi
case "$dev" in
  /dev/mapper/*) printf 'crypt\n' ;;
  /dev/sda|/dev/sdb) printf 'disk\n' ;;
  /dev/sda1|/dev/sda2|/dev/sdb1) printf 'part\n' ;;
  *) printf 'part\n' ;;
esac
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
export LSBLK_LOG="$TMP/lsblk-calls"

backup_die(){ echo "backup: $*" >&2; exit 2; }
# shellcheck source=/dev/null
source "$TMP/fn.sh"

fails=0
ok(){ echo "PASS  $*"; }
bad(){ echo "FAIL  $*"; }
run_case(){
  local scenario="$1" expect="$2"
  set +e
  (
    TEST_SCENARIO="$scenario" DRIVE_MOUNT="$DRIVE_MOUNT" SET_DIR="$SET_DIR" verify_drive_mount
  ) > "$TMP/out" 2>&1
  local rc=$?
  set -e
  if { [[ "$expect" == pass && $rc -eq 0 ]] || [[ "$expect" == fail && $rc -ne 0 ]]; }; then
    ok "$scenario ($expect)"
  else
    bad "$scenario rc=$rc: $(cat "$TMP/out")"; fails=$((fails+1))
  fi
}
run_case valid pass
run_case crypt-mapper pass
run_case ordinary-dir fail
run_case root-fs fail
run_case root-descendant fail
run_case unknown-fs fail
run_case full fail

if [[ -s "$LSBLK_LOG" ]] && grep -q '^PKNAME ' "$LSBLK_LOG"; then
  ok "real ancestry logic exercised via lsblk PKNAME resolution"
else
  bad "ancestry was skipped (no PKNAME resolution)"; fails=$((fails+1))
fi

echo "NOTE: mocked only; no real block device, mount, free-space or Azure copy was tested."
if [[ $fails -eq 0 ]]; then echo "ALL OFFLINE DRIVE MOCK TESTS PASSED"; else echo "FAILURES: $fails"; fi
exit "$fails"
