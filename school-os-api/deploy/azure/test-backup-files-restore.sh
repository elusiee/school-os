#!/usr/bin/env bash
# Disposable integration test for backup-restore-files.sh: real tar extraction
# into isolated targets, rejection of unsafe tar entries, and guarded Beszel
# restores into isolated, labelled recovery volumes.
set -Eeuo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$HERE/backup-lib.sh"
TMP="$(mktemp -d)"; export TMP
BIN="$TMP/bin"; mkdir -p "$BIN"
GNUPGHOME="$TMP/gnupg"; mkdir -p "$GNUPGHOME"; chmod 0700 "$GNUPGHOME"; export GNUPGHOME
gpg --batch --pinentry-mode loopback --passphrase '' \
  --quick-generate-key 'File Test <file@example.test>' rsa2048 encrypt never >/dev/null 2>&1
RECIPIENT="$(gpg --list-keys --with-colons 2>/dev/null | awk -F: '/^fpr/{print $10; exit}')"

cat > "$BIN/id" <<'STUB'
#!/usr/bin/env bash
[[ "$1" == "-u" ]] && { printf '0\n'; exit 0; }
exec /usr/bin/id "$@"
STUB
cat > "$BIN/docker" <<'STUB'
#!/usr/bin/env bash
args="$*"
if [[ "$args" == *"Labels"* ]]; then
  case "$args" in
    *"recovery.created-by"*) printf 'backup-dr\n' ;;
    *"recovery.role"*)
      if [[ -n "${TEST_BAD_ROLE:-}" ]]; then printf 'files\n'; exit 0; fi
      case "$args" in
        *"beszel-hub"*) printf 'beszel-hub\n' ;;
        *"beszel-agent"*) printf 'beszel-agent\n' ;;
        *) printf 'files\n' ;;
      esac
      ;;
    *) printf 'true\n' ;;
  esac
  exit 0
fi
if [[ "$1" == "volume" && "$2" == "inspect" ]]; then exit 0; fi
if [[ "$args" == *"empty-check"* ]]; then
  case "${TEST_NONEMPTY_TARGET:-}" in
    uploads) [[ "$args" == *"so-recovery-files"* ]] && exit 1 ;;
    hub)     [[ "$args" == *"so-recovery-beszel-hub"* ]] && exit 1 ;;
    agent)   [[ "$args" == *"so-recovery-beszel-agent"* ]] && exit 1 ;;
  esac
  exit 0
fi
if [[ "$args" == *"mount-ok"* ]]; then printf 'mount-ok\n'; exit 0; fi
work_dir="$(find "$TEST_SET" -maxdepth 1 -name '.filerestore.*' -type d | head -1)"
case "$args" in
  *"tar -xpf /backup/uploads"*)
    exec tar -xpf "$work_dir/uploads" -C "$TEST_TARGET" ;;
  *"tar -xpf /backup/beszel_hub"*)
    exec tar -xpf "$work_dir/beszel_hub" -C "$TEST_BESZEL_HUB_TARGET" ;;
  *"tar -xpf /backup/beszel_agent"*)
    exec tar -xpf "$work_dir/beszel_agent" -C "$TEST_BESZEL_AGENT_TARGET" ;;
esac
exit 0
STUB
chmod +x "$BIN"/*

# make_set DIR EVIL_UPLOADS BESZEL_MODE
#   EVIL_UPLOADS: 1 embeds ../evil.txt in uploads.tar
#   BESZEL_MODE: valid|missing|traversal|symlink|hardlink|special
make_set() {
  local set="$1" evil="$2" beszel_mode="$3"
  local src="$set/src"
  mkdir -p "$set" "$src/assets" "$src/tenant-archives" "$src/hub" "$src/agent" "$src/unsafe"
  printf 'asset' > "$src/assets/logo.txt"
  printf 'tenant-zip' > "$src/tenant-archives/archive.txt"
  printf 'compose' > "$src/docker-compose.yml"
  printf 'pocketbase' > "$src/hub/data.bin"
  printf 'fingerprint' > "$src/agent/fingerprint"
  chmod 0640 "$src/assets/logo.txt"

  tar -cf "$set/uploads.tar" -C "$src" assets tenant-archives
  if [[ "$evil" == "1" ]]; then
    printf 'evil' > "$src/evil.txt"
    tar -cf "$set/uploads.tar" -P -C "$src/unsafe" ../evil.txt
  fi
  tar -cf "$set/config.tar" -C "$src" docker-compose.yml

  if [[ "$beszel_mode" != "missing" ]]; then
    case "$beszel_mode" in
      valid) tar -cf "$set/beszel_hub.tar" -C "$src/hub" data.bin ;;
      traversal)
        printf 'evil' > "$src/evil.txt"
        tar -cf "$set/beszel_hub.tar" -P -C "$src/unsafe" ../evil.txt ;;
      symlink)
        ln -s /etc/passwd "$src/unsafe/link"
        tar -cf "$set/beszel_hub.tar" -C "$src/unsafe" link ;;
      hardlink)
        ln -f "$src/hub/data.bin" "$src/unsafe/hardlink"
        # Both names share one inode; tar records the second entry as type 'h'.
        tar -cf "$set/beszel_hub.tar" -C "$src" unsafe/hardlink hub/data.bin ;;
      special)
        python3 -c 'import os,sys; os.mkfifo(sys.argv[1])' "$src/unsafe/pipe"
        tar -cf "$set/beszel_hub.tar" -C "$src/unsafe" pipe ;;
      *) echo "unknown Beszel mode: $beszel_mode" >&2; exit 2 ;;
    esac
    tar -cf "$set/beszel_agent.tar" -C "$src/agent" fingerprint
  fi

  manifest="$set/manifest.txt"; : > "$manifest"
  backup_manifest_add "$manifest" BACKUP_ID files-test
  backup_manifest_add "$manifest" BACKUP_STATUS running
  backup_manifest_add_file "$manifest" uploads "$set/uploads.tar"
  backup_manifest_add_file "$manifest" config "$set/config.tar"
  encrypted='uploads.tar.gpg config.tar.gpg'
  if [[ "$beszel_mode" != "missing" ]]; then
    backup_manifest_add_file "$manifest" beszel_hub "$set/beszel_hub.tar"
    backup_manifest_add_file "$manifest" beszel_agent "$set/beszel_agent.tar"
    encrypted="$encrypted beszel_hub.tar.gpg beszel_agent.tar.gpg"
  fi
  for f in uploads.tar config.tar beszel_hub.tar beszel_agent.tar; do
    [[ -f "$set/$f" ]] || continue
    backup_encrypt "$set/$f" "$set/$f.gpg" "$RECIPIENT"
    safe="enc_${f%.tar}"
    backup_manifest_add_file "$manifest" "$safe" "$set/$f.gpg"
    shred -u "$set/$f"
  done
  backup_manifest_add "$manifest" ENCRYPTED_FILES "$encrypted"
  backup_manifest_add "$manifest" BACKUP_STATUS complete
}

run_restore() {
  local set="$1" log="$2" target="$3" config="$4" hub="$5" agent="$6"
  shift 6
  set +e
  PATH="$BIN:$PATH" TEST_SET="$set" TEST_TARGET="$target" \
    TEST_BESZEL_HUB_TARGET="${hub:-$TMP/so-recovery-beszel-hub}" \
    TEST_BESZEL_AGENT_TARGET="${agent:-$TMP/so-recovery-beszel-agent}" \
    bash "$HERE/backup-restore-files.sh" \
      --set "$set" --gpg-home "$GNUPGHOME" --target-volume so-recovery-files \
      --target-config-dir "$config" "$@" > "$log" 2>&1
  rc=$?; set -e
  return "$rc"
}

assert_empty() {
  [[ -z "$(find "$1" -mindepth 1 -print -quit 2>/dev/null)" ]] \
    || { echo "FAIL recovery target was partially populated: $1"; find "$1" -mindepth 1 -print; exit 1; }
}
assert_all_empty() {
  assert_empty "$TARGET"
  assert_empty "$CONFIG"
  assert_empty "$HUB"
  assert_empty "$AGENT"
}
fresh_targets() {
  local n="$1"
  TARGET="$TMP/target-$n"; CONFIG="$TMP/so-recovery-config-$n"; HUB="$TMP/so-recovery-beszel-hub-$n"; AGENT="$TMP/so-recovery-beszel-agent-$n"
  mkdir -p "$TARGET" "$CONFIG" "$HUB" "$AGENT"
}

fresh_targets good
make_set "$TMP/set" 0 valid
run_restore "$TMP/set" "$TMP/good.log" "$TARGET" "$CONFIG" "$HUB" "$AGENT" \
  --target-beszel-hub-volume so-recovery-beszel-hub-good \
  --target-beszel-agent-volume so-recovery-beszel-agent-good
[[ -f "$TARGET/assets/logo.txt" && -f "$TARGET/tenant-archives/archive.txt" \
   && -f "$CONFIG/docker-compose.yml" && -f "$HUB/data.bin" && -f "$AGENT/fingerprint" ]] \
  && echo "PASS uploads, config and both Beszel volumes restored into isolated targets" \
  || { echo "FAIL good restore rc=$rc"; cat "$TMP/good.log"; exit 1; }

fresh_targets missing
make_set "$TMP/missingset" 0 missing
run_restore "$TMP/missingset" "$TMP/missing.log" "$TARGET" "$CONFIG" "$HUB" "$AGENT" \
  --target-beszel-hub-volume so-recovery-beszel-hub-missing \
  --target-beszel-agent-volume so-recovery-beszel-agent-missing && rc=0 || true
[[ $rc -ne 0 ]] && grep -qi 'encrypted artifact missing' "$TMP/missing.log" \
  && assert_all_empty \
  && echo "PASS missing Beszel artifacts fail before any extraction" \
  || { echo "FAIL missing Beszel artifacts were not rejected safely"; cat "$TMP/missing.log"; exit 1; }

fresh_targets corrupt
make_set "$TMP/corruptset" 0 valid
sed -i 's/^FILE_beszel_hub_SHA256=.*/FILE_beszel_hub_SHA256=0000000000000000000000000000000000000000000000000000000000000000/' "$TMP/corruptset/manifest.txt"
run_restore "$TMP/corruptset" "$TMP/corrupt.log" "$TARGET" "$CONFIG" "$HUB" "$AGENT" \
  --target-beszel-hub-volume so-recovery-beszel-hub-corrupt \
  --target-beszel-agent-volume so-recovery-beszel-agent-corrupt && rc=0 || true
[[ $rc -ne 0 ]] && grep -qi 'checksum mismatch' "$TMP/corrupt.log" \
  && assert_all_empty \
  && echo "PASS corrupt Beszel artifact fails checksum before any extraction" \
  || { echo "FAIL corrupt Beszel artifact was not rejected safely"; cat "$TMP/corrupt.log"; exit 1; }

fresh_targets eviluploads
make_set "$TMP/evilset" 1 valid
run_restore "$TMP/evilset" "$TMP/evil.log" "$TARGET" "$CONFIG" "$HUB" "$AGENT" \
  --target-beszel-hub-volume so-recovery-beszel-hub-eviluploads \
  --target-beszel-agent-volume so-recovery-beszel-agent-eviluploads && rc=0 || true
[[ $rc -ne 0 ]] && grep -qi 'traversal' "$TMP/evil.log" \
  && assert_all_empty \
  && echo "PASS path traversal rejected" \
  || { echo "FAIL traversal accepted"; cat "$TMP/evil.log"; exit 1; }

for mode in traversal symlink hardlink special; do
  fresh_targets "beszel-$mode"
  make_set "$TMP/beszel-$mode" 0 "$mode"
  run_restore "$TMP/beszel-$mode" "$TMP/beszel-$mode.log" "$TARGET" "$CONFIG" "$HUB" "$AGENT" \
    --target-beszel-hub-volume "so-recovery-beszel-hub-$mode" \
    --target-beszel-agent-volume "so-recovery-beszel-agent-$mode" && rc=0 || true
  case "$mode" in
    traversal) pattern='traversal' ;;
    symlink)   pattern='unsupported tar entry type' ;;
    hardlink)  pattern='unsupported tar entry type' ;;
    special)   pattern='unsupported tar entry type' ;;
  esac
  [[ $rc -ne 0 ]] && grep -qi "$pattern" "$TMP/beszel-$mode.log" \
    && assert_all_empty \
    && echo "PASS unsafe Beszel tar entry rejected: $mode" \
    || { echo "FAIL unsafe Beszel tar entry accepted: $mode"; cat "$TMP/beszel-$mode.log"; exit 1; }
done

fresh_targets badlabel
make_set "$TMP/badlabelset" 0 valid
TEST_BAD_ROLE=1 run_restore "$TMP/badlabelset" "$TMP/badlabel.log" "$TARGET" "$CONFIG" "$HUB" "$AGENT" \
  --target-beszel-hub-volume so-recovery-beszel-hub-badlabel \
  --target-beszel-agent-volume so-recovery-beszel-agent-badlabel && rc=0 || true
[[ $rc -ne 0 ]] && grep -qi 'role label' "$TMP/badlabel.log" \
  && assert_all_empty \
  && echo "PASS incorrectly labelled recovery volume rejected" \
  || { echo "FAIL incorrectly labelled recovery volume accepted"; cat "$TMP/badlabel.log"; exit 1; }

fresh_targets onetarget
make_set "$TMP/onetargetset" 0 valid
run_restore "$TMP/onetargetset" "$TMP/onetarget.log" "$TARGET" "$CONFIG" "$HUB" "$AGENT" \
  --target-beszel-hub-volume so-recovery-beszel-hub-one && rc=0 || true
[[ $rc -ne 0 ]] && grep -qi 'both Beszel target volumes' "$TMP/onetarget.log" \
  && assert_all_empty \
  && echo "PASS single Beszel target rejected" \
  || { echo "FAIL single Beszel target was accepted"; cat "$TMP/onetarget.log"; exit 1; }

for nonempty in uploads hub agent config; do
  fresh_targets "nonempty-$nonempty"
  for d in "$TARGET" "$CONFIG" "$HUB" "$AGENT"; do printf 'keep' > "$d/keep"; done
  make_set "$TMP/nonempty-$nonempty" 0 valid
  if [[ "$nonempty" == "config" ]]; then
    run_restore "$TMP/nonempty-$nonempty" "$TMP/nonempty-$nonempty.log" "$TARGET" "$CONFIG" "$HUB" "$AGENT" \
      --target-beszel-hub-volume "so-recovery-beszel-hub-nonempty-$nonempty" \
      --target-beszel-agent-volume "so-recovery-beszel-agent-nonempty-$nonempty" && rc=0 || true
  else
    TEST_NONEMPTY_TARGET="$nonempty" run_restore "$TMP/nonempty-$nonempty" "$TMP/nonempty-$nonempty.log" \
      "$TARGET" "$CONFIG" "$HUB" "$AGENT" \
      --target-beszel-hub-volume "so-recovery-beszel-hub-nonempty-$nonempty" \
      --target-beszel-agent-volume "so-recovery-beszel-agent-nonempty-$nonempty" && rc=0 || true
  fi
  unchanged=1
  for d in "$TARGET" "$CONFIG" "$HUB" "$AGENT"; do
    [[ "$(cat "$d/keep" 2>/dev/null)" == "keep" ]] || unchanged=0
  done
  [[ ! -e "$TARGET/assets" && ! -e "$CONFIG/docker-compose.yml" \
     && ! -e "$HUB/data.bin" && ! -e "$AGENT/fingerprint" ]] || unchanged=0
  [[ $rc -ne 0 ]] && grep -qi 'not empty' "$TMP/nonempty-$nonempty.log" \
    && [[ "$unchanged" -eq 1 ]] \
    && echo "PASS non-empty $nonempty target rejected without changing existing data" \
    || { echo "FAIL non-empty $nonempty target was modified or accepted"; cat "$TMP/nonempty-$nonempty.log"; exit 1; }
done

echo "ALL FILE RESTORE TESTS PASSED"
