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

# A parent backup script sets BACKUP_SKIP_LOCK=1 in the environment so the lock
# is not acquired twice. An explicit environment value wins over the file.
skip_lock="${BACKUP_SKIP_LOCK:-$(backup_bool_setting "$BACKUP_ENV" BACKUP_SKIP_LOCK 0)}"
case "$skip_lock" in 0|1) ;; *) backup_die "BACKUP_SKIP_LOCK must be 0 or 1" ;; esac
if [[ "$skip_lock" != "1" ]]; then
  lock_file="${BACKUP_LOCK:-$(backup_setting "$BACKUP_ENV" BACKUP_LOCK /run/school-os-deploy.lock)}"
  [[ "$lock_file" == /* ]] || backup_die "BACKUP_LOCK must be an absolute path: '$lock_file'"
  backup_lock "$lock_file" "backup upload"
fi

backup_require_root_only_file "$BACKUP_ENV"
[[ -d "$SET_DIR" && ! -L "$SET_DIR" ]] || backup_die "backup set directory is missing or a symlink: $SET_DIR"
manifest="$SET_DIR/manifest.txt"
VERIFY_ENCRYPTED_ONLY=1 backup_verify_manifest "$manifest"

ACCOUNT="$(backup_require_env "$BACKUP_ENV" BACKUP_AZURE_STORAGE_ACCOUNT 'backup config')"
CONTAINER="$(backup_require_env "$BACKUP_ENV" BACKUP_AZURE_CONTAINER 'backup config')"
PREFIX="$(backup_require_env "$BACKUP_ENV" BACKUP_AZURE_PREFIX 'backup config')"

backup_id="$(grep -E '^BACKUP_ID=' "$manifest" | head -n 1 | cut -d= -f2-)"
[[ -n "$backup_id" ]] || backup_die "manifest has no BACKUP_ID"
BACKUP_KIND="$(grep -E '^BACKUP_KIND=' "$manifest" | head -n 1 | cut -d= -f2-)"
case "$BACKUP_KIND" in
  logical) STATUS_KIND=upload-logical ;;
  files)   STATUS_KIND=upload-files ;;
  *) backup_die "unsupported BACKUP_KIND in manifest: '$BACKUP_KIND'" ;;
esac

# Establish and VERIFY the intended managed identity. Never trust a pre-existing
# `az account show` as proof that the correct identity is active.
backup_azure_login "$BACKUP_ENV"

MAX_RETRIES="$(backup_int_setting "$BACKUP_ENV" BACKUP_UPLOAD_RETRIES 3 1 10)"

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
  upload_one "$file" "$PREFIX/$BACKUP_KIND/$backup_id/$name"
done

# Manifest is small and non-secret; upload it last as the completeness marker.
upload_one "$manifest" "$PREFIX/$BACKUP_KIND/$backup_id/manifest.txt"

"$AZURE_DIR/backup-status.sh" update "$STATUS_KIND" "$backup_id" "$SET_DIR" \
  || backup_die "cannot record $BACKUP_KIND upload status"
backup_log "upload verified for backup set $backup_id"
