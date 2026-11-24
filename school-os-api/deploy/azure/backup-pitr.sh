#!/usr/bin/env bash
# Point-in-time recovery using pgBackRest into an ISOLATED target volume.
# The production database volume/container are refused. This script does not
# touch production data or start application containers.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

TARGET_VOLUME=""
TARGET_TIME=""
BACKUP_ENV="${BACKUP_ENV:-/opt/school-os/.env.backup}"
SECRETS_ENV="${SECRETS_ENV:-/opt/school-os/.env.backup-secrets}"
PGBACKREST_CONFIG_DIR="${PGBACKREST_CONFIG_DIR:-/opt/school-os/backups/pgbackrest}"
PGBACKREST_CONFIG_FILE="$PGBACKREST_CONFIG_DIR/pgbackrest.conf"
while [[ $# -gt 0 ]]; do
  case "$1" in
    --target-volume) TARGET_VOLUME="$2"; shift 2 ;;
    --target-time) TARGET_TIME="$2"; shift 2 ;;
    --env-file) BACKUP_ENV="$2"; shift 2 ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done
[[ -n "$TARGET_VOLUME" && -n "$TARGET_TIME" ]] \
  || { echo "usage: backup-pitr.sh --target-volume NAME --target-time 'UTC timestamp'" >&2; exit 2; }
backup_recovery_name_ok "$TARGET_VOLUME" \
  || { echo "PITR target volume must match so-recovery-<name>" >&2; exit 2; }
target_time_re='^[0-9]{4}-[0-9]{2}-[0-9]{2}[ T][0-9]{2}:[0-9]{2}:[0-9]{2}'
[[ "$TARGET_TIME" =~ $target_time_re ]] \
  || { echo "target time must be an ISO-8601 UTC timestamp" >&2; exit 2; }

backup_require_root
backup_require_commands docker grep stat
[[ -f "$BACKUP_ENV" && ! -L "$BACKUP_ENV" ]] || backup_die "backup env missing or symlink"
[[ -f "$SECRETS_ENV" && ! -L "$SECRETS_ENV" ]] || backup_die "backup secrets file missing or symlink"
secrets_mode="$(stat -c '%a' "$SECRETS_ENV")"
(( (8#$secrets_mode & 077) == 0 )) || backup_die "backup secrets file is accessible beyond root: $SECRETS_ENV ($secrets_mode)"
STANZA="$(backup_require_env "$BACKUP_ENV" PGBACKREST_STANZA 'backup config')"
[[ -f "$PGBACKREST_CONFIG_FILE" && ! -L "$PGBACKREST_CONFIG_FILE" ]] \
  || backup_die "generated pgBackRest configuration missing: $PGBACKREST_CONFIG_FILE"
grep -q '^pg1-path=/var/lib/postgresql/18/docker$' "$PGBACKREST_CONFIG_FILE" \
  || backup_die "generated pgBackRest configuration has unexpected pg1-path"
grep -q '^\['"$STANZA"'\]$' "$PGBACKREST_CONFIG_FILE" \
  || backup_die "stanza $STANZA missing from generated configuration"
IMAGE='woblerr/pgbackrest:2.60.1@sha256:3c403d2d866a4cce60d6defed0cd8296bd15012aae3f3c2f463bef5f48be0f14'

backup_validate_recovery_volume "$TARGET_VOLUME" pitr
backup_verify_recovery_volume_mount "$TARGET_VOLUME" /var/lib/postgresql
if [[ "$(docker inspect --format '{{.State.Status}}' school-mgt-database 2>/dev/null || true)" == "running" ]]; then
  backup_log "WARNING: production PostgreSQL is still running; isolated restore must use a separate host/VM"
fi

backup_log "restoring stanza $STANZA to $TARGET_TIME into isolated volume $TARGET_VOLUME"
# PGDATA for PostgreSQL 18 official image is /var/lib/postgresql/18/docker.
if ! docker run --rm \
     --env-file "$BACKUP_ENV" \
     --env-file "$SECRETS_ENV" \
     --env PGBACKREST_CONFIG=/etc/pgbackrest/pgbackrest.conf \
     -v "$TARGET_VOLUME:/var/lib/postgresql" \
     -v "$PGBACKREST_CONFIG_DIR:/etc/pgbackrest:ro" \
     -v /opt/school-os/backups/pgbackrest-spool:/var/lib/postgresql/pgbackrest-spool \
     "$IMAGE" \
     pgbackrest --stanza="$STANZA" --delta --type=time \
       --target="$TARGET_TIME" --target-action=promote restore; then
  backup_die "pgBackRest PITR restore failed"
fi

echo "PITR completed into $TARGET_VOLUME (isolated)."
echo "Next: start a disposable PostgreSQL container on that volume, run validation queries,"
echo "then verify application health and tenant isolation before considering any production use."
