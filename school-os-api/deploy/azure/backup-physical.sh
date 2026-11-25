#!/usr/bin/env bash
# pgBackRest physical backup runner: weekly full / daily incremental.
# Scheduling is administrator-managed (cron or systemd timer); this script
# refuses invalid input and fails closed when WAL or repository checks fail.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
COMPOSE_FILE="$APP_DIR/docker-compose.yml"
OVERLAY_FILE="$APP_DIR/docker-compose.backup.yml"
BACKUP_ENV="$APP_DIR/.env.backup"
[[ $# -eq 1 ]] || { echo "usage: backup-physical.sh full|incr" >&2; exit 2; }
TYPE="$1"
[[ "$TYPE" == "full" || "$TYPE" == "incr" ]] || { echo "invalid backup type: $TYPE" >&2; exit 2; }

backup_require_root
backup_require_commands docker
backup_require_deploy_env_files "$APP_DIR"
for f in "$COMPOSE_FILE" "$OVERLAY_FILE" "$BACKUP_ENV"; do
  [[ -f "$f" && ! -L "$f" ]] || backup_die "required file is missing or a symlink: $f"
done
STANZA="$(backup_require_env "$BACKUP_ENV" PGBACKREST_STANZA 'backup config')"
LOCK_FILE="$(backup_setting "$BACKUP_ENV" BACKUP_LOCK /run/school-os-deploy.lock)"
BACKUP_ROOT="$(backup_require_env "$BACKUP_ENV" BACKUP_ROOT 'backup config')"

backup_lock "$LOCK_FILE" "physical backup"

# Same four env files as deployment, plus the backup overlay.
compose() { backup_compose "$APP_DIR" 1 "$@"; }

if ! compose exec -T pgbackrest pgbackrest --stanza="$STANZA" check; then
  backup_die "pgBackRest check failed; refusing to run backup while WAL archiving is broken"
fi
if ! compose exec -T pgbackrest pgbackrest --stanza="$STANZA" --type="$TYPE" backup; then
  backup_die "pgBackRest $TYPE backup failed"
fi
if ! compose exec -T pgbackrest pgbackrest --stanza="$STANZA" check; then
  backup_die "post-backup pgBackRest check failed"
fi

"$AZURE_DIR/backup-status.sh" update physical "pgbackrest-$TYPE" "$BACKUP_ROOT/pgbackrest" \
  || backup_die "cannot record physical backup status"
"$AZURE_DIR/backup-wal-status.sh" update || backup_die "cannot record actual WAL archive status"
backup_log "pgBackRest $TYPE backup complete for stanza $STANZA"
