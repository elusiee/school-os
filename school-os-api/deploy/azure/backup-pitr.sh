#!/usr/bin/env bash
# Point-in-time recovery using pgBackRest into an ISOLATED target volume.
# Production volume/container are refused; no application container is started.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
TARGET_VOLUME=""
TARGET_TIME=""
BACKUP_ENV="${BACKUP_ENV:-$APP_DIR/.env.backup}"
SECRETS_ENV="${SECRETS_ENV:-$APP_DIR/.env.backup-secrets}"
IMAGE='woblerr/pgbackrest:2.60.1@sha256:3c403d2d866a4cce60d6defed0cd8296bd15012aae3f3c2f463bef5f48be0f14'
# Same identity, config permissions and spool path as the normal sidecar.
PG_RUNTIME_UID=70
PG_RUNTIME_GID=70
BACKREST_CONFIG=/etc/pgbackrest/pgbackrest.conf
SPOOL_CONTAINER=/var/lib/postgresql/pgbackrest-spool
EXPECTED_PGDATA=/var/lib/postgresql/18/docker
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

# A COMPLETE timestamp with an explicit timezone is required; trailing input
# (e.g. a second timestamp or trailing text) is rejected.
target_time_re='^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\.[0-9]+)?(Z|[+-][0-9]{2}:[0-9]{2})$'
[[ "$TARGET_TIME" =~ $target_time_re ]] \
  || { echo "target time must be a full ISO-8601 timestamp with timezone (e.g. 2026-01-02T03:04:05Z)" >&2; exit 2; }
backup_require_root
backup_require_commands docker grep stat
backup_require_root_only_file "$BACKUP_ENV"
backup_require_root_only_file "$SECRETS_ENV"

BACKUP_ROOT="$(backup_require_env "$BACKUP_ENV" BACKUP_ROOT 'backup config')"
CONFIG_DIR="$BACKUP_ROOT/pgbackrest"
SPOOL_HOST="$BACKUP_ROOT/pgbackrest-spool"
CONFIG_FILE="$CONFIG_DIR/pgbackrest.conf"
LOCK_FILE="$(backup_setting "$BACKUP_ENV" BACKUP_LOCK /run/school-os-deploy.lock)"

STANZA="$(backup_require_env "$BACKUP_ENV" PGBACKREST_STANZA 'backup config')"
[[ -f "$CONFIG_FILE" && ! -L "$CONFIG_FILE" ]] \
  || backup_die "generated pgBackRest configuration missing: $CONFIG_FILE"
config_mode="$(stat -c '%a' "$CONFIG_FILE")"
config_owner="$(stat -c '%u:%g' "$CONFIG_FILE")"
[[ "$config_mode" == "644" && "$config_owner" == "0:0" ]] \
  || backup_die "pgBackRest configuration must be root:root 0644, not $config_owner $config_mode"
[[ -d "$SPOOL_HOST" && ! -L "$SPOOL_HOST" ]] || backup_die "spool directory missing: $SPOOL_HOST"
spool_owner="$(stat -c '%u:%g' "$SPOOL_HOST")"
[[ "$spool_owner" == "$PG_RUNTIME_UID:$PG_RUNTIME_GID" ]] \
  || backup_die "spool directory must be owned by $PG_RUNTIME_UID:$PG_RUNTIME_GID, not $spool_owner"

grep -q "^pg1-path=$EXPECTED_PGDATA$" "$CONFIG_FILE" \
  || backup_die "generated pgBackRest configuration has unexpected pg1-path"
grep -q '^\['"$STANZA"'\]$' "$CONFIG_FILE" \
  || backup_die "stanza $STANZA missing from generated configuration"

backup_recovery_name_ok "$TARGET_VOLUME" \
  || { echo "PITR target volume must match so-recovery-<name>" >&2; exit 2; }
backup_validate_recovery_volume "$TARGET_VOLUME" pitr
backup_verify_recovery_volume_mount "$TARGET_VOLUME" /var/lib/postgresql
# Fail closed: a same-host PITR shares the live WAL spool and the pgBackRest
# repository identity with production. The labelled target volume alone is not
# sufficient isolation while the production database is running.
prod_status="$(docker inspect --format '{{.State.Status}}' school-mgt-database 2>/dev/null || true)"
[[ "$prod_status" != "running" ]] \
  || backup_die "production PostgreSQL is running; perform PITR on a separate recovery host/VM"

backup_lock "$LOCK_FILE" "PITR restore"

# Verify the standalone container applies the SAME effective identity as the
# Compose sidecar before any restore. The pinned image entrypoint applies
# BACKREST_UID/GID and drops via gosu, so id -u/-g inside it is authoritative.
identity_out="$(docker run --rm \
      --env-file "$BACKUP_ENV" \
      --env-file "$SECRETS_ENV" \
      --env BACKREST_UID="$PG_RUNTIME_UID" \
      --env BACKREST_GID="$PG_RUNTIME_GID" \
      --env PGBACKREST_CONFIG="$BACKREST_CONFIG" \
      "$IMAGE" sh -c 'id -u; id -g' 2>&1 | tr -d '\r')" \
  || backup_die "cannot verify PITR container identity: $identity_out"
# `id -u; id -g` emits exactly two lines. Remove only CR (never the newline
# separator), then validate each value independently.
mapfile -t identity_lines <<< "$identity_out"
[[ ${#identity_lines[@]} -eq 2 ]] \
  || backup_die "malformed PITR container identity output (expected 2 lines): $identity_out"
eff_uid="${identity_lines[0]}"
eff_gid="${identity_lines[1]}"
[[ "$eff_uid" =~ ^[0-9]+$ ]] \
  || backup_die "malformed PITR container UID: '$eff_uid'"
[[ "$eff_gid" =~ ^[0-9]+$ ]] \
  || backup_die "malformed PITR container GID: '$eff_gid'"
[[ "$eff_uid" == "$PG_RUNTIME_UID" ]] \
  || backup_die "PITR container UID $eff_uid does not match $PG_RUNTIME_UID"
[[ "$eff_gid" == "$PG_RUNTIME_GID" ]] \
  || backup_die "PITR container GID $eff_gid does not match $PG_RUNTIME_GID"
backup_log "PITR container effective identity: $eff_uid:$eff_gid"

backup_log "restoring stanza $STANZA to $TARGET_TIME into isolated volume $TARGET_VOLUME"
if ! docker run --rm \
      --env-file "$BACKUP_ENV" \
      --env-file "$SECRETS_ENV" \
      --env BACKREST_UID="$PG_RUNTIME_UID" \
      --env BACKREST_GID="$PG_RUNTIME_GID" \
      --env PGBACKREST_CONFIG="$BACKREST_CONFIG" \
      -v "$TARGET_VOLUME:/var/lib/postgresql" \
      -v "$CONFIG_DIR:/etc/pgbackrest:ro" \
      -v "$SPOOL_HOST:$SPOOL_CONTAINER:rw" \
      "$IMAGE" \
      pgbackrest --stanza="$STANZA" --delta --type=time \
        --target="$TARGET_TIME" --target-action=promote restore; then
  backup_die "pgBackRest PITR restore failed"
fi

echo "PITR completed into $TARGET_VOLUME (isolated)."
echo "Next: start a disposable PostgreSQL container on that volume, run validation queries,"
echo "then verify application health and tenant isolation before considering any production use."
