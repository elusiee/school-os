#!/usr/bin/env bash
# Regression tests for the consolidated backup/DR corrections. Azure, Docker
# and devices are mocked or avoided; static assertions check file content.
set -Eeuo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"; export TMP
BIN="$TMP/bin"; mkdir -p "$BIN"
fails=0
ok(){ echo "PASS  $*"; }
bad(){ echo "FAIL  $*"; fails=$((fails+1)); }
check(){
  local label="$1" expect="$2"; shift 2
  set +e
  ( "$@" ) > "$TMP/out" 2>&1
  local rc=$?
  set -e
  if { [[ "$expect" == pass && $rc -eq 0 ]] || [[ "$expect" == fail && $rc -ne 0 ]]; }; then
    ok "$label"
  else
    bad "$label rc=$rc: $(head -c 300 "$TMP/out")"
  fi
}
has(){ grep -q -- "$2" "$1"; }
hasnt(){ ! grep -q -- "$2" "$1"; }

# --- Finding 1: two distinct application runtime roles + shared migration role
has "$HERE/.env.database.example" '^DB_USERNAME=REPLACE_WITH_VALUE$' \
  && ok "env example defines school_db runtime role" || bad "missing DB_USERNAME"
has "$HERE/.env.database.example" '^DB_PASSWORD=REPLACE_WITH_SECRET$' \
  && ok "env example defines school_db runtime password" || bad "missing DB_PASSWORD"
has "$HERE/.env.runtime.example" '^ADMIN_DB_USERNAME=REPLACE_WITH_VALUE$' \
  && ok "ADMIN_DB_USERNAME owned by .env.runtime" || bad "runtime admin role missing"
has "$HERE/.env.runtime.example" '^ADMIN_DB_PASSWORD=REPLACE_WITH_SECRET$' \
  && ok "ADMIN_DB_PASSWORD owned by .env.runtime" || bad "runtime admin password missing"
has "$HERE/.env.database.example" '^INIT_ADMIN_DB_USERNAME=REPLACE_WITH_VALUE$' \
  && ok "init-only admin role mirror is distinct from runtime" || bad "init mirror missing"
has "$HERE/.env.database.example" '^INIT_ADMIN_DB_PASSWORD=REPLACE_WITH_SECRET$' \
  && ok "init-only admin password mirror present" || bad "init password mirror missing"
hasnt "$HERE/.env.database.example" '^ADMIN_DB_USERNAME=' \
  && ok "ADMIN_DB_USERNAME not duplicated in .env.database" || bad "admin role duplicated"
has "$HERE/postgres-init/10-provision-roles.sh" 'provision school_admin_db "$INIT_ADMIN_DB_USERNAME" "$INIT_ADMIN_DB_PASSWORD"' \
  && ok "init provisions school_admin_db from INIT_ADMIN_DB_*" || bad "school_admin_db role wiring"
has "$HERE/backup-postgres.sh" 'backup_admin_db_runtime_user "$APP_DIR"' \
  && ok "backup reads admin runtime role from .env.runtime" || bad "backup role source"

# --- Regression: lock path assigned and validated before backup_lock is called
postgres_lines="$(grep -n 'LOCK_FILE=' "$HERE/backup-postgres.sh" || true)"
assign_line="$(printf '%s\n' "$postgres_lines" | grep 'backup_setting' | head -n 1 | cut -d: -f1)"
lock_line="$(grep -n 'backup_lock "\$LOCK_FILE"' "$HERE/backup-postgres.sh" | head -n 1 | cut -d: -f1)"
[[ -n "$assign_line" && -n "$lock_line" && "$assign_line" -lt "$lock_line" ]] \
  && ok "backup-postgres.sh assigns LOCK_FILE before acquiring it" \
  || bad "LOCK_FILE used before assignment (lines $assign_line/$lock_line)"
has "$HERE/backup-postgres.sh" 'BACKUP_LOCK must be an absolute path' \
  && ok "backup-postgres.sh validates lock path" || bad "lock path not validated"

# --- Regression: PITR standalone container uses and verifies the sidecar identity
has "$HERE/backup-pitr.sh" '--env BACKREST_UID="$PG_RUNTIME_UID"' \
  && ok "PITR passes BACKREST_UID" || bad "PITR missing BACKREST_UID"
has "$HERE/backup-pitr.sh" '--env BACKREST_GID="$PG_RUNTIME_GID"' \
  && ok "PITR passes BACKREST_GID" || bad "PITR missing BACKREST_GID"
has "$HERE/backup-pitr.sh" "sh -c 'id -u; id -g'" \
  && ok "PITR verifies effective container identity" || bad "PITR identity not verified"

# --- Finding 2: one shared Compose interpolation helper, four env files
cat > "$BIN/docker" <<'STUB'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "${CAPTURE:-/dev/null}"
exit 0
STUB
cat > "$BIN/chown" <<'STUB'
#!/usr/bin/env bash
exit 0
STUB
chmod +x "$BIN"/*
export PATH="$BIN:$PATH"
# shellcheck source=backup-lib.sh
source "$HERE/backup-lib.sh"
export CAPTURE="$TMP/compose-args"
backup_compose "$TMP/app" 1 config >/dev/null
for f in "${BACKUP_ENV_FILES[@]}"; do
  has "$CAPTURE" --env-file\ "$TMP/app/$f" \
    && ok "compose uses $f" || bad "compose omits $f"
done
has "$CAPTURE" '-f '"$TMP/app/docker-compose.backup.yml" \
  && ok "compose applies backup overlay" || bad "compose omits overlay"
unset CAPTURE

# --- Finding 4: host setup no longer installs the lone backup script
hasnt "$HERE/azure-host-setup.sh" 'backup-postgres.sh' \
  && ok "host setup does not install partial backup layer" || bad "lone backup script still installed"
has "$HERE/README.md" 'does \*\*not\*\* install the backup layer' \
  && ok "README agrees with host setup" || bad "README install claim"

# --- B: published directories are traversable by the uploader group
for script in backup-postgres.sh backup-files.sh; do
  has "$HERE/$script" 'chown root:empuci "$final_dir"' \
    && ok "$script sets final directory group to empuci" || bad "$script final dir group"
  has "$HERE/$script" 'chmod 0750 "$final_dir"' \
    && ok "$script keeps final directory at 0750" || bad "$script final dir mode"
done

# --- E: backup env files are root-only in scripts, templates and docs
has "$HERE/backup-configure.sh" 'backup_require_root_only_file "$BACKUP_ENV"' \
  && ok "backup-configure.sh enforces root-only .env.backup" || bad "backup env check"
has "$HERE/backup-configure.sh" 'backup_require_root_only_file "$SECRETS_ENV"' \
  && ok "backup-configure.sh enforces root-only secrets env" || bad "secrets env check"
has "$HERE/backup.env.example" 'root:root 0600' \
  && ok "backup.env.example documents root:root 0600" || bad "backup env doc"
has "$HERE/.env.backup-secrets.example" 'Permissions: 0600' \
  && ok "secrets example documents 0600" || bad "secrets doc"
has "$HERE/BACKUP_AND_DR.md" 'root:root 0600' \
  && ok "runbook documents root:root 0600" || bad "runbook env doc"

# --- Finding 7: settings are data, never sourced; unsafe values fail
printf 'BACKUP_UPLOAD_RETRIES=$(touch /tmp/pwned)\n' > "$TMP/unsafe.env"
check "unsafe setting rejected" fail bash -c "source '$HERE/backup-lib.sh'; backup_setting '$TMP/unsafe.env' BACKUP_UPLOAD_RETRIES 3"
[[ ! -e /tmp/pwned ]] && ok "env file was never executed" || bad "env file executed"
hasnt "$HERE/backup-upload.sh" 'source .*\.env' \
  && ok "upload script does not source env files" || bad "env file sourced"

# --- Finding 8: Azure identity is explicitly established and verified
cat > "$BIN/az" <<'STUB'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "${AZ_LOG:-/dev/null}"
args="$*"
case "$args" in
  "account clear"*) exit 0 ;;
  "login --identity"*) exit 0 ;;
  "account show --query user.name"*) printf '%s\n' "${AZ_IDENTITY:-}" ;;
  "account show --query id"*) printf '%s\n' "${AZ_SUBSCRIPTION:-}" ;;
esac
exit 0
STUB
chmod +x "$BIN/az"
printf 'BACKUP_AZURE_MANAGED_IDENTITY_CLIENT_ID=expected-id\nBACKUP_AZURE_SUBSCRIPTION=sub-123\n' > "$TMP/azure.env"
export AZ_LOG="$TMP/az.log"
AZ_IDENTITY=wrong-id check "wrong managed identity rejected" fail bash -c \
  "source '$HERE/backup-lib.sh'; backup_azure_login '$TMP/azure.env'"
AZ_IDENTITY=expected-id AZ_SUBSCRIPTION=sub-123 check "verified managed identity accepted" pass bash -c \
  "source '$HERE/backup-lib.sh'; backup_azure_login '$TMP/azure.env'"
has "$AZ_LOG" 'account clear' && ok "CLI context cleared before login" || bad "CLI context not cleared"

# --- Finding 10: no hardcoded postgres administrator in backup scripts
for f in backup-wal-status.sh configure-wal-archive.sh backup-restore.sh; do
  hasnt "$HERE/$f" '\-U postgres' && ok "$f has no hardcoded -U postgres" || bad "$f hardcodes postgres"
done

# --- Finding 11: PITR timestamp validation rejects incomplete/trailing values
printf 'BACKUP_ROOT=%s\nPGBACKREST_STANZA=school\n' "$TMP" > "$TMP/.env.backup"
printf 'x' > "$TMP/.env.backup-secrets"; chmod 0600 "$TMP/.env.backup-secrets"
for badtime in '2026-11-24 03:00:00' '2026-11-24T03:00:00' '2026-11-24T03:00:00Z extra'; do
  check "PITR rejects '$badtime'" fail bash "$HERE/backup-pitr.sh" \
    --target-volume so-recovery-x --target-time "$badtime" --env-file "$TMP/.env.backup"
done

# --- Finding 12/13: passphrase placeholders and root-only env files
printf 'BACKUP_ROOT=%s\nPGBACKREST_STANZA=school\nBACKUP_RETAIN_FULL_DAYS=84\nBACKUP_RETAIN_DIFF=14\nBACKUP_AZURE_PREFIX=school-os\nPGBACKREST_REPO_AZURE_ACCOUNT=acc\nPGBACKREST_REPO_AZURE_CONTAINER=cont\n' "$TMP" > "$TMP/backup.env"
printf 'PGBACKREST_REPO1_CIPHER_PASS=REPLACE_WITH_LONG_RANDOM_PASSPHRASE_XXXXXXXXXXXXXXXX\n' > "$TMP/secrets.env"
printf 'DB_ADMIN_USERNAME=postgres\n' > "$TMP/.env.database"
printf 'x\n' > "$TMP/.env.deploy"; printf 'x\n' > "$TMP/.env.runtime"; printf 'x\n' > "$TMP/.env.monitoring"
chmod 0600 "$TMP/backup.env" "$TMP/secrets.env"
check "placeholder cipher pass rejected" fail env APP_DIR="$TMP" bash "$HERE/backup-configure.sh"
printf 'PGBACKREST_REPO1_CIPHER_PASS=short\n' > "$TMP/secrets.env"; chmod 0600 "$TMP/secrets.env"
check "short cipher pass rejected" fail env APP_DIR="$TMP" bash "$HERE/backup-configure.sh"
printf 'PGBACKREST_REPO1_CIPHER_PASS=abcdefghijklmnopqrstuvwxyz0123456789\n' > "$TMP/secrets.env"
chmod 0660 "$TMP/secrets.env"
check "group-readable secrets rejected" fail bash -c \
  "source '$HERE/backup-lib.sh'; backup_require_root_only_file '$TMP/secrets.env'"
chmod 0600 "$TMP/secrets.env"
# Simulate root ownership with a stat shim (locally we are not root).
mkdir -p "$TMP/bin2"
cat > "$TMP/bin2/stat" <<'STUB'
#!/usr/bin/env bash
if [[ "$2" == "%a" ]]; then printf '600\n'; else printf '0:0\n'; fi
STUB
chmod +x "$TMP/bin2/stat"
PATH="$TMP/bin2:$PATH" check "root-only secrets accepted" pass bash -c \
  "source '$HERE/backup-lib.sh'; backup_require_root_only_file '$TMP/secrets.env'"

# --- Finding 6/5: status categories and real WAL timestamp
printf 'BACKUP_ROOT=%s\n' "$TMP" > "$TMP/.env.backup"
now="$(date -u +%s)"
BACKUP_ROOT="$TMP" BACKUP_ENV="$TMP/.env.backup" "$HERE/backup-status.sh" update logical L1 "$TMP" "$now"
BACKUP_ROOT="$TMP" BACKUP_ENV="$TMP/.env.backup" "$HERE/backup-status.sh" update files F1 "$TMP" "$now"
BACKUP_ROOT="$TMP" BACKUP_ENV="$TMP/.env.backup" "$HERE/backup-status.sh" update upload-logical UL1 "$TMP" "$now"
BACKUP_ROOT="$TMP" BACKUP_ENV="$TMP/.env.backup" "$HERE/backup-status.sh" update upload-files UF1 "$TMP" "$now"
has "$TMP/backup-status.txt" '^last_logical_utc=' && ok "logical status recorded separately" || bad "logical status"
has "$TMP/backup-status.txt" '^last_files_utc=' && ok "files status recorded separately" || bad "files status"
has "$TMP/backup-status.txt" '^last_upload-logical_utc=' && ok "logical upload recorded separately" || bad "logical upload"
has "$TMP/backup-status.txt" '^last_upload-files_utc=' && ok "files upload recorded separately" || bad "files upload"
check "WAL update without real epoch rejected" fail env BACKUP_ROOT="$TMP" BACKUP_ENV="$TMP/.env.backup" \
  "$HERE/backup-status.sh" update wal W1 "$TMP"

echo
if [[ $fails -eq 0 ]]; then echo "ALL BACKUP CORRECTION TESTS PASSED"; else echo "FAILURES: $fails"; fi
exit "$fails"
