#!/usr/bin/env bash
# Disposable integration test for backup-restore-files.sh: real tar extraction
# into isolated targets, plus rejection of path traversal in archive entries.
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
    *"recovery.role"*) printf 'files\n' ;;
    *) printf 'true\n' ;;
  esac
  exit 0
fi
if [[ "$1" == "volume" && "$2" == "inspect" ]]; then exit 0; fi
if [[ "$args" == *"mount-ok"* ]]; then printf 'mount-ok\n'; exit 0; fi
if [[ "$args" == *"tar -xpf /backup/uploads"* ]]; then
  src="$(find "$TEST_SET" -maxdepth 1 -name '.filerestore.*' -type d | head -1)/uploads"
  exec tar -xpf "$src" -C "$TEST_TARGET"
fi
exit 0
STUB
chmod +x "$BIN"/*

make_set() {
  local set="$1" evil="$2"
  mkdir -p "$set" "$TMP/source/assets" "$TMP/source/tenant-archives" "$TMP/sub"
  printf 'asset' > "$TMP/source/assets/logo.txt"
  printf 'tenant-zip' > "$TMP/source/tenant-archives/archive.txt"
  printf 'compose' > "$TMP/source/docker-compose.yml"
  chmod 0640 "$TMP/source/assets/logo.txt"
  tar -cf "$set/uploads.tar" -C "$TMP/source" assets tenant-archives
  if [[ "$evil" == "1" ]]; then
    printf 'evil' > "$TMP/evil.txt"
    tar -cf "$set/uploads.tar" -P -C "$TMP/sub" ../evil.txt
  fi
  tar -cf "$set/config.tar" -C "$TMP/source" docker-compose.yml
  manifest="$set/manifest.txt"; : > "$manifest"
  backup_manifest_add "$manifest" BACKUP_ID files-test
  backup_manifest_add "$manifest" BACKUP_STATUS running
  backup_manifest_add_file "$manifest" uploads "$set/uploads.tar"
  backup_manifest_add_file "$manifest" config "$set/config.tar"
  for f in uploads.tar config.tar; do
    backup_encrypt "$set/$f" "$set/$f.gpg" "$RECIPIENT"
    safe="enc_${f%.tar}"
    backup_manifest_add_file "$manifest" "$safe" "$set/$f.gpg"
    shred -u "$set/$f"
  done
  backup_manifest_add "$manifest" ENCRYPTED_FILES 'uploads.tar.gpg config.tar.gpg'
  backup_manifest_add "$manifest" BACKUP_STATUS complete
}

make_set "$TMP/set" 0
target="$TMP/so-recovery-files"; config_target="$TMP/so-recovery-config"; mkdir -p "$target" "$config_target"
set +e
PATH="$BIN:$PATH" TEST_TARGET="$target" TEST_SET="$TMP/set" bash "$HERE/backup-restore-files.sh" \
  --set "$TMP/set" --gpg-home "$GNUPGHOME" --target-volume so-recovery-files \
  --target-config-dir "$config_target" > "$TMP/good.log" 2>&1
rc=$?; set -e
[[ $rc -eq 0 && -f "$target/assets/logo.txt" && -f "$target/tenant-archives/archive.txt" && -f "$config_target/docker-compose.yml" ]] \
  && echo "PASS encrypted files/config restored into isolated targets" \
  || { echo "FAIL good restore rc=$rc"; cat "$TMP/good.log"; exit 1; }

make_set "$TMP/evilset" 1
target2="$TMP/so-recovery-files-evil"; config2="$TMP/so-recovery-config-evil"; mkdir -p "$target2" "$config2"
set +e
PATH="$BIN:$PATH" TEST_TARGET="$target2" TEST_SET="$TMP/evilset" bash "$HERE/backup-restore-files.sh" \
  --set "$TMP/evilset" --gpg-home "$GNUPGHOME" --target-volume so-recovery-files-evil \
  --target-config-dir "$config2" > "$TMP/evil.log" 2>&1
rc=$?; set -e
[[ $rc -ne 0 ]] && grep -qi 'traversal' "$TMP/evil.log" \
  && echo "PASS path traversal rejected" || { echo "FAIL traversal accepted"; cat "$TMP/evil.log"; exit 1; }

echo "ALL FILE RESTORE TESTS PASSED"
