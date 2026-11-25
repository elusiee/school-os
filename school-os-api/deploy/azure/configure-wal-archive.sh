#!/usr/bin/env bash
# Enable PostgreSQL 18 WAL archiving to pgBackRest and PROVE it works.
# This changes PostgreSQL configuration and RESTARTS the database container;
# run it only in a controlled maintenance window on the staging host.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
COMPOSE_FILE="$APP_DIR/docker-compose.yml"
OVERLAY_FILE="$APP_DIR/docker-compose.backup.yml"
BACKUP_ENV="$APP_DIR/.env.backup"
EXPECTED_PGDATA=/var/lib/postgresql/18/docker
ARCHIVE_BIN=/opt/pgbackrest/pgbackrest
ARCHIVE_LIB=/opt/pgbackrest/lib
BACKREST_CONFIG=/etc/pgbackrest/pgbackrest.conf
BACKUP_ROOT="$(backup_require_env "$BACKUP_ENV" BACKUP_ROOT 'backup config')"
SPOOL_HOST="$BACKUP_ROOT/pgbackrest-spool"
SPOOL_CONTAINER=/var/lib/postgresql/pgbackrest-spool

backup_require_root
backup_require_commands docker grep tr stat chown chmod touch rm
backup_require_deploy_env_files "$APP_DIR"

DB_ADMIN_USER="$(backup_db_admin_user "$APP_DIR")"
DB_ADMIN_DATABASE="$(backup_db_admin_database "$APP_DIR")"

for f in "$COMPOSE_FILE" "$OVERLAY_FILE" "$BACKUP_ENV" "$BACKUP_ROOT/pgbackrest/pgbackrest.conf"; do
  [[ -f "$f" && ! -L "$f" ]] || backup_die "required file is missing or a symlink: $f"
done
[[ -d "$SPOOL_HOST" && ! -L "$SPOOL_HOST" ]] || backup_die "spool directory is missing or a symlink: $SPOOL_HOST"

STANZA="$(backup_require_env "$BACKUP_ENV" PGBACKREST_STANZA 'backup config')"
[[ -x "$BACKUP_ROOT/pgbackrest-bin/pgbackrest" ]] \
  || backup_die "pgBackRest binary missing; run backup-extract-bin.sh first"

# Same four env files as deployment, plus the backup overlay.
compose() { backup_compose "$APP_DIR" 1 "$@"; }

container_status="$(docker inspect --format '{{.State.Status}}' school-mgt-database 2>/dev/null || true)"
[[ "$container_status" == "running" ]] || backup_die "PostgreSQL container is not running"

pgdata="$(compose exec -T postgres sh -c 'printf "%s" "$PGDATA"' 2>/dev/null | tr -d '\r\n')"
[[ "$pgdata" == "$EXPECTED_PGDATA" ]] \
  || backup_die "unexpected PGDATA '$pgdata' (expected '$EXPECTED_PGDATA'); stop before changing config"

# A. Determine the real identities and prove the UID arrangement is compatible.
pg_uid="$(compose exec -T postgres id -u postgres | tr -d '\r\n')"
pg_gid="$(compose exec -T postgres id -g postgres | tr -d '\r\n')"
[[ "$pg_uid" =~ ^[0-9]+$ && "$pg_gid" =~ ^[0-9]+$ ]] \
  || backup_die "cannot determine PostgreSQL uid/gid ('$pg_uid'/'$pg_gid')"
pgdata_stat="$(compose exec -T postgres stat -c '%u:%g %a' "$pgdata" | tr -d '\r\n')"
[[ "$pgdata_stat" == "$pg_uid:$pg_gid 700" ]] \
  || backup_die "PGDATA must be owned by postgres and mode 700, not '$pgdata_stat' (do not make it world-readable)"

# The image entrypoint applies BACKREST_UID/GID and drops to the pgbackrest user.
# Overriding it would leave the sidecar running as root and break this model.
entrypoint="$(docker inspect --format '{{json .Config.Entrypoint}}' school-mgt-pgbackrest 2>/dev/null || true)"
grep -q '/entrypoint.sh' <<< "$entrypoint" \
  || backup_die "pgBackRest sidecar must use the image entrypoint so BACKREST_UID/GID are applied"
sidecar_uid="$(compose exec -T pgbackrest id -u | tr -d '\r\n')"
sidecar_gid="$(compose exec -T pgbackrest id -g | tr -d '\r\n')"
sidecar_user="$(compose exec -T pgbackrest id -un | tr -d '\r\n')"
[[ "$sidecar_uid" == "$pg_uid" && "$sidecar_gid" == "$pg_gid" ]] \
  || backup_die "pgBackRest effective identity $sidecar_uid:$sidecar_gid does not match PostgreSQL $pg_uid:$pg_gid"
backup_log "pgBackRest effective identity: $sidecar_user ($sidecar_uid:$sidecar_gid)"

# Prove the sidecar can READ required PostgreSQL data without changing PGDATA modes.
pg_version_file="$(compose exec -T pgbackrest sh -c "test -r '$pgdata/PG_VERSION' && cat '$pgdata/PG_VERSION'" 2>&1 | tr -d '\r\n')" \
  || backup_die "pgBackRest sidecar cannot read PGDATA/PG_VERSION"
[[ "$pg_version_file" =~ ^[0-9]+$ ]] \
  || backup_die "unexpected PGDATA/PG_VERSION content: '$pg_version_file'"
backup_log "pgBackRest sidecar reads PGDATA/PG_VERSION=$pg_version_file"

# B. Prove the extracted binary/library set executes in the PostgreSQL container.
if ! compose exec -T postgres test -x "$ARCHIVE_BIN"; then
  backup_die "$ARCHIVE_BIN is not available inside the PostgreSQL container; check the overlay mount"
fi
ldd_out="$(compose exec -T postgres sh -c "LD_LIBRARY_PATH='$ARCHIVE_LIB' ldd '$ARCHIVE_BIN'" 2>&1)" \
  || backup_die "ldd could not inspect pgBackRest binary in PostgreSQL container"
grep -q 'not found' <<< "$ldd_out" \
  && backup_die "unresolved shared libraries for pgBackRest binary: $ldd_out"
if ! version_out="$(compose exec -T postgres sh -c "LD_LIBRARY_PATH='$ARCHIVE_LIB' '$ARCHIVE_BIN' --version" 2>&1)"; then
  backup_die "pgBackRest binary does not execute in PostgreSQL container: $version_out"
fi
backup_log "pgBackRest binary executes in PostgreSQL container: $version_out"

# C. Make both containers use ONE physical spool directory and prove it.
if ! compose config --services | grep -qx pgbackrest; then
  backup_die "backup overlay does not define the pgbackrest service"
fi
chown "$pg_uid:$pg_gid" "$SPOOL_HOST" || backup_die "cannot chown spool directory to $pg_uid:$pg_gid"
chmod 0700 "$SPOOL_HOST" || backup_die "cannot chmod spool directory"
spool_stat_pg="$(compose exec -T postgres stat -c '%u:%g %a' "$SPOOL_CONTAINER" | tr -d '\r\n')"
spool_stat_backrest="$(compose exec -T pgbackrest stat -c '%u:%g %a' "$SPOOL_CONTAINER" | tr -d '\r\n')"
[[ "$spool_stat_pg" == "$pg_uid:$pg_gid 700" && "$spool_stat_backrest" == "$pg_uid:$pg_gid 700" ]] \
  || backup_die "spool ownership/mode differs between containers: '$spool_stat_pg' / '$spool_stat_backrest'"
marker=".shared-spool-$$"
compose exec -T pgbackrest sh -c "printf ok > '$SPOOL_CONTAINER/$marker'" \
  || backup_die "pgBackRest sidecar cannot write spool directory"
if ! compose exec -T postgres sh -c "test -f '$SPOOL_CONTAINER/$marker' && grep -qx ok '$SPOOL_CONTAINER/$marker'"; then
  backup_die "PostgreSQL container cannot read the pgBackRest spool acknowledgement (mounts differ)"
fi
compose exec -T postgres rm -f "$SPOOL_CONTAINER/$marker" \
  || backup_die "cannot remove spool marker"
backup_log "PostgreSQL and pgBackRest share one physical spool directory (uid $pg_uid gid $pg_gid)"

# Verify the generated configuration is the one the sidecar actually uses.
config_check="$(compose exec -T pgbackrest sh -c 'printf "%s" "$PGBACKREST_CONFIG"; test -f "$PGBACKREST_CONFIG" && printf " OK"' 2>&1)" \
  || backup_die "sidecar cannot read its configuration: $config_check"
[[ "$config_check" == *"$BACKREST_CONFIG OK" ]] \
  || backup_die "sidecar is using an unexpected config path: '$config_check'"
grep -q "^pg1-path=$EXPECTED_PGDATA$" "$BACKUP_ROOT/pgbackrest/pgbackrest.conf" \
  || backup_die "generated pgBackRest configuration has wrong pg1-path"

archive_command="$ARCHIVE_BIN --stanza=$STANZA --config=$BACKREST_CONFIG archive-push %p"
backup_log "setting archive_mode=on, archive_timeout=60 and archive_command for stanza $STANZA"
if ! compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_ADMIN_USER" -d "$DB_ADMIN_DATABASE" \
     -c "ALTER SYSTEM SET archive_mode = on" \
     -c "ALTER SYSTEM SET archive_timeout = 60" \
     -c "ALTER SYSTEM SET archive_command = '$archive_command'"; then
  backup_die "failed to apply PostgreSQL archive settings"
fi

backup_log "restarting PostgreSQL so archive_mode takes effect (brief outage)"
compose restart postgres || backup_die "PostgreSQL restart failed"

# C. Verify actual PostgreSQL 18 settings and WAL directory after restart.
settings="$(compose exec -T postgres psql -At -U "$DB_ADMIN_USER" -d "$DB_ADMIN_DATABASE" \
  -c "SHOW archive_mode" -c "SHOW archive_timeout" -c "SHOW archive_command" \
      -c "SELECT current_setting('data_directory')" -c "SELECT count(*) FROM pg_ls_waldir()" 2>&1)" \
  || backup_die "cannot read PostgreSQL archive settings after restart"
mapfile -t setting_lines <<< "$settings"
[[ "${setting_lines[0]}" == "on" ]] || backup_die "archive_mode is not on: ${setting_lines[0]}"
[[ "${setting_lines[1]}" == "60" ]] || backup_die "archive_timeout is not 60: ${setting_lines[1]}"
[[ "${setting_lines[2]}" == "$archive_command" ]] || backup_die "archive_command mismatch: ${setting_lines[2]}"
[[ "${setting_lines[3]}" == "$EXPECTED_PGDATA" ]] || backup_die "data_directory changed: ${setting_lines[3]}"
[[ "${setting_lines[4]}" =~ ^[0-9]+$ ]] || backup_die "cannot list WAL directory"

if ! compose exec -T pgbackrest pgbackrest --stanza="$STANZA" stanza-create; then
  backup_die "pgBackRest stanza-create failed"
fi
if ! compose exec -T pgbackrest pgbackrest --stanza="$STANZA" check; then
  backup_die "pgBackRest check failed; WAL archiving is NOT working"
fi

# Force a real WAL segment and prove an actual segment reached the archive.
before_wal="$(compose exec -T postgres psql -At -U "$DB_ADMIN_USER" -d "$DB_ADMIN_DATABASE" \
  -c "SELECT last_archived_wal FROM pg_stat_archiver" | tr -d '\r\n')"
compose exec -T postgres psql -v ON_ERROR_STOP=1 -U "$DB_ADMIN_USER" -d "$DB_ADMIN_DATABASE" -c 'SELECT pg_switch_wal()' >/dev/null \
  || backup_die "cannot force WAL switch"
archived=""
for attempt in $(seq 1 30); do
  archived="$(compose exec -T postgres psql -At -U "$DB_ADMIN_USER" -d "$DB_ADMIN_DATABASE" \
    -c "SELECT last_archived_wal FROM pg_stat_archiver" | tr -d '\r\n')"
  [[ -n "$archived" && "$archived" != "$before_wal" ]] && break
  sleep 2
done
[[ -n "$archived" && "$archived" != "$before_wal" ]] \
  || backup_die "no new WAL segment was archived; archive_command is not working"
compose exec -T pgbackrest pgbackrest --stanza="$STANZA" check >/dev/null \
  || backup_die "pgBackRest check failed after WAL archive"

# Do NOT record a physical backup here. stanza-create/check only configures
# archiving; a physical backup is recorded solely by backup-physical.sh after
# a real pgBackRest backup succeeds.
"$AZURE_DIR/backup-wal-status.sh" update || backup_die "cannot record actual WAL archive status"
backup_log "WAL archiving configured and a real WAL segment was archived: $archived"
