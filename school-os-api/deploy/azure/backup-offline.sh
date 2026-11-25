#!/usr/bin/env bash
# Administrator-operated weekly offline drive procedure. The drive is never
# permanently attached; no formatting, wiping or destructive operation occurs.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
BACKUP_ENV="$APP_DIR/.env.backup"
BACKUP_ROOT="$(backup_require_env "$BACKUP_ENV" BACKUP_ROOT 'backup config')"
DRIVE_MOUNT="$(backup_require_env "$BACKUP_ENV" BACKUP_OFFLINE_MOUNT_POINT 'backup config')"
[[ $# -ge 1 ]] || { echo "usage: backup-offline.sh verify|copy|eject [set-dir|backup-id] [logical|files]" >&2; exit 2; }
ACTION="$1"
SET_DIR="${2:-}"
DOWNLOAD_KIND="${3:-logical}"
case "$DOWNLOAD_KIND" in
  logical|files) ;;
  *) echo "invalid backup kind: $DOWNLOAD_KIND" >&2; exit 2 ;;
esac

backup_require_root
backup_require_commands mountpoint cp grep date umount az df findmnt lsblk du awk
[[ -x "$AZURE_DIR/backup-verify.sh" && -x "$AZURE_DIR/backup-status.sh" ]] \
  || backup_die "verification/status scripts are missing or not executable"
backup_require_root_only_file "$BACKUP_ENV"

# An external drive must be an actually mounted filesystem on a real block
# device, never the VM root disk or an ordinary directory. LUKS2/VeraCrypt
# crypt mapper devices are supported by resolving to their physical ancestry.
verify_drive_mount() {
  local info source fstype dev_type physical root_disk available required
  mountpoint -q "$DRIVE_MOUNT" \
    || backup_die "external drive is not mounted at $DRIVE_MOUNT"
  info="$(findmnt -no SOURCE,FSTYPE "$DRIVE_MOUNT" 2>/dev/null)" \
    || backup_die "cannot identify mounted filesystem at $DRIVE_MOUNT"
  source="${info%% *}"
  fstype="${info##* }"
  [[ "$source" == /dev/* ]] \
    || backup_die "external drive source is not a block device: '$source'"
  case "$fstype" in
    ext4|xfs|btrfs|vfat|exfat|ntfs|ntfs3|f2fs) ;;
    *) backup_die "unsupported external drive filesystem: '$fstype'" ;;
  esac
  dev_type="$(lsblk -no TYPE "$source" 2>/dev/null | tr -d '\r\n')"
  case "$dev_type" in
    part|disk|crypt) ;;
    *) backup_die "external drive source is not a disk/partition/crypt device: '$source' ($dev_type)" ;;
  esac
  physical="$(backup_physical_disk_of "$source")"
  root_disk="$(backup_root_disk)" \
    || backup_die "cannot determine the VM root disk"
  [[ -n "$physical" && "$physical" != "$root_disk" ]] \
    || backup_die "refusing VM root disk or its descendant as external drive: '$source' -> '$physical'"
  if [[ "$dev_type" == "crypt" ]]; then
    backup_log "verified encrypted mapper '$source' on physical disk '$physical'"
  fi
  available="$(df -k -P "$DRIVE_MOUNT" | awk 'NR==2 {print $4}')"
  required="$(du -sk "$SET_DIR" | awk '{print $1}')"
  [[ "$available" =~ ^[0-9]+$ && "$required" =~ ^[0-9]+$ ]] \
    || backup_die "cannot determine drive free space or backup size"
  if (( available <= required + 1048576 )); then
    backup_die "insufficient free space on $DRIVE_MOUNT: ${available}KB available, ${required}KB required plus 1GiB margin"
  fi
}

case "$ACTION" in
  verify)
    [[ -n "$SET_DIR" && -d "$SET_DIR" && ! -L "$SET_DIR" ]] || backup_die "set directory missing or symlink"
    "$AZURE_DIR/backup-verify.sh" "$SET_DIR" "${BACKUP_GPG_HOME:-}" \
      || backup_die "offline verification failed"
    ;;
  copy)
    if [[ -n "$SET_DIR" && -d "$SET_DIR" && ! -L "$SET_DIR" ]]; then
      backup_log "using local set directory $SET_DIR (no Azure download)"
    else
      backup_id="$SET_DIR"
      [[ "$backup_id" =~ ^[A-Za-z0-9._-]+$ ]] || backup_die "invalid backup id: '$backup_id'"
      ACCOUNT="$(backup_require_env "$BACKUP_ENV" BACKUP_AZURE_STORAGE_ACCOUNT 'backup config')"
      CONTAINER="$(backup_require_env "$BACKUP_ENV" BACKUP_AZURE_CONTAINER 'backup config')"
      PREFIX="$(backup_require_env "$BACKUP_ENV" BACKUP_AZURE_PREFIX 'backup config')"
      backup_azure_login "$BACKUP_ENV"
      SET_DIR="$BACKUP_ROOT/.offline-download.$backup_id"
      mkdir -p "$SET_DIR" || backup_die "cannot create download directory"
      chmod 0700 "$SET_DIR" || backup_die "cannot secure download directory"
      az storage blob download --auth-mode login --account-name "$ACCOUNT" \
        --container-name "$CONTAINER" --name "$PREFIX/$DOWNLOAD_KIND/$backup_id/manifest.txt" \
        --file "$SET_DIR/manifest.txt" >/dev/null \
        || backup_die "cannot download manifest for $backup_id"
      encrypted="$(grep -E '^ENCRYPTED_FILES=' "$SET_DIR/manifest.txt" | head -n 1 | cut -d= -f2-)"
      [[ -n "$encrypted" ]] || backup_die "downloaded manifest has no ENCRYPTED_FILES"
      for name in $encrypted; do
        case "$name" in *[!A-Za-z0-9._-]*) backup_die "unsafe artifact name: $name" ;; esac
        az storage blob download --auth-mode login --account-name "$ACCOUNT" \
          --container-name "$CONTAINER" --name "$PREFIX/$DOWNLOAD_KIND/$backup_id/$name" \
          --file "$SET_DIR/$name" >/dev/null \
          || backup_die "cannot download encrypted artifact $name"
      done
    fi
    verify_drive_mount
    "$AZURE_DIR/backup-verify.sh" "$SET_DIR" "${BACKUP_GPG_HOME:-}" \
      || backup_die "refusing to copy an unverified backup set"
    backup_id="$(grep -E '^BACKUP_ID=' "$SET_DIR/manifest.txt" | head -n 1 | cut -d= -f2-)"
    [[ -n "$backup_id" ]] || backup_id="$(basename "$SET_DIR")"
    dest="$DRIVE_MOUNT/$backup_id"
    [[ ! -e "$dest" ]] || backup_die "destination already exists; refusing to overwrite: $dest"
    cp -a "$SET_DIR" "$dest" || backup_die "copy to offline drive failed"
    "$AZURE_DIR/backup-verify.sh" "$dest" "${BACKUP_GPG_HOME:-}" \
      || backup_die "on-drive verification failed"
    {
      printf 'backup_id=%s\n' "$backup_id"
      printf 'copied_utc=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
      printf 'source=%s\n' "$SET_DIR"
      printf 'drive=%s\n' "$DRIVE_MOUNT"
      printf 'drive_source=%s\n' "$(df --output=source "$DRIVE_MOUNT" 2>/dev/null | tail -n 1 || printf unknown)"
    } >> "$DRIVE_MOUNT/drive-record.txt" || backup_die "cannot update drive record"
    "$AZURE_DIR/backup-status.sh" update offline "$backup_id" "$dest" \
      || backup_die "cannot record offline verification"
    [[ "$SET_DIR" != "$BACKUP_ROOT"/.offline-download.* ]] || rm -rf "$SET_DIR"
    backup_log "offline copy verified: $backup_id on $DRIVE_MOUNT"
    ;;
  eject)
    mountpoint -q "$DRIVE_MOUNT" || backup_die "no filesystem mounted at $DRIVE_MOUNT"
    umount "$DRIVE_MOUNT" || backup_die "safe unmount failed; do not remove the drive yet"
    backup_log "drive unmounted; store it separately from the server and from the other drive"
    ;;
  *) echo "unknown action: $ACTION" >&2; exit 2 ;;
esac
