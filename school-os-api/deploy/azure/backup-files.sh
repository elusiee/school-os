#!/usr/bin/env bash
# Consistency-aware backup of durable uploads and recovery-critical deployment
# configuration. Writes are quiesced for a short, explicit window: the backend
# container is stopped before the snapshot and always restarted afterwards.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
COMPOSE_FILE="$APP_DIR/docker-compose.yml"
OVERLAY_FILE="$APP_DIR/docker-compose.backup.yml"
BACKUP_ENV="$APP_DIR/.env.backup"
BACKUP_ROOT="$(backup_require_env "$BACKUP_ENV" BACKUP_ROOT 'backup config')"
GPG_RECIPIENT="$(backup_require_env "$BACKUP_ENV" BACKUP_GPG_RECIPIENT 'backup config')"
LOCK_FILE="$(backup_setting "$BACKUP_ENV" BACKUP_LOCK /run/school-os-deploy.lock)"
PINNED_ALPINE="$BACKUP_PINNED_ALPINE"

[[ $# -eq 1 && "$1" == "--quiesce" ]] || {
  echo "usage: backup-files.sh --quiesce  (stops/restarts backend briefly for a consistent snapshot)" >&2
  exit 2
}

backup_require_root
backup_require_commands docker tar grep mktemp cp mv chmod chown gpg
backup_require_deploy_env_files "$APP_DIR"
for f in "$COMPOSE_FILE" "$OVERLAY_FILE" "$BACKUP_ENV"; do
  [[ -f "$f" && ! -L "$f" ]] || backup_die "required file missing or symlink: $f"
done
[[ -x "$AZURE_DIR/backup-upload.sh" ]] || backup_die "backup-upload.sh missing or not executable"

# Same four env files as deployment, plus the backup overlay.
compose() { backup_compose "$APP_DIR" 1 "$@"; }

# Tenant deletion archives must live inside the persistent backend volume.
deletion_dir="$(backup_optional_env "$APP_DIR/.env.runtime" APP_DELETION_ARCHIVE_DIRECTORY 'runtime config')"
[[ -n "$deletion_dir" ]] || deletion_dir=/app/storage/tenant-archives
[[ "$deletion_dir" == /app/storage/* ]] \
  || backup_die "APP_DELETION_ARCHIVE_DIRECTORY '$deletion_dir' resolves outside the persistent /app/storage volume"

backup_lock "$LOCK_FILE" "files backup"
backup_id="$(backup_random_id)"
work_dir="$BACKUP_ROOT/.files-work.$backup_id"
final_dir="$BACKUP_ROOT/$backup_id"
mkdir -p "$work_dir" "$BACKUP_ROOT" || backup_die "cannot create backup work directories"
chmod 0700 "$work_dir" || backup_die "cannot secure work directory"

backend_running=0
hub_running=0
agent_running=0
restore_backend() {
  [[ "$backend_running" == "1" ]] || return 0
  if compose start backend >/dev/null 2>&1; then
    backend_running=0
    return 0
  fi
  echo "backup: CRITICAL - backend restart failed after files snapshot" >&2
  BACKUP_ENV="$BACKUP_ENV" "$AZURE_DIR/backup-status.sh" update files \
    "files-restart-failed-$backup_id" "$final_dir" >/dev/null 2>&1 || true
  return 1
}

# Beszel Hub uses a PocketBase database and the Agent stores its fingerprint, so
# both are stopped briefly for a consistent volume snapshot and always restarted.
restore_monitoring() {
  local rc=0
  [[ "$hub_running" == "1" ]] && { compose start beszel-hub >/dev/null 2>&1 || rc=1; }
  [[ "$agent_running" == "1" ]] && { compose start beszel-agent >/dev/null 2>&1 || rc=1; }
  if (( rc == 0 )); then
    hub_running=0
    agent_running=0
    return 0
  fi
  echo "backup: CRITICAL - Beszel restart failed after monitoring snapshot" >&2
  BACKUP_ENV="$BACKUP_ENV" "$AZURE_DIR/backup-status.sh" update files \
    "beszel-restart-failed-$backup_id" "$final_dir" >/dev/null 2>&1 || true
  return 1
}

handle_exit() {
  set +e
  restore_backend
  backend_rc=$?
  restore_monitoring
  monitoring_rc=$?
  set -e
  [[ "$backend_rc" -eq 0 && "$monitoring_rc" -eq 0 ]] || exit 1
}
trap handle_exit EXIT
trap 'handle_exit; exit 130' INT
trap 'handle_exit; exit 143' TERM

if [[ "$(docker inspect --format '{{.State.Status}}' school-mgt-backend 2>/dev/null || true)" == "running" ]]; then
  backend_running=1
  compose stop backend >/dev/null \
    || backup_die "cannot stop backend for consistent snapshot"
fi

uploads_tar="$work_dir/uploads.tar"
docker run --rm -v school-mgt-backend-data:/data:ro "$PINNED_ALPINE" \
  tar -C /data -cf - . > "$uploads_tar" \
  || backup_die "upload snapshot failed"
[[ -s "$uploads_tar" ]] || backup_die "empty upload snapshot"
tar -tf "$uploads_tar" >/dev/null || backup_die "upload tar is unreadable"

# Beszel volumes are live monitoring state. Stop the Hub/Agent briefly, snapshot
# both volumes with the same pinned utility image, then restore their original
# running state via the EXIT trap.
for volume in school-mgt-beszel-data school-mgt-beszel-agent-data; do
  docker volume inspect "$volume" >/dev/null 2>&1 \
    || backup_die "required Beszel volume is missing: $volume"
done
hub_status="$(docker inspect --format '{{.State.Status}}' school-mgt-beszel-hub 2>/dev/null || true)"
agent_status="$(docker inspect --format '{{.State.Status}}' school-mgt-beszel-agent 2>/dev/null || true)"
if [[ "$hub_status" == "running" || "$agent_status" == "running" ]]; then
  [[ "$hub_status" != "running" ]] || hub_running=1
  [[ "$agent_status" != "running" ]] || agent_running=1
  compose stop beszel-hub beszel-agent >/dev/null \
    || backup_die "cannot stop Beszel services for consistent snapshot"
fi

beszel_hub_tar="$work_dir/beszel_hub.tar"
docker run --rm -v school-mgt-beszel-data:/data:ro "$PINNED_ALPINE" \
  tar -C /data -cf - . > "$beszel_hub_tar" \
  || backup_die "Beszel Hub volume snapshot failed"
[[ -s "$beszel_hub_tar" ]] || backup_die "empty Beszel Hub snapshot"
tar -tf "$beszel_hub_tar" >/dev/null || backup_die "Beszel Hub tar is unreadable"

beszel_agent_tar="$work_dir/beszel_agent.tar"
docker run --rm -v school-mgt-beszel-agent-data:/data:ro "$PINNED_ALPINE" \
  tar -C /data -cf - . > "$beszel_agent_tar" \
  || backup_die "Beszel Agent volume snapshot failed"
[[ -s "$beszel_agent_tar" ]] || backup_die "empty Beszel Agent snapshot"
tar -tf "$beszel_agent_tar" >/dev/null || backup_die "Beszel Agent tar is unreadable"

config_tar="$work_dir/config.tar"
config_list="$work_dir/config-files.txt"
{
  printf '%s\n' \
    "$APP_DIR/docker-compose.yml" \
    "$APP_DIR/docker-compose.backup.yml" \
    "$APP_DIR/postgres-init/00-create-databases.sh" \
    "$APP_DIR/postgres-init/10-provision-roles.sh" \
    "$APP_DIR/.env.database" \
    "$APP_DIR/.env.migration" \
    "$APP_DIR/.env.runtime" \
    "$APP_DIR/.env.admin" \
    "$APP_DIR/.env.monitoring" \
    "$APP_DIR/.env.deploy" \
    "$APP_DIR/.env.backup"
} > "$config_list"
while IFS= read -r file; do
  [[ -f "$file" && ! -L "$file" ]] || backup_die "required config file missing or symlink: $file"
done < "$config_list"
tar --numeric-owner -p -cf "$config_tar" -C "$APP_DIR" \
  docker-compose.yml docker-compose.backup.yml postgres-init \
  .env.database .env.migration .env.runtime .env.admin .env.monitoring .env.deploy .env.backup \
  || backup_die "configuration archive failed"
tar -tf "$config_tar" >/dev/null || backup_die "configuration tar is unreadable"

restore_backend || backup_die "backend could not be restored to its original running state"
restore_monitoring || backup_die "Beszel services could not be restored to their original running state"

manifest="$work_dir/manifest.txt"
: > "$manifest"
backup_manifest_add "$manifest" BACKUP_KIND files
backup_manifest_add "$manifest" BACKUP_ID "$backup_id"
backup_manifest_add "$manifest" UTC "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
backup_manifest_add "$manifest" QUIESCE "backend and Beszel services stopped for snapshot"
backup_manifest_add "$manifest" BACKUP_STATUS running
backup_manifest_add_file "$manifest" uploads "$uploads_tar"
backup_manifest_add_file "$manifest" config "$config_tar"
backup_manifest_add_file "$manifest" beszel_hub "$beszel_hub_tar"
backup_manifest_add_file "$manifest" beszel_agent "$beszel_agent_tar"

encrypted=()
for file in "$uploads_tar" "$config_tar" "$beszel_hub_tar" "$beszel_agent_tar"; do
  backup_encrypt "$file" "${file}.gpg" "$GPG_RECIPIENT"
  encrypted+=("$(basename "${file}.gpg")")
  safe_name="enc_$(basename "$file" | tr '.' '_')"
  backup_manifest_add_file "$manifest" "$safe_name" "${file}.gpg"
done
backup_manifest_add "$manifest" ENCRYPTED_FILES "${encrypted[*]}"
backup_manifest_add "$manifest" BACKUP_STATUS complete
backup_verify_manifest "$manifest"

mkdir -p "$final_dir" || backup_die "cannot create $final_dir"
# Match the group used by backup_atomic_publish so the uploader/verifier can
# traverse the published set; no world access is granted.
chown root:empuci "$final_dir" || backup_die "cannot chown $final_dir"
chmod 0750 "$final_dir" || backup_die "cannot chmod $final_dir"
for file in "$manifest" "${encrypted[@]/#/$work_dir/}"; do
  backup_atomic_publish "$file" "$final_dir/$(basename "$file")" empuci 0640
done

APP_DIR="$APP_DIR" BACKUP_ENV="$BACKUP_ENV" BACKUP_SET_DIR="$final_dir" BACKUP_SKIP_LOCK=1 \
  "$AZURE_DIR/backup-upload.sh" || backup_die "upload failed for files backup $backup_id"
"$AZURE_DIR/backup-status.sh" update files "files-$backup_id" "$final_dir" \
  || backup_die "cannot record files backup status"
rm -rf "$work_dir"
backup_log "files and configuration backup complete: $backup_id"
