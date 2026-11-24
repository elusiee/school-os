#!/usr/bin/env bash
# Verify a completed backup set: manifest, checksums, encrypted artifact
# structure and (optionally) decryption with a separately protected keyring.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

[[ $# -ge 1 ]] || { echo "usage: backup-verify.sh <set-dir> [gpg-home]" >&2; exit 2; }
SET_DIR="$1"
GPG_HOME="${2:-}"
[[ -d "$SET_DIR" && ! -L "$SET_DIR" ]] || backup_die "backup set directory is missing or a symlink"
manifest="$SET_DIR/manifest.txt"
VERIFY_ENCRYPTED_ONLY=1 backup_verify_manifest "$manifest"

backup_require_commands gpg grep cut sha256sum mktemp
for gpg_file in "$SET_DIR"/*.gpg; do
  [[ -f "$gpg_file" ]] || continue
  gpg --batch --list-packets "$gpg_file" >/dev/null 2>&1 \
    || backup_die "encrypted artifact failed structural verification: $gpg_file"
done

if [[ -n "$GPG_HOME" ]]; then
  [[ -d "$GPG_HOME" && ! -L "$GPG_HOME" ]] || backup_die "GPG home is missing or a symlink: $GPG_HOME"
  while IFS='=' read -r key value; do
    [[ "$key" == FILE_enc_*_SHA256 ]] || continue
    name="${key#FILE_}"
    name="${name%_SHA256}"
    encrypted_name="$(grep -E "^FILE_${name}=" "$manifest" | head -n 1 | cut -d= -f2-)"
    plaintext_name="${encrypted_name%.gpg}"
    [[ -n "$plaintext_name" ]] || continue
    original_key=""
    while IFS='=' read -r plain_key plain_value; do
      [[ "$plain_key" == FILE_* && "$plain_key" != FILE_*_SHA256 \
         && "$plain_key" != FILE_*_SIZE && "$plain_key" != FILE_enc_* ]] || continue
      if [[ "$plain_value" == "$plaintext_name" ]]; then
        original_key="${plain_key#FILE_}"
        break
      fi
    done < "$manifest"
    [[ -n "$original_key" ]] || continue
    expected="$(grep -E "^FILE_${original_key}_SHA256=" "$manifest" | head -n 1 | cut -d= -f2-)"
    decrypted="$(mktemp "$SET_DIR/.decrypt.XXXXXX")" || backup_die "cannot create decryption temp file"
    if ! GNUPGHOME="$GPG_HOME" gpg --batch --yes --decrypt --output "$decrypted" "$SET_DIR/$encrypted_name"; then
      rm -f "$decrypted"; backup_die "decryption failed for $encrypted_name (recovery key missing or artifact corrupt)"
    fi
    actual="$(sha256sum "$decrypted" | awk '{print $1}')"
    rm -f "$decrypted"
    [[ "$actual" == "$expected" ]] \
      || backup_die "decrypted checksum mismatch for $plaintext_name"
    echo "OK decrypted and checksum verified: $plaintext_name"
  done < "$manifest"
fi

echo "OK manifest and encrypted artifacts verified: $SET_DIR"
