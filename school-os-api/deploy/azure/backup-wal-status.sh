#!/usr/bin/env bash
# WAL-age monitoring from ACTUAL PostgreSQL archive state, not from a merely
# successful pgBackRest check. Records last successful archive, last attempt,
# last failure, backlog and source availability.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
COMPOSE_FILE="$APP_DIR/docker-compose.yml"
OVERLAY_FILE="$APP_DIR/docker-compose.backup.yml"
BACKUP_ENV="$APP_DIR/.env.backup"
BACKUP_ROOT="$(backup_require_env "$BACKUP_ENV" BACKUP_ROOT 'backup config')"
WAL_STATUS_FILE="$BACKUP_ROOT/wal-status.txt"
# Thresholds are plain data read with the safe parser, never shell-sourced.
MAX_AGE_MIN="$(backup_int_setting "$BACKUP_ENV" BACKUP_MAX_WAL_AGE_MINUTES 5 1 1440)"
ALERT_AGE_MIN="$(backup_int_setting "$BACKUP_ENV" BACKUP_WAL_ALERT_MINUTES 4 1 1439)"
(( ALERT_AGE_MIN < MAX_AGE_MIN )) \
  || backup_die "BACKUP_WAL_ALERT_MINUTES must be below BACKUP_MAX_WAL_AGE_MINUTES"

backup_require_commands docker grep awk tr date wc
backup_require_deploy_env_files "$APP_DIR"
for f in "$COMPOSE_FILE" "$OVERLAY_FILE" "$BACKUP_ENV"; do
  [[ -f "$f" && ! -L "$f" ]] || backup_die "required file missing or symlink: $f"
done

DB_ADMIN_USER="$(backup_db_admin_user "$APP_DIR")"
DB_ADMIN_DATABASE="$(backup_db_admin_database "$APP_DIR")"

# Same four env files as deployment, plus the backup overlay.
compose() { backup_compose "$APP_DIR" 1 "$@"; }

source_available=0
stats="$(compose exec -T postgres psql -At -F '|' -U "$DB_ADMIN_USER" -d "$DB_ADMIN_DATABASE" \
  -c "SELECT coalesce(last_archived_wal,''), coalesce(last_archived_time::text,'epoch'), coalesce(last_failed_wal,''), coalesce(last_failed_time::text,'epoch'), failed_count, archived_count FROM pg_stat_archiver" 2>&1)" \
  && source_available=1 || true
if [[ "$source_available" -ne 1 ]]; then
  echo "WAL_MONITOR_UNAVAILABLE: cannot query pg_stat_archiver: $stats" >&2
  printf 'source=unavailable\nchecked_utc=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" > "$WAL_STATUS_FILE.tmp"
  mv -f "$WAL_STATUS_FILE.tmp" "$WAL_STATUS_FILE"
  exit 3
fi

IFS='|' read -r last_wal last_time last_failed_wal last_failed_time failed_count archived_count <<< "$stats"
[[ -n "$last_wal" && "$last_time" != "epoch" ]] && have_archive=1 || have_archive=0
last_epoch=0
if [[ "$have_archive" -eq 1 ]]; then
  last_epoch="$(date -u -d "$last_time" +%s 2>/dev/null || printf 0)"
  [[ "$last_epoch" =~ ^[0-9]+$ ]] || last_epoch=0
fi
failed_epoch=0
if [[ "$last_failed_time" != "epoch" ]]; then
  failed_epoch="$(date -u -d "$last_failed_time" +%s 2>/dev/null || printf 0)"
fi
wal_dir="$(compose exec -T postgres psql -At -U "$DB_ADMIN_USER" -d "$DB_ADMIN_DATABASE" -c 'SHOW data_directory' | tr -d '\r\n')"
backlog="$(compose exec -T postgres sh -c "ls -1 '$wal_dir/pg_wal/archive_status'/*.ready 2>/dev/null | wc -l" 2>/dev/null | tr -d '\r\n')"
[[ "$backlog" =~ ^[0-9]+$ ]] || backlog=0

# PostgreSQL exposes the last SUCCESSFUL WAL in last_archived_wal and the last
# FAILED WAL in last_failed_wal. There is no separate last-attempt field, so we
# infer the most recent attempt from the newer timestamp and label it clearly.
last_attempt_wal="$last_wal"
attempt_basis="last-successful-archive"
if [[ "$last_failed_time" != "epoch" && -n "$last_failed_wal" \
      && "$failed_epoch" -ge "$last_epoch" ]]; then
  last_attempt_wal="$last_failed_wal"
  attempt_basis="inferred-from-last-failure"
fi

now="$(date -u +%s)"
age=0
[[ "$last_epoch" -gt 0 ]] && age=$(( now - last_epoch ))
(( age < 0 )) && age=0
status=healthy
if [[ "$have_archive" -eq 0 ]]; then status=no_archive_ever
elif (( age > MAX_AGE_MIN * 60 )); then status=stale
elif (( age > ALERT_AGE_MIN * 60 )); then status=warning
fi
if (( failed_count > 0 )) && (( failed_epoch >= last_epoch )); then status=failed_archive; fi
if (( backlog > 1 )); then status=backlog; fi

tmp="$(mktemp "$BACKUP_ROOT/.walstatus.XXXXXX")" || backup_die "cannot create WAL status temp file"
{
  printf 'source=pg_stat_archiver\n'
  printf 'checked_utc=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  printf 'last_archived_wal=%s\n' "$last_wal"
  printf 'last_archived_time=%s\n' "$last_time"
  printf 'last_archived_epoch=%s\n' "$last_epoch"
  printf 'archive_age_seconds=%s\n' "$age"
  printf 'last_attempt_wal=%s\n' "$last_attempt_wal"
  printf 'last_attempt_wal_basis=%s\n' "$attempt_basis"
  printf 'last_failed_wal=%s\n' "$last_failed_wal"
  printf 'last_failed_time=%s\n' "$last_failed_time"
  printf 'last_failed_epoch=%s\n' "$failed_epoch"
  printf 'failed_count=%s\n' "$failed_count"
  printf 'archived_count=%s\n' "$archived_count"
  printf 'ready_backlog=%s\n' "$backlog"
  printf 'status=%s\n' "$status"
  printf 'max_age_minutes=%s\n' "$MAX_AGE_MIN"
  printf 'alert_age_minutes=%s\n' "$ALERT_AGE_MIN"
  printf 'note=pgbackrest check success is not proof of recent WAL delivery\n'
} > "$tmp" || { rm -f "$tmp"; backup_die "cannot write WAL status"; }
chmod 0640 "$tmp" || { rm -f "$tmp"; backup_die "cannot chmod WAL status"; }
chown root:empuci "$tmp" || { rm -f "$tmp"; backup_die "cannot chown WAL status"; }
mv -f "$tmp" "$WAL_STATUS_FILE" || backup_die "cannot publish WAL status"

if [[ "${1:-}" == "update" && "$have_archive" -eq 1 ]]; then
  "$AZURE_DIR/backup-status.sh" update wal "$last_wal" "$WAL_STATUS_FILE" "$last_epoch" \
    || backup_die "cannot update central WAL status"
fi

case "${1:-check}" in
  update) ;;
  check|*)
    case "$status" in
      healthy) echo "WAL archive healthy: age ${age}s, WAL $last_wal" ;;
      warning) echo "WAL archive warning: age ${age}s exceeds alert threshold ${ALERT_AGE_MIN}m" >&2 ;;
      stale) echo "WAL archive STALE: age ${age}s exceeds RPO threshold ${MAX_AGE_MIN}m" >&2 ;;
      failed_archive) echo "WAL archive FAILURE: last failed WAL $last_failed_wal at $last_failed_time" >&2 ;;
      no_archive_ever) echo "WAL archive has NEVER succeeded" >&2 ;;
      backlog) echo "WAL archive backlog: $backlog ready segments" >&2 ;;
    esac
    [[ "$status" == "healthy" ]] || exit 1
    ;;
esac
