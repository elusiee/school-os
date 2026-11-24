#!/usr/bin/env bash
# Generate root-controlled pgBackRest configuration from backup env files.
# No secret values are written by this script; the cipher pass stays in the
# root-only .env.backup-secrets file and is injected through the environment.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
BACKUP_ENV="$APP_DIR/.env.backup"
SECRETS_ENV="$APP_DIR/.env.backup-secrets"

backup_require_root
for f in "$BACKUP_ENV" "$SECRETS_ENV"; do
  [[ -f "$f" && ! -L "$f" ]] || backup_die "required file is missing or a symlink: $f"
  mode="$(stat -c '%a' "$f")"
  (( (8#$mode & 077) == 0 )) || backup_die "backup secret/config file is accessible beyond root: $f ($mode)"
done

STANZA="$(backup_require_env "$BACKUP_ENV" PGBACKREST_STANZA 'backup config')"
ACCOUNT="$(backup_require_env "$BACKUP_ENV" PGBACKREST_REPO_AZURE_ACCOUNT 'backup config')"
CONTAINER="$(backup_require_env "$BACKUP_ENV" PGBACKREST_REPO_AZURE_CONTAINER 'backup config')"
PREFIX="$(backup_require_env "$BACKUP_ENV" BACKUP_AZURE_PREFIX 'backup config')"
FULL_DAYS="$(backup_require_env "$BACKUP_ENV" BACKUP_RETAIN_FULL_DAYS 'backup config')"
DIFF_COUNT="$(backup_require_env "$BACKUP_ENV" BACKUP_RETAIN_DIFF 'backup config')"
CIPHER_PASS="$(backup_require_env "$SECRETS_ENV" PGBACKREST_REPO1_CIPHER_PASS 'backup secrets')"
[[ "${#CIPHER_PASS}" -ge 32 ]] || backup_die "PGBACKREST_REPO1_CIPHER_PASS must be at least 32 characters"
for value in "$STANZA" "$ACCOUNT" "$CONTAINER" "$PREFIX"; do
  [[ "$value" != REPLACE_* ]] || backup_die "backup configuration still contains placeholders"
  [[ "$value" =~ ^[A-Za-z0-9._/-]+$ ]] || backup_die "invalid backup configuration value: $value"
done
for value in "$FULL_DAYS" "$DIFF_COUNT"; do
  [[ "$value" =~ ^[0-9]+$ ]] && (( value > 0 )) || backup_die "retention values must be positive integers"
done

BACKUP_ROOT="$(backup_require_env "$BACKUP_ENV" BACKUP_ROOT 'backup config')"
CONFIG_DIR="$BACKUP_ROOT/pgbackrest"
SPOOL_DIR="$BACKUP_ROOT/pgbackrest-spool"
mkdir -p "$CONFIG_DIR" "$SPOOL_DIR" || backup_die "cannot create pgBackRest directories"
chmod 0750 "$CONFIG_DIR" || backup_die "cannot chmod pgBackRest config directory"
chown root:empuci "$CONFIG_DIR" || backup_die "cannot chown pgBackRest config directory"
chmod 0700 "$SPOOL_DIR" || backup_die "cannot chmod pgBackRest spool directory"
chown root:empuci "$SPOOL_DIR" || backup_die "cannot chown pgBackRest spool directory"

config_tmp="$(mktemp "$CONFIG_DIR/.pgbackrest.conf.tmp.XXXXXX")" || backup_die "cannot create config temp file"
if ! {
  printf '[global]\n'
  printf 'repo1-type=azure\n'
  printf 'repo1-azure-account=%s\n' "$ACCOUNT"
  printf 'repo1-azure-container=%s\n' "$CONTAINER"
  printf 'repo1-azure-key-type=auto\n'
  printf 'repo1-path=/%s\n' "${PREFIX#/}"
  printf 'repo1-bundle=y\n'
  printf 'repo1-cipher-type=aes-256-cbc\n'
  printf 'repo1-retention-full-type=time\n'
  printf 'repo1-retention-full=%s\n' "$FULL_DAYS"
  printf 'repo1-retention-diff=%s\n' "$DIFF_COUNT"
  printf 'archive-mode-check=y\n'
  printf 'spool-path=/var/lib/postgresql/pgbackrest-spool\n'
  printf '\n[%s]\n' "$STANZA"
  # PostgreSQL 18 official image sets PGDATA=/var/lib/postgresql/18/docker.
  printf 'pg1-path=/var/lib/postgresql/18/docker\n'
  printf 'pg1-user=postgres\n'
} > "$config_tmp"; then
  rm -f "$config_tmp"; backup_die "cannot write pgBackRest configuration"
fi
chmod 0640 "$config_tmp" || { rm -f "$config_tmp"; backup_die "cannot chmod pgBackRest configuration"; }
chown root:empuci "$config_tmp" || { rm -f "$config_tmp"; backup_die "cannot chown pgBackRest configuration"; }
mv -f "$config_tmp" "$CONFIG_DIR/pgbackrest.conf" || backup_die "cannot publish pgBackRest configuration"

backup_log "pgBackRest configuration generated for stanza $STANZA"
echo "$CONFIG_DIR/pgbackrest.conf"
