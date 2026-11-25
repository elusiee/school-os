#!/usr/bin/env bash
# Guarded restoration of uploaded documents and recovery-critical configuration
# into explicitly isolated targets. Never touches live volumes or /opt/school-os.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

SET_DIR=""; GPG_HOME=""; TARGET_VOLUME=""; TARGET_CONFIG_DIR=""
BESZEL_HUB_TARGET=""; BESZEL_AGENT_TARGET=""
PINNED_ALPINE="$BACKUP_PINNED_ALPINE"
usage() {
  echo "usage: backup-restore-files.sh --set DIR --gpg-home DIR --target-volume NAME --target-config-dir DIR" >&2
  echo "       [--target-beszel-hub-volume NAME --target-beszel-agent-volume NAME]" >&2
  exit 2
}
while [[ $# -gt 0 ]]; do
  case "$1" in
    --set) SET_DIR="$2"; shift 2 ;;
    --gpg-home) GPG_HOME="$2"; shift 2 ;;
    --target-volume) TARGET_VOLUME="$2"; shift 2 ;;
    --target-config-dir) TARGET_CONFIG_DIR="$2"; shift 2 ;;
    --target-beszel-hub-volume) BESZEL_HUB_TARGET="$2"; shift 2 ;;
    --target-beszel-agent-volume) BESZEL_AGENT_TARGET="$2"; shift 2 ;;
    *) echo "unknown argument: $1" >&2; usage ;;
  esac
done
[[ -n "$SET_DIR" && -n "$GPG_HOME" && -n "$TARGET_VOLUME" && -n "$TARGET_CONFIG_DIR" ]] \
  || usage
# Beszel targets are optional for backward compatibility, but must be supplied
# together when restoring a monitoring-inclusive backup set.
if [[ -n "$BESZEL_HUB_TARGET" || -n "$BESZEL_AGENT_TARGET" ]]; then
  [[ -n "$BESZEL_HUB_TARGET" && -n "$BESZEL_AGENT_TARGET" ]] \
    || { echo "both Beszel target volumes must be supplied together" >&2; usage; }
fi

backup_recovery_name_ok "$TARGET_VOLUME" \
  || { echo "recovery target volume must match so-recovery-<name>" >&2; exit 2; }
backup_validate_config_target "$TARGET_CONFIG_DIR"
[[ -d "$SET_DIR" && ! -L "$SET_DIR" ]] || backup_die "set directory missing or symlink"
[[ -d "$GPG_HOME" && ! -L "$GPG_HOME" ]] || backup_die "recovery keyring missing or symlink"

backup_require_root
backup_require_commands docker tar gpg grep cut sha256sum mktemp rm
backup_validate_recovery_volume "$TARGET_VOLUME" files
backup_verify_recovery_volume_mount "$TARGET_VOLUME" /target
if [[ -n "$BESZEL_HUB_TARGET" ]]; then
  backup_recovery_name_ok "$BESZEL_HUB_TARGET" \
    || { echo "Beszel Hub target must match so-recovery-<name>" >&2; exit 2; }
  backup_recovery_name_ok "$BESZEL_AGENT_TARGET" \
    || { echo "Beszel Agent target must match so-recovery-<name>" >&2; exit 2; }
  backup_validate_recovery_volume "$BESZEL_HUB_TARGET" beszel-hub
  backup_validate_recovery_volume "$BESZEL_AGENT_TARGET" beszel-agent
  backup_verify_recovery_volume_mount "$BESZEL_HUB_TARGET" /target
  backup_verify_recovery_volume_mount "$BESZEL_AGENT_TARGET" /target
fi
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
  local tarfile="$1" label="$2" listing verbose name line type listed_count verbose_count
  # Both listings must succeed. Silently accepting a failed metadata listing
  # would let an unreadable archive reach extraction.
  if ! listing="$(tar -tf "$tarfile" 2>/dev/null)"; then
    backup_die "cannot list $label archive"
  fi
  if ! verbose="$(tar -tvf "$tarfile" 2>/dev/null)"; then
    backup_die "cannot list metadata for $label archive"
  fi

  while IFS= read -r name; do
    [[ -n "$name" ]] || backup_die "empty entry name in $label archive"
    [[ "$name" != /* ]] || backup_die "absolute path in $label archive: $name"
    # Reject any '..' path component, not only a suffix match.
    case "/${name}/" in
      */../*) backup_die "path traversal in $label archive: $name" ;;
    esac
  done <<< "$listing"

  # File type comes from tar's verbose metadata (first character), never from
  # the filename. Only regular files ('-') and directories ('d') are allowed.
  # Rejects symlinks ('l'), hard links ('h'), devices ('b','c'), FIFOs ('p'),
  # sockets and any unknown type.
  while IFS= read -r line; do
    [[ -n "$line" ]] || continue
    type="${line:0:1}"
    case "$type" in
      -|d) ;;
      *) backup_die "unsupported tar entry type '$type' in $label archive: $line" ;;
    esac
  done <<< "$verbose"

  listed_count="$(printf '%s\n' "$listing" | grep -c . || true)"
  verbose_count="$(printf '%s\n' "$verbose" | grep -c . || true)"
  [[ "$listed_count" == "$verbose_count" ]] \
    || backup_die "inconsistent metadata for $label archive ($listed_count names, $verbose_count entries)"
}

require_empty_volume() {
  local volume="$1" role="$2"
  # The marker makes the check observable in tests; ls -A sees hidden files too.
  if ! docker run --rm -v "$volume:/target" "$PINNED_ALPINE" \
       sh -c 'printf "empty-check\n"; test -z "$(ls -A /target 2>/dev/null)"' \
       >/dev/null 2>&1; then
    backup_die "$role recovery volume '$volume' is not empty; create a fresh empty labelled recovery volume"
  fi
}

require_empty_config_dir() {
  local dir="$1"
  [[ -d "$dir" && ! -L "$dir" ]] \
    || backup_die "configuration recovery directory is missing or a symlink: $dir"
  [[ -z "$(ls -A "$dir" 2>/dev/null)" ]] \
    || backup_die "configuration recovery directory '$dir' is not empty; create a fresh empty isolated directory"
}

# Verify EVERY requested artifact before touching any recovery target. A
# missing, undecryptable, checksum-mismatched or unsafe Beszel archive must not
# allow a partial uploads/configuration restore.
decrypt_and_verify uploads.tar uploads
decrypt_and_verify config.tar config
reject_unsafe_tar "$work/uploads" uploads
reject_unsafe_tar "$work/config" config
if [[ -n "$BESZEL_HUB_TARGET" ]]; then
  decrypt_and_verify beszel_hub.tar beszel_hub
  decrypt_and_verify beszel_agent.tar beszel_agent
  reject_unsafe_tar "$work/beszel_hub" beszel_hub
  reject_unsafe_tar "$work/beszel_agent" beszel_agent
fi

# All four recovery targets must be fresh and empty. Never delete existing
# data to make room for a restore.
docker volume inspect "$TARGET_VOLUME" >/dev/null 2>&1 \
  || backup_die "isolated target volume does not exist: $TARGET_VOLUME"
require_empty_volume "$TARGET_VOLUME" uploads
mkdir -p "$TARGET_CONFIG_DIR" || backup_die "cannot create isolated config directory"
require_empty_config_dir "$TARGET_CONFIG_DIR"
if [[ -n "$BESZEL_HUB_TARGET" ]]; then
  require_empty_volume "$BESZEL_HUB_TARGET" 'Beszel Hub'
  require_empty_volume "$BESZEL_AGENT_TARGET" 'Beszel Agent'
fi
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

if [[ -n "$BESZEL_HUB_TARGET" ]]; then
  if ! docker run --rm \
       -v "$BESZEL_HUB_TARGET:/target" \
       -v "$work:/backup:ro" \
       "$PINNED_ALPINE" tar -xpf /backup/beszel_hub -C /target; then
    backup_die "Beszel Hub restore into isolated volume failed"
  fi
  if ! docker run --rm \
       -v "$BESZEL_AGENT_TARGET:/target" \
       -v "$work:/backup:ro" \
       "$PINNED_ALPINE" tar -xpf /backup/beszel_agent -C /target; then
    backup_die "Beszel Agent restore into isolated volume failed"
  fi
  echo "Beszel data restored into isolated volumes $BESZEL_HUB_TARGET and $BESZEL_AGENT_TARGET"
fi

echo "Uploads restored into isolated volume $TARGET_VOLUME"
echo "Configuration restored into isolated directory $TARGET_CONFIG_DIR"
echo "Verify files, ownership, timestamps and application health before any further step."
