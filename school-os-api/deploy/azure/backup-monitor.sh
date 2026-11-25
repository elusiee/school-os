#!/usr/bin/env bash
# Non-secret backup health check suitable for a cron timer or monitoring probe.
# Exits non-zero when a backup stream is stale or a pgBackRest check fails.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
BACKUP_ENV="$APP_DIR/.env.backup"
OVERLAY_FILE="$APP_DIR/docker-compose.backup.yml"
CHECK_PGBACKREST="$(backup_bool_setting "$BACKUP_ENV" BACKUP_MONITOR_PGBACKREST 0)"

[[ -f "$BACKUP_ENV" && ! -L "$BACKUP_ENV" ]] || backup_die "backup env missing or symlink"
backup_require_deploy_env_files "$APP_DIR"
STANZA="$(backup_require_env "$BACKUP_ENV" PGBACKREST_STANZA 'backup config')"

# Refresh the central WAL record from the REAL pg_stat_archiver timestamp
# before any freshness check. A previous check's timestamp is never reused,
# and the monitoring clock is never substituted for the archive time.
"$AZURE_DIR/backup-wal-status.sh" update || backup_die "cannot refresh WAL status from pg_stat_archiver"
"$AZURE_DIR/backup-wal-status.sh" check || backup_die "actual WAL archive freshness check failed"
"$AZURE_DIR/backup-status.sh" check || backup_die "backup freshness check failed (logical and files are separate)"

if [[ "$CHECK_PGBACKREST" == "1" ]]; then
  [[ -f "$OVERLAY_FILE" && ! -L "$OVERLAY_FILE" ]] || backup_die "backup overlay missing or symlink"
  backup_compose "$APP_DIR" 1 exec -T pgbackrest pgbackrest --stanza="$STANZA" check \
    || backup_die "pgBackRest archive check failed; WAL archiving may be broken"
fi

echo "backup monitoring OK (no secrets printed)"
