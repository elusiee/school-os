#!/usr/bin/env bash
# Backup status record and freshness checks. Contains no secrets or school data.
# Database logical backups and files/configuration backups are SEPARATE kinds.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
BACKUP_ENV="${BACKUP_ENV:-$APP_DIR/.env.backup}"
BACKUP_ROOT="$(backup_require_env "$BACKUP_ENV" BACKUP_ROOT 'backup config')"
STATUS_FILE="$BACKUP_ROOT/backup-status.txt"

usage() {
  echo "usage: backup-status.sh update <physical|wal|logical|files|upload-logical|upload-files|offline> <id> [set-dir] [epoch]" >&2
  echo "       backup-status.sh check" >&2
  exit 2
}

now_epoch() { date -u +%s; }

update_status() {
  local kind="$1" id="$2" dir="${3:-}" epoch_arg="${4:-}" tmp epoch
  case "$kind" in physical|wal|logical|files|upload-logical|upload-files|offline) ;; *) usage ;; esac
  [[ -n "$id" ]] || usage
  # The WAL record MUST use the real pg_stat_archiver timestamp. Never let a
  # failed/absent argument silently become the current monitoring time.
  if [[ "$kind" == "wal" && ! "$epoch_arg" =~ ^[0-9]+$ ]]; then
    backup_die "WAL status update requires the actual archive epoch"
  fi
  mkdir -p "$BACKUP_ROOT" || backup_die "cannot create $BACKUP_ROOT"
  tmp="$(mktemp "$BACKUP_ROOT/.status.tmp.XXXXXX")" || backup_die "cannot create status temp file"
  if [[ -f "$STATUS_FILE" ]]; then cp "$STATUS_FILE" "$tmp"; else : > "$tmp"; fi
  grep -Ev "^last_${kind}_(utc|epoch|id|dir)=" "$tmp" > "$tmp.new" || true
  mv -f "$tmp.new" "$tmp" || { rm -f "$tmp" "$tmp.new"; backup_die "cannot update status temp file"; }
  epoch="$epoch_arg"
  [[ "$epoch" =~ ^[0-9]+$ ]] || epoch="$(now_epoch)"
  {
    printf 'last_%s_utc=%s\n' "$kind" "$(date -u -d "@$epoch" +%Y-%m-%dT%H:%M:%SZ)"
    printf 'last_%s_epoch=%s\n' "$kind" "$epoch"
    printf 'last_%s_id=%s\n' "$kind" "$id"
    [[ -z "$dir" ]] || printf 'last_%s_dir=%s\n' "$kind" "$dir"
  } >> "$tmp"
  chmod 0640 "$tmp" || { rm -f "$tmp"; backup_die "cannot chmod status file"; }
  chown root:empuci "$tmp" || { rm -f "$tmp"; backup_die "cannot chown status file"; }
  mv -f "$tmp" "$STATUS_FILE" || { rm -f "$tmp"; backup_die "cannot publish status file"; }
}

check_status() {
  [[ -f "$STATUS_FILE" && ! -L "$STATUS_FILE" ]] || backup_die "no backup status file at $STATUS_FILE"
  local kind key epoch age max max_seconds failures=0
  for kind in physical wal logical files upload-logical upload-files; do
    key="last_${kind}_epoch"
    epoch="$(grep -E "^${key}=" "$STATUS_FILE" | head -n 1 | cut -d= -f2-)"
    [[ "$epoch" =~ ^[0-9]+$ ]] || { echo "MISSING $kind backup timestamp" >&2; failures=$((failures+1)); continue; }
    age=$(( $(now_epoch) - epoch ))
    (( age >= 0 )) || { echo "invalid future timestamp for $kind" >&2; failures=$((failures+1)); continue; }
    case "$kind" in
      physical) max="$(backup_int_setting "$BACKUP_ENV" BACKUP_MAX_PHYSICAL_AGE_HOURS 26 1 720)" ;;
      wal)      max="$(backup_int_setting "$BACKUP_ENV" BACKUP_MAX_WAL_AGE_MINUTES 5 1 1440)" ;;
      logical)  max="$(backup_int_setting "$BACKUP_ENV" BACKUP_MAX_LOGICAL_AGE_HOURS 26 1 720)" ;;
      files)    max="$(backup_int_setting "$BACKUP_ENV" BACKUP_MAX_FILES_AGE_HOURS 26 1 720)" ;;
      upload-logical) max="$(backup_int_setting "$BACKUP_ENV" BACKUP_MAX_UPLOAD_AGE_HOURS 26 1 720)" ;;
      upload-files)   max="$(backup_int_setting "$BACKUP_ENV" BACKUP_MAX_UPLOAD_AGE_HOURS 26 1 720)" ;;
    esac
    if [[ "$kind" == "wal" ]]; then
      max_seconds=$(( max * 60 ))
    else
      max_seconds=$(( max * 3600 ))
    fi
    if (( age > max_seconds )); then
      echo "STALE $kind backup: age ${age}s exceeds ${max_seconds}s" >&2
      failures=$((failures+1))
    else
      echo "OK $kind backup age ${age}s"
    fi
  done
  if grep -Eq '^last_offline_epoch=' "$STATUS_FILE"; then
    echo "INFO offline copy record present (administrator-verified)"
  else
    echo "INFO no offline copy record yet"
  fi
  (( failures == 0 )) || backup_die "backup status check failed with $failures problem(s)"
}

[[ $# -ge 1 ]] || usage
case "$1" in
  update) [[ $# -ge 3 ]] || usage; update_status "$2" "$3" "${4:-}" "${5:-}" ;;
  check) check_status ;;
  *) usage ;;
esac
