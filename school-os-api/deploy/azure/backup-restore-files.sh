#!/usr/bin/env bash
# Guarded restoration of uploaded documents and recovery-critical configuration
# into explicitly isolated targets. Never touches live volumes or /opt/school-os.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

SET_DIR=""; GPG_HOME=""; TARGET_VOLUME=""; TARGET_CONFIG_DIR=""
PINNED_ALPINE='alpine@sha256:f59abe656b692d901e184be3445e084786602108599d2a51d229c0f5a48c71bf'
while [[ $# -gt 0 ]]; do
  case "$1" in
    --set) SET_DIR="$2"; shift 2 ;;
    --gpg-home) GPG_HOME="$2"; shift 2 ;;
    --target-volume) TARGET_VOLUME="$2"; shift 2 ;;
    --target-config-dir) TARGET_CONFIG_DIR="$2"; shift 2 ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done
[[ -n "$SET_DIR" && -n "$GPG_HOME" && -n "$TARGET_VOLUME" && -n "$TARGET_CONFIG_DIR" ]] \
  || { echo "usage: backup-restore-files.sh --set DIR --gpg-home DIR --target-volume NAME --target-config-dir DIR" >&2; exit 2; }

backup_recovery_name_ok "$TARGET_VOLUME" \
  || { echo "recovery target volume must match so-recovery-<name>" >&2; exit 2; }
[[ "$(basename "$TARGET_CONFIG_DIR")" == so-recovery-* ]] \
  || { echo "recovery config directory must be named so-recovery-<name>" >&2; exit 2; }
[[ "$TARGET_CONFIG_DIR" != /opt/school-os && "$TARGET_CONFIG_DIR" != /opt/school-os/* ]] \
  || { echo "refusing to restore configuration into /opt/school-os" >&2; exit 2; }
[[ -d "$SET_DIR" && ! -L "$SET_DIR" ]] || backup_die "set directory missing or symlink"
[[ -d "$GPG_HOME" && ! -L "$GPG_HOME" ]] || backup_die "recovery keyring missing or symlink"

backup_require_root
backup_require_commands docker tar gpg grep cut sha256sum mktemp rm
backup_validate_recovery_volume "$TARGET_VOLUME" files
backup_verify_recovery_volume_mount "$TARGET_VOLUME" /target
manifest="$SET_DIR/manifest.txt"
VERIFY_ENCRYPTED_ONLY=1 backup_verify_manifest "$manifest"

work="$(mktemp -d "$SET_DIR/.filerestore.XXXXXX")" || backup_die "cannot create restore directory"
chmod 0700 "$work" || backup_die "cannot secure restore directory"
secure_remove() {
  local f
  for f in "$@"; do
    [[ -e "$f" ]] || continue
    command -v shred >/dev/null 2>&1 && shred -u "$f" 2>/dev/null || rm -f "$f"
  done
  rmdir "$work" 2>/dev/null || true
}
trap 'secure_remove "$work"/*' EXIT

decrypt_and_verify() {
  local artifact="$1" name="$2" plain expected
  plain="$work/$name"
  [[ -f "$SET_DIR/${artifact}.gpg" && ! -L "$SET_DIR/${artifact}.gpg" ]] \
    || backup_die "encrypted artifact missing: ${artifact}.gpg"
  GNUPGHOME="$GPG_HOME" gpg --batch --yes --decrypt --output "$plain" "$SET_DIR/${artifact}.gpg" \
    || backup_die "decryption failed for $artifact"
  chmod 0600 "$plain" || backup_die "cannot protect decrypted $artifact"
  expected="$(grep -E "^FILE_${name}_SHA256=" "$manifest" | head -n 1 | cut -d= -f2-)"
  [[ -n "$expected" ]] || backup_die "no checksum for $name"
  [[ "$(sha256sum "$plain" | awk '{print $1}')" == "$expected" ]] \
    || backup_die "checksum mismatch for decrypted $artifact"
}

reject_unsafe_tar() {
  local tarfile="$1" label="$2" line name
  while IFS= read -r line; do
    name="$line"
    [[ "$name" == /* ]] && backup_die "absolute path in $label archive: $name"
    [[ "$name" == *"../"* || "$name" == ".." || "$name" == */.. ]] \
      && backup_die "path traversal in $label archive: $name"
    [[ "$line" == *" -> "* ]] && backup_die "symlink entry in $label archive: $line"
    case "$line" in
      b*|c*|p*|h*) backup_die "unsupported special file in $label archive: $line" ;;
    esac
  done < <(tar -tf "$tarfile" 2>/dev/null) \
    || backup_die "cannot list $label archive"
  # Reject symlinks/devices from the verbose listing when available.
  while IFS= read -r line; do
    [[ "$line" == *" -> "* ]] && backup_die "symlink entry in $label archive: $line"
    case "$line" in
      b*|c*|p*|h*) backup_die "unsupported special file in $label archive: $line" ;;
    esac
  done < <(tar -tvf "$tarfile" 2>/dev/null || true)
}

decrypt_and_verify uploads.tar uploads
decrypt_and_verify config.tar config
reject_unsafe_tar "$work/uploads" uploads
reject_unsafe_tar "$work/config" config

docker volume inspect "$TARGET_VOLUME" >/dev/null 2>&1 \
  || backup_die "isolated target volume does not exist: $TARGET_VOLUME"
mkdir -p "$TARGET_CONFIG_DIR" || backup_die "cannot create isolated config directory"
chmod 0750 "$TARGET_CONFIG_DIR" || backup_die "cannot chmod isolated config directory"

if ! docker run --rm \
     -v "$TARGET_VOLUME:/target" \
     -v "$work:/backup:ro" \
     "$PINNED_ALPINE" tar -xpf /backup/uploads -C /target; then
  backup_die "uploads restore into isolated volume failed"
fi
if ! tar --numeric-owner -p -xpf "$work/config" -C "$TARGET_CONFIG_DIR"; then
  backup_die "configuration restore into isolated directory failed"
fi

echo "Uploads restored into isolated volume $TARGET_VOLUME"
echo "Configuration restored into isolated directory $TARGET_CONFIG_DIR"
echo "Verify files, ownership, timestamps and application health before any further step."
