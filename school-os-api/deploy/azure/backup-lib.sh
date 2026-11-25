#!/usr/bin/env bash
# Shared primitives for School OS backup and recovery scripts.
# This file is sourced, never executed directly. All environment-file reads
# treat file contents strictly as data: nothing is ever sourced as shell code.
set -Eeuo pipefail

BACKUP_LIB_VERSION=2

# Deployment uses exactly these four env files. Backup scripts MUST use the
# same set so Compose interpolation cannot silently differ between deployment
# and backup operations.
BACKUP_ENV_FILES=(.env.deploy .env.database .env.runtime .env.monitoring)

# Recovery targets must be explicitly created and positively labelled.
BACKUP_RECOVERY_PREFIX='so-recovery-'
BACKUP_RECOVERY_LABEL='com.empuci.school-os.recovery'
BACKUP_RECOVERY_ROLE_LABEL='com.empuci.school-os.recovery.role'
BACKUP_RECOVERY_CREATED_LABEL='com.empuci.school-os.recovery.created-by'
# Old Prometheus/Grafana volumes are retained for rollback only; Beszel Hub
# data is now the live monitoring state and is included in backups.
BACKUP_LIVE_VOLUMES=(
  school-mgt-database-data school-mgt-backend-data school-mgt-redis-data
  school-mgt-clamav-data school-mgt-prometheus-data school-mgt-grafana-data
  school-mgt-beszel-data school-mgt-beszel-agent-data
)
BACKUP_PINNED_ALPINE='alpine@sha256:f59abe656b692d901e184be3445e084786602108599d2a51d229c0f5a48c71bf'

backup_die() {
  echo "backup: $*" >&2
  exit 2
}

backup_log() {
  printf '%s %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*" >&2
}

backup_require_root() {
  [[ "$(id -u)" -eq 0 ]] || backup_die "this operation must run as root"
}

backup_require_commands() {
  local cmd
  for cmd in "$@"; do
    command -v "$cmd" >/dev/null 2>&1 || backup_die "required command is missing: $cmd"
  done
}

# Return codes: 0 value printed, 2 file problem, 3 duplicate, 4 missing,
# 5 malformed/unsafe value.
backup_env_value() {
  local file="$1" key="$2" count line value
  [[ -f "$file" && ! -L "$file" ]] || return 2
  count="$(grep -Ec "^[[:space:]]*(export[[:space:]]+)?${key}[[:space:]]*=" "$file" || true)"
  [[ "$count" =~ ^[0-9]+$ ]] || return 5
  (( count <= 1 )) || return 3
  (( count == 1 )) || return 4
  line="$(grep -E "^[[:space:]]*(export[[:space:]]+)?${key}[[:space:]]*=" "$file" | head -n 1 || true)"
  [[ -n "$line" ]] || return 4
  value="${line#*=}"
  value="${value#"${value%%[![:space:]]*}"}"
  value="${value%"${value##*[![:space:]]}"}"
  if [[ "${#value}" -ge 2 ]] && { [[ "$value" == \"*\" ]] || [[ "$value" == \'*\' ]]; }; then
    value="${value:1:${#value}-2}"
  fi
  # Reject executable/malformed content. Values must be plain data.
  if [[ "$value" == *'$('* || "$value" == *'`'* \
        || "$value" == *';'* || "$value" == *'|'* || "$value" == *'&&'* \
        || "$value" == *$'\n'* || "$value" == *$'\r'* ]]; then
    return 5
  fi
  printf '%s' "$value"
}

backup_require_env() {
  local file="$1" key="$2" label="$3" value rc
  set +e
  value="$(backup_env_value "$file" "$key")"
  rc=$?
  set -e
  case "$rc" in
    0) [[ -n "$value" ]] || backup_die "$label: $key is empty in $file"; printf '%s' "$value" ;;
    2) backup_die "$label: environment file is missing or not a regular file: $file" ;;
    3) backup_die "$label: duplicate $key in $file" ;;
    4) backup_die "$label: missing $key in $file" ;;
    5) backup_die "$label: malformed or unsafe $key in $file" ;;
    *) backup_die "$label: cannot read $key from $file (rc=$rc)" ;;
  esac
}

backup_optional_env() {
  local file="$1" key="$2" label="$3" value rc
  set +e
  value="$(backup_env_value "$file" "$key")"
  rc=$?
  set -e
  case "$rc" in
    0|4) printf '%s' "$value" ;;
    2) backup_die "$label: environment file is missing or not a regular file: $file" ;;
    3) backup_die "$label: duplicate $key in $file" ;;
    5) backup_die "$label: malformed or unsafe $key in $file" ;;
    *) backup_die "$label: cannot read $key from $file (rc=$rc)" ;;
  esac
}

backup_recovery_name_ok() {
  [[ "$1" == "$BACKUP_RECOVERY_PREFIX"* && "$1" =~ ^[a-z0-9][a-z0-9-]*$ ]]
}

backup_refuse_live_volume() {
  local candidate="$1" live
  for live in "${BACKUP_LIVE_VOLUMES[@]}"; do
    [[ "$candidate" != "$live" ]] \
      || backup_die "refusing live application volume as a recovery target: $candidate"
  done
}

backup_validate_recovery_volume() {
  local volume="$1" role="$2" flag role_value created_by
  backup_require_commands docker
  backup_recovery_name_ok "$volume" \
    || backup_die "recovery volume must match ${BACKUP_RECOVERY_PREFIX}<name>: $volume"
  backup_refuse_live_volume "$volume"
  docker volume inspect "$volume" >/dev/null 2>&1 \
    || backup_die "recovery volume does not exist; create it explicitly with recovery labels: $volume"
  flag="$(docker volume inspect --format '{{index .Labels "com.empuci.school-os.recovery"}}' "$volume" 2>/dev/null || true)"
  role_value="$(docker volume inspect --format '{{index .Labels "com.empuci.school-os.recovery.role"}}' "$volume" 2>/dev/null || true)"
  created_by="$(docker volume inspect --format '{{index .Labels "com.empuci.school-os.recovery.created-by"}}' "$volume" 2>/dev/null || true)"
  [[ "$flag" == "true" ]] || backup_die "recovery volume lacks label $BACKUP_RECOVERY_LABEL=true: $volume"
  [[ "$role_value" == "$role" ]] || backup_die "recovery volume role label must be '$role': $volume"
  [[ "$created_by" == "backup-dr" ]] || backup_die "recovery volume lacks $BACKUP_RECOVERY_CREATED_LABEL=backup-dr: $volume"
}

backup_validate_recovery_container() {
  local container="$1" role="$2" flag role_value created_by mounts line type name destination found_pgdata=0
  backup_require_commands docker
  backup_recovery_name_ok "$container" \
    || backup_die "recovery container must match ${BACKUP_RECOVERY_PREFIX}<name>: $container"
  docker container inspect "$container" >/dev/null 2>&1 \
    || backup_die "recovery container does not exist; create it explicitly with recovery labels: $container"
  flag="$(docker inspect --format '{{index .Config.Labels "com.empuci.school-os.recovery"}}' "$container" 2>/dev/null || true)"
  role_value="$(docker inspect --format '{{index .Config.Labels "com.empuci.school-os.recovery.role"}}' "$container" 2>/dev/null || true)"
  created_by="$(docker inspect --format '{{index .Config.Labels "com.empuci.school-os.recovery.created-by"}}' "$container" 2>/dev/null || true)"
  [[ "$flag" == "true" ]] || backup_die "recovery container lacks label $BACKUP_RECOVERY_LABEL=true: $container"
  [[ "$role_value" == "$role" ]] || backup_die "recovery container role label must be '$role': $container"
  [[ "$created_by" == "backup-dr" ]] || backup_die "recovery container lacks $BACKUP_RECOVERY_CREATED_LABEL=backup-dr: $container"
  mounts="$(docker inspect --format '{{range .Mounts}}{{.Type}}:{{.Name}}:{{.Destination}}{{"\n"}}{{end}}' "$container" 2>/dev/null || true)"
  while IFS= read -r line; do
    [[ -n "$line" ]] || continue
    type="${line%%:*}"; rest="${line#*:}"; name="${rest%%:*}"; destination="${rest#*:}"
    [[ "$type" == "volume" ]] \
      || backup_die "recovery container uses a bind mount at $destination: $container"
    [[ -n "$name" ]] \
      || backup_die "recovery container has an unnamed mount at $destination: $container"
    # EVERY mount must be a positively labelled recovery volume. Never let an
    # arbitrarily named volume pass merely because it lacks the prefix.
    backup_validate_recovery_volume "$name" "$role"
    [[ "$destination" != "/var/lib/postgresql/18/docker" ]] || found_pgdata=1
  done <<< "$mounts"
  [[ "$found_pgdata" -eq 1 ]] \
    || backup_die "recovery container does not mount a recovery volume at PostgreSQL 18 PGDATA: $container"
}

backup_verify_recovery_volume_mount() {
  local volume="$1" path="$2"
  docker run --rm -v "$volume:$path" "$BACKUP_PINNED_ALPINE" \
    sh -c "test -d '$path' && printf 'mount-ok\n'" >/dev/null 2>&1 \
    || backup_die "cannot verify recovery volume mount at $path: $volume"
}

backup_lock() {
  local lock_file="$1" label="$2"
  command -v flock >/dev/null 2>&1 || backup_die "flock is required for $label"
  exec 9>>"$lock_file"
  flock -n 9 || backup_die "another $label is already running (lock: $lock_file)"
}

backup_random_id() {
  command -v od >/dev/null 2>&1 || backup_die "od is required for collision-resistant backup ids"
  printf '%s-%s' "$(date -u +%Y%m%dT%H%M%SZ)" \
    "$(head -c 12 /dev/urandom | od -An -tx1 | tr -d ' \n')"
}

backup_sha256() {
  local file="$1"
  command -v sha256sum >/dev/null 2>&1 || backup_die "sha256sum is required"
  sha256sum "$file" | awk '{print $1}'
}

# Write a file atomically in its target directory with fixed root/admin mode.
backup_atomic_publish() {
  local src="$1" dst="$2" group="${3:-empuci}" mode="${4:-0640}" tmp
  mkdir -p "$(dirname "$dst")" || backup_die "cannot create directory for $dst"
  tmp="$(mktemp "$(dirname "$dst")/.$(basename "$dst").tmp.XXXXXX")" \
    || backup_die "cannot create temp file for $dst"
  if ! cp "$src" "$tmp"; then rm -f "$tmp"; backup_die "cannot copy into temp file for $dst"; fi
  if ! chmod "$mode" "$tmp"; then rm -f "$tmp"; backup_die "cannot chmod temp file for $dst"; fi
  if ! chown "root:$group" "$tmp"; then rm -f "$tmp"; backup_die "cannot chown temp file for $dst"; fi
  if ! mv -f "$tmp" "$dst"; then rm -f "$tmp"; backup_die "cannot publish $dst"; fi
}

backup_manifest_add() {
  local manifest="$1" key="$2" value="$3"
  printf '%s=%s\n' "$key" "$value" >> "$manifest" \
    || backup_die "cannot append to manifest $manifest"
}

backup_manifest_add_file() {
  local manifest="$1" name="$2" file="$3"
  backup_manifest_add "$manifest" "FILE_${name}" "$(basename "$file")"
  backup_manifest_add "$manifest" "FILE_${name}_SIZE" "$(wc -c < "$file" | tr -d ' ')"
  backup_manifest_add "$manifest" "FILE_${name}_SHA256" "$(backup_sha256 "$file")"
}

backup_verify_manifest() {
  local manifest="$1" failures=0 name file expected_size expected_hash actual_size actual_hash encrypted_list artifact key hash
  [[ -f "$manifest" && ! -L "$manifest" ]] || backup_die "manifest is missing or not a regular file: $manifest"
  while IFS='=' read -r key value; do
    [[ "$key" == FILE_*_SIZE ]] || continue
    name="${key#FILE_}"
    name="${name%_SIZE}"
    # Published/offline sets contain encrypted artifacts only. Plaintext
    # artifacts were already verified before encryption and publication.
    if [[ "${VERIFY_ENCRYPTED_ONLY:-0}" == "1" && "$name" != enc_* ]]; then
      continue
    fi
    value="$(grep -E "^FILE_${name}=" "$manifest" | head -n 1 | cut -d= -f2-)"
    [[ -n "$value" ]] || { echo "manifest has no filename for $name" >&2; failures=$((failures+1)); continue; }
    file="$(dirname "$manifest")/$value"
    expected_size="$(grep -E "^FILE_${name}_SIZE=" "$manifest" | head -n 1 | cut -d= -f2-)"
    expected_hash="$(grep -E "^FILE_${name}_SHA256=" "$manifest" | head -n 1 | cut -d= -f2-)"
    [[ -f "$file" && ! -L "$file" ]] || { echo "missing file from manifest: $file" >&2; failures=$((failures+1)); continue; }
    actual_size="$(wc -c < "$file" | tr -d ' ')"
    actual_hash="$(backup_sha256 "$file")"
    [[ "$actual_size" == "$expected_size" ]] || { echo "size mismatch: $file" >&2; failures=$((failures+1)); }
    [[ "$actual_hash" == "$expected_hash" ]] || { echo "checksum mismatch: $file" >&2; failures=$((failures+1)); }
  done < "$manifest"

  # A published encrypted-only set must declare every artifact it expects so a
  # missing artifact cannot be hidden by an incomplete manifest.
  if [[ "${VERIFY_ENCRYPTED_ONLY:-0}" == "1" ]]; then
    encrypted_list="$(grep -E '^ENCRYPTED_FILES=' "$manifest" | head -n 1 | cut -d= -f2- || true)"
    [[ -n "$encrypted_list" ]] \
      || { echo "manifest has no ENCRYPTED_FILES list" >&2; failures=$((failures+1)); }
    for artifact in $encrypted_list; do
      case "$artifact" in
        *[!A-Za-z0-9._-]*)
          echo "unsafe ENCRYPTED_FILES entry: $artifact" >&2; failures=$((failures+1)); continue ;;
      esac
      key="$(awk -F= -v n="$artifact" '$1 ~ /^FILE_enc_/ && $2 == n { print $1; exit }' "$manifest")"
      [[ -n "$key" ]] \
        || { echo "no FILE entry for encrypted artifact $artifact" >&2; failures=$((failures+1)); continue; }
      hash="$(grep -E "^${key}_SHA256=" "$manifest" | head -n 1 | cut -d= -f2-)"
      [[ -n "$hash" ]] \
        || { echo "no checksum for encrypted artifact $artifact" >&2; failures=$((failures+1)); }
    done
  fi

  grep -Eq '^BACKUP_STATUS=complete$' "$manifest" || { echo "manifest does not report complete status" >&2; failures=$((failures+1)); }
  (( failures == 0 )) || backup_die "manifest verification failed with $failures problem(s)"
}

# GPG asymmetric encryption. The recipient key is provisioned by an
# administrator and referenced by BACKUP_GPG_RECIPIENT (never a password here).
backup_encrypt() {
  local plaintext="$1" ciphertext="$2" recipient="$3" tmp
  command -v gpg >/dev/null 2>&1 || backup_die "gpg is required to encrypt backup artifacts"
  [[ -n "$recipient" ]] || backup_die "BACKUP_GPG_RECIPIENT is required for encryption"
  tmp="$(mktemp "${ciphertext}.tmp.XXXXXX")" || backup_die "cannot create encryption temp file"
  if ! gpg --batch --yes --trust-model always --encrypt --recipient "$recipient" \
       --output "$tmp" "$plaintext"; then
    rm -f "$tmp"; backup_die "encryption failed for $plaintext"
  fi
  if ! gpg --batch --list-packets "$tmp" >/dev/null 2>&1; then
    rm -f "$tmp"; backup_die "encrypted artifact failed structural verification: $tmp"
  fi
  if ! mv -f "$tmp" "$ciphertext"; then rm -f "$tmp"; backup_die "cannot publish $ciphertext"; fi
  chmod 0640 "$ciphertext" || backup_die "cannot chmod $ciphertext"
}

backup_decrypt_verify() {
  local ciphertext="$1" plaintext="$2" home="$3"
  command -v gpg >/dev/null 2>&1 || backup_die "gpg is required to decrypt backup artifacts"
  GNUPGHOME="$home" gpg --batch --yes --decrypt --output "$plaintext" "$ciphertext" \
    || backup_die "decryption failed (recovery key missing or artifact corrupt)"
}

# ---------------------------------------------------------------------------
# Shared deployment/backup configuration helpers
# ---------------------------------------------------------------------------

# All backup scripts use the SAME four env files as deploy.sh. A different set
# changes Compose interpolation and is a functional blocker.
backup_require_deploy_env_files() {
  local app_dir="$1" f
  for f in "${BACKUP_ENV_FILES[@]}"; do
    [[ -f "$app_dir/$f" && ! -L "$app_dir/$f" ]] \
      || backup_die "required deployment env file missing or a symlink: $app_dir/$f"
  done
}

# backup_compose <app-dir> <0|1-use-backup-overlay> <docker compose args...>
backup_compose() {
  local app_dir="$1" use_overlay="$2"; shift 2
  local -a cmd=(docker compose)
  local f
  for f in "${BACKUP_ENV_FILES[@]}"; do
    cmd+=(--env-file "$app_dir/$f")
  done
  cmd+=(-f "$app_dir/docker-compose.yml")
  [[ "$use_overlay" != "1" ]] || cmd+=(-f "$app_dir/docker-compose.backup.yml")
  backup_require_commands docker
  "${cmd[@]}" "$@"
}

# Read a setting as plain data with a default. Missing => default; malformed,
# unsafe or duplicated => hard failure (never silently ignored).
backup_setting() {
  local file="$1" key="$2" default="${3:-}" value rc
  set +e
  value="$(backup_env_value "$file" "$key")"
  rc=$?
  set -e
  case "$rc" in
    0) printf '%s' "$value" ;;
    4) printf '%s' "$default" ;;
    *) backup_die "invalid setting $key in $file (parser rc=$rc)" ;;
  esac
}

# backup_int_setting <file> <key> <default> <min> <max>
backup_int_setting() {
  local file="$1" key="$2" default="$3" min="$4" max="$5" value
  value="$(backup_setting "$file" "$key" "$default")"
  [[ "$value" =~ ^[0-9]+$ ]] || backup_die "$key must be an integer: '$value'"
  (( value >= min && value <= max )) \
    || backup_die "$key must be between $min and $max: '$value'"
  printf '%s' "$value"
}

backup_bool_setting() {
  local file="$1" key="$2" default="${3:-0}" value
  value="$(backup_setting "$file" "$key" "$default")"
  case "$value" in 0|1) printf '%s' "$value" ;; *) backup_die "$key must be 0 or 1: '$value'" ;; esac
}

# Database administrator identity (never assume the name "postgres").
backup_db_admin_user() { backup_require_env "$1/.env.database" DB_ADMIN_USERNAME 'database config'; }
backup_db_admin_password() { backup_require_env "$1/.env.database" DB_ADMIN_PASSWORD 'database config'; }
backup_db_admin_database() { backup_setting "$1/.env.database" DB_ADMIN_DATABASE postgres; }

# Application runtime roles are owned by .env.runtime. Initialization-only
# mirrors live in .env.database with INIT_ prefixes (see postgres-init).
backup_school_runtime_user() { backup_require_env "$1/.env.runtime" DB_USERNAME 'runtime config'; }
backup_admin_db_runtime_user() { backup_require_env "$1/.env.runtime" ADMIN_DB_USERNAME 'runtime config'; }

# Backup env files are root-owned and root-only (no group/world access).
backup_require_root_only_file() {
  local file="$1" owner mode
  [[ -f "$file" && ! -L "$file" ]] || backup_die "required file missing or a symlink: $file"
  owner="$(stat -c '%u:%g' "$file")"
  mode="$(stat -c '%a' "$file")"
  [[ "$owner" == "0:0" ]] || backup_die "file must be owned by root:root: $file ($owner)"
  [[ "$mode" == "600" ]] || backup_die "file mode must be 0600: $file ($mode)"
}

# Azure CLI: always establish and VERIFY the intended managed identity. A
# pre-existing `az account show` success is not proof of the right identity.
backup_azure_login() {
  local env_file="$1" mi subscription identity sub
  backup_require_commands az
  mi="$(backup_optional_env "$env_file" BACKUP_AZURE_MANAGED_IDENTITY_CLIENT_ID 'backup config')"
  subscription="$(backup_optional_env "$env_file" BACKUP_AZURE_SUBSCRIPTION 'backup config')"

  az account clear >/dev/null 2>&1 || backup_die "cannot clear Azure CLI context"
  if [[ -n "$mi" ]]; then
    az login --identity --client-id "$mi" >/dev/null 2>&1 \
      || backup_die "az login --identity failed for client id $mi"
  else
    az login --identity >/dev/null 2>&1 \
      || backup_die "az login --identity failed for the system-assigned managed identity"
  fi

  identity="$(az account show --query 'user.name' -o tsv 2>/dev/null | tr -d '\r\n')" \
    || backup_die "cannot read active Azure identity"
  [[ -n "$identity" && "$identity" != "None" ]] || backup_die "active Azure identity could not be verified"
  if [[ -n "$mi" ]]; then
    [[ "$identity" == "$mi" ]] \
      || backup_die "active Azure identity '$identity' is not the configured managed identity '$mi'"
  fi
  if [[ -n "$subscription" && "$subscription" != REPLACE_* ]]; then
    sub="$(az account show --query 'id' -o tsv 2>/dev/null | tr -d '\r\n')" || backup_die "cannot read Azure subscription"
    [[ "$sub" == "$subscription" ]] \
      || backup_die "active Azure subscription '$sub' is not the configured subscription '$subscription'"
  fi
  backup_log "verified Azure managed identity for backup operations"
}

# Resolve a mounted block device to its physical disk, supporting LUKS2 /
# VeraCrypt crypt mapper devices. Prints the physical disk device path.
# Device-existence predicate. Kept as a function so tests can exercise the
# real ancestry algorithm with mocked block devices; production behaviour is
# unchanged (a real block-device test).
backup_is_block_device() { local dev="$1"; [[ -b "$dev" ]]; }

backup_physical_disk_of() {
  local dev="$1" type parent i
  for i in $(seq 1 12); do
    backup_is_block_device "$dev" || { printf '%s' "$dev"; return 0; }
    type="$(lsblk -no TYPE "$dev" 2>/dev/null | tr -d '\r\n')"
    [[ "$type" == "disk" ]] && { printf '%s' "$dev"; return 0; }
    parent="$(lsblk -no PKNAME "$dev" 2>/dev/null | tr -d '\r\n')"
    [[ -n "$parent" ]] || break
    dev="/dev/$parent"
  done
  printf '%s' "$dev"
}

backup_root_disk() {
  local root_source root_dev
  root_source="$(findmnt -no SOURCE / 2>/dev/null || true)"
  [[ -n "$root_source" ]] || return 1
  backup_physical_disk_of "$root_source"
}

# Recovery container hardening: require an isolated network, no published
# ports, and named (not bind) mounts at the required paths.
backup_validate_recovery_container_isolation() {
  local container="$1" role="${2:-logical-db}" networks ports mounts line type name destination
  backup_require_commands docker
  networks="$(docker inspect --format '{{range $k, $v := .NetworkSettings.Networks}}{{$k}}{{"\n"}}{{end}}' "$container" 2>/dev/null || true)"
  [[ -n "$networks" ]] || backup_die "recovery container has no network attachment: $container"
  while IFS= read -r network; do
    [[ -n "$network" ]] || continue
    [[ "$network" == so-recovery-* ]] \
      || backup_die "recovery container is attached to non-recovery network '$network': $container"
  done <<< "$networks"
  ports="$(docker inspect --format '{{json .HostConfig.PortBindings}}' "$container" 2>/dev/null || true)"
  if [[ -n "$ports" && "$ports" != "null" && "$ports" != "{}" ]]; then
    case "$ports" in
      *HostIp*|*HostPort*) backup_die "recovery container publishes host ports: $container" ;;
    esac
  fi
  mounts="$(docker inspect --format '{{range .Mounts}}{{.Type}}:{{.Name}}:{{.Destination}}{{"\n"}}{{end}}' "$container" 2>/dev/null || true)"
  while IFS= read -r line; do
    [[ -n "$line" ]] || continue
    type="${line%%:*}"; rest="${line#*:}"; name="${rest%%:*}"; destination="${rest#*:}"
    [[ "$type" == "volume" ]] \
      || backup_die "recovery container uses a bind mount at $destination: $container"
    [[ -n "$name" ]] || backup_die "recovery container has an unnamed mount at $destination: $container"
    # Validate every mount, including volumes whose names do not look like
    # recovery volumes; an unlabelled arbitrary volume must never pass.
    backup_validate_recovery_volume "$name" "$role"
  done <<< "$mounts"
}

# Validate a host config destination before extracting a tar archive into it.
# The path and every existing ancestor must be a real directory, not a symlink.
backup_validate_config_target() {
  local target="$1" ancestor
  [[ "$(basename "$target")" == so-recovery-* ]] \
    || backup_die "config target must be named so-recovery-<name>: $target"
  [[ "$target" != /opt/school-os && "$target" != /opt/school-os/* ]] \
    || backup_die "refusing to restore configuration into /opt/school-os"
  ancestor="$target"
  while [[ "$ancestor" != "/" && -n "$ancestor" ]]; do
    [[ ! -e "$ancestor" || ! -L "$ancestor" ]] \
      || backup_die "config target has a symlink ancestor: $ancestor"
    ancestor="$(dirname "$ancestor")"
  done
}
