#!/usr/bin/env bash
# Verify and upload ONLY finished, encrypted backup sets to independent Azure
# Blob storage using a dedicated managed identity. A failed upload is a failed
# backup; local verified copies are never deleted.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
BACKUP_ENV="${BACKUP_ENV:-$APP_DIR/.env.backup}"
SET_DIR="${BACKUP_SET_DIR:-}"
[[ -n "$SET_DIR" ]] || backup_die "BACKUP_SET_DIR is required"
[[ -x "$AZURE_DIR/backup-status.sh" ]] || backup_die "backup-status.sh is missing or not executable"

backup_require_root
backup_require_commands az grep awk wc head cut mktemp cp mv sha256sum sleep

if [[ "${BACKUP_SKIP_LOCK:-0}" != "1" ]]; then
  backup_lock "${BACKUP_LOCK:-/run/school-os-deploy.lock}" "backup upload"
fi

[[ -f "$BACKUP_ENV" && ! -L "$BACKUP_ENV" ]] || backup_die "backup env file is missing or a symlink: $BACKUP_ENV"
[[ -d "$SET_DIR" && ! -L "$SET_DIR" ]] || backup_die "backup set directory is missing or a symlink: $SET_DIR"
manifest="$SET_DIR/manifest.txt"
VERIFY_ENCRYPTED_ONLY=1 backup_verify_manifest "$manifest"

ACCOUNT="$(backup_require_env "$BACKUP_ENV" BACKUP_AZURE_STORAGE_ACCOUNT 'backup config')"
CONTAINER="$(backup_require_env "$BACKUP_ENV" BACKUP_AZURE_CONTAINER 'backup config')"
PREFIX="$(backup_require_env "$BACKUP_ENV" BACKUP_AZURE_PREFIX 'backup config')"
MI_CLIENT_ID="$(backup_optional_env "$BACKUP_ENV" BACKUP_AZURE_MANAGED_IDENTITY_CLIENT_ID 'backup config')"

backup_id="$(grep -E '^BACKUP_ID=' "$manifest" | head -n 1 | cut -d= -f2-)"
[[ -n "$backup_id" ]] || backup_die "manifest has no BACKUP_ID"

# Authenticate with the VM managed identity. No account keys or SAS tokens.
if ! az account show >/dev/null 2>&1; then
  if [[ -n "$MI_CLIENT_ID" ]]; then
    az login --identity --client-id "$MI_CLIENT_ID" >/dev/null \
      || backup_die "az login --identity failed for client $MI_CLIENT_ID"
  else
    az login --identity >/dev/null || backup_die "az login --identity failed"
  fi
fi

MAX_RETRIES="${BACKUP_UPLOAD_RETRIES:-3}"
[[ "$MAX_RETRIES" =~ ^[0-9]+$ ]] && (( MAX_RETRIES >= 1 && MAX_RETRIES <= 10 )) \
  || backup_die "BACKUP_UPLOAD_RETRIES must be an integer between 1 and 10"

upload_one() {
  local file="$1" blob="$2" attempt verify_file rc
  verify_file="$(mktemp "$SET_DIR/.verify.XXXXXX")" || backup_die "cannot create verification temp file"
  for attempt in $(seq 1 "$MAX_RETRIES"); do
    rc=0
    az storage blob upload --auth-mode login --account-name "$ACCOUNT" \
      --container-name "$CONTAINER" --name "$blob" --file "$file" --overwrite true >/dev/null 2>&1 \
      || rc=$?
    if (( rc == 0 )); then break; fi
    backup_log "upload attempt $attempt/$MAX_RETRIES failed for $blob"
    sleep $(( attempt * 5 ))
  done
  if (( rc != 0 )); then rm -f "$verify_file"; backup_die "upload failed for $blob after $MAX_RETRIES attempts"; fi

  az storage blob download --auth-mode login --account-name "$ACCOUNT" \
    --container-name "$CONTAINER" --name "$blob" --file "$verify_file" >/dev/null 2>&1 \
    || { rm -f "$verify_file"; backup_die "remote verification download failed for $blob"; }
  [[ "$(sha256sum "$file" | awk '{print $1}')" == "$(sha256sum "$verify_file" | awk '{print $1}')" ]] \
    || { rm -f "$verify_file"; backup_die "remote checksum mismatch for $blob"; }
  rm -f "$verify_file"
}

encrypted="$(grep -E '^ENCRYPTED_FILES=' "$manifest" | head -n 1 | cut -d= -f2-)"
[[ -n "$encrypted" ]] || backup_die "manifest contains no ENCRYPTED_FILES"
for name in $encrypted; do
  case "$name" in
    *[!A-Za-z0-9._-]*) backup_die "unsafe encrypted file name in manifest: $name" ;;
  esac
  file="$SET_DIR/$name"
  [[ -f "$file" && ! -L "$file" ]] || backup_die "encrypted artifact is missing or a symlink: $file"
  upload_one "$file" "$PREFIX/logical/$backup_id/$name"
done

# Manifest is small and non-secret; upload it last as the completeness marker.
upload_one "$manifest" "$PREFIX/logical/$backup_id/manifest.txt"

"$AZURE_DIR/backup-status.sh" update upload "$backup_id" "$SET_DIR" \
  || backup_die "cannot record upload status"
backup_log "upload verified for backup set $backup_id"
