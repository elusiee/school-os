#!/usr/bin/env bash
# Azure staging rollback of the application image only.
#
# IMPORTANT: this does NOT reverse Flyway migrations or schema changes.
# Migrations are forward-only; restoring the previous container image is safe
# only when the previous image is compatible with the current database schema.
# Platform administrators must approve and, where necessary, restore a database
# backup separately before invoking this script.
set -Eeuo pipefail
umask 027

die() {
  echo "rollback.sh: $*" >&2
  exit 2
}

[[ "$(id -u)" -eq 0 ]] || die "rollback.sh must run as root"

IMAGE_REF_RE='^ghcr\.io/elusiee/school-os@sha256:[0-9a-f]{64}$'

# Read a single KEY=VALUE from a host-owned env file without sourcing it.
env_file_value() {
  local file="$1" key="$2" line value
  [[ -f "$file" ]] || return 0
  line="$(grep -E "^[[:space:]]*(export[[:space:]]+)?${key}[[:space:]]*=" "$file" | tail -n 1 || true)"
  [[ -n "$line" ]] || return 0
  value="${line#*=}"
  value="${value#"${value%%[![:space:]]*}"}"
  value="${value%"${value##*[![:space:]]}"}"
  if [[ "${#value}" -ge 2 ]] && { [[ "$value" == \"*\" ]] || [[ "$value" == \'*\' ]]; }; then
    value="${value:1:${#value}-2}"
  fi
  printf '%s' "$value"
}

valid_image_ref() {
  [[ "$1" =~ $IMAGE_REF_RE ]]
}

require_file() {
  [[ -f "$1" && ! -L "$1" ]] || die "Missing or non-regular required file: $1"
}

# State and configuration must be root-controlled and unreachable by deploy.
assert_root_controlled() {
  local file="$1" uid gid mode
  require_file "$file"
  uid="$(stat -c '%u' "$file")" || die "cannot stat $file"
  gid="$(stat -c '%g' "$file")" || die "cannot stat $file"
  mode="$(stat -c '%a' "$file")" || die "cannot stat $file"
  [[ "$uid" == "0" ]] || die "not root-owned: $file"
  (( (8#$mode & 002) == 0 )) || die "world-writable configuration: $file ($mode)"
  if (( (8#$mode & 020) != 0 )) \
     && id -G deploy 2>/dev/null | tr ' ' '\n' | grep -qx "$gid"; then
    die "configuration group is writable by deploy: $file"
  fi
}

APP_DIR="${APP_DIR:-/opt/school-os}"
ADMIN_GROUP="${ADMIN_GROUP:-empuci}"
COMPOSE_FILE="$APP_DIR/docker-compose.yml"
DEPLOY_ENV="$APP_DIR/.env.deploy"
STATE_FILE="$APP_DIR/previous-image"
SUCCESS_FILE="$APP_DIR/current-image"
ATTEMPT_FILE="$APP_DIR/rollback-attempt"
# Same root-controlled lock as deploy.sh. Taking it here serialises manual
# rollback against deployments, including direct root execution of either script.
LOCK_FILE="${LOCK_FILE:-/run/school-os-deploy.lock}"
HEALTH_POLLS="${HEALTH_POLLS:-60}"

exec 9>>"$LOCK_FILE"
flock -n 9 || die "another deployment or rollback is already running"

secure_env_file() {
  local target="$1"
  chown root:"$ADMIN_GROUP" "$target" || die "cannot set ownership of $target"
  chmod 0660 "$target" || die "cannot set mode of $target"
}

# Prepare every replacement in a temp file before touching real state. If any
# step fails, all temps are removed and the original files remain unchanged.
commit_success_state() {
  local target="$1" original="$2"
  local -a files=("$SUCCESS_FILE" "$STATE_FILE" "$DEPLOY_ENV" "$APP_DIR/.env")
  local -a temps=() backups=()
  local i tmp backup

  for i in 0 1 2 3; do
    tmp="$(mktemp "${files[$i]}.tmp.XXXXXX")" || die "cannot create temp file for ${files[$i]}"
    temps+=("$tmp")
    backup="$(mktemp "${files[$i]}.bak.XXXXXX")" || { rm -f "$tmp"; die "cannot create backup for ${files[$i]}"; }
    backups+=("$backup")
    if [[ -e "${files[$i]}" ]]; then
      cp -p "${files[$i]}" "$backup" || { rm -f "$tmp" "$backup"; die "cannot back up ${files[$i]}"; }
    fi
    if (( i >= 2 )); then
      grep -v '^IMAGE_REF=' "${files[$i]}" > "$tmp" || true
      printf 'IMAGE_REF=%s\n' "$target" >> "$tmp"
    else
      if (( i == 0 )); then printf '%s\n' "$target" > "$tmp"; else printf '%s\n' "$original" > "$tmp"; fi
    fi
    if ! { chmod 0660 "$tmp" && chown root:"$ADMIN_GROUP" "$tmp"; }; then
      rm -f "$tmp" "$backup"; die "state update failed: cannot secure replacement for ${files[$i]}"
    fi
  done

  for i in 0 1 2 3; do
    if ! mv -f "${temps[$i]}" "${files[$i]}"; then
      for (( j = i - 1; j >= 0; j-- )); do
        if [[ -s "${backups[$j]}" ]]; then
          mv -f "${backups[$j]}" "${files[$j]}" || true
        fi
      done
      rm -f "${temps[@]}" "${backups[@]}"
      die "state update failed at ${files[$i]}; earlier changes were restored where possible"
    fi
  done
  rm -f "${backups[@]}"
}

record_attempt() {
  local outcome="$1" original="$2" target="$3" detail="${4:-}" tmp
  tmp="$(mktemp "$ATTEMPT_FILE.tmp.XXXXXX")" || die "cannot create rollback attempt file"
  if ! {
    printf 'timestamp=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
    printf 'outcome=%s\n' "$outcome"
    printf 'original_image=%s\n' "$original"
    printf 'requested_rollback_image=%s\n' "$target"
    [[ -z "$detail" ]] || printf 'detail=%s\n' "$detail"
    chmod 0640 "$tmp"
    chown root:"$ADMIN_GROUP" "$tmp"
    mv -f "$tmp" "$ATTEMPT_FILE"
  } > "$tmp"; then
    rm -f "$tmp"
    echo "rollback.sh: could not record rollback attempt outcome '$outcome'" >&2
  fi
}

apply_image() {
  IMAGE_REF="$1" docker compose \
    --env-file "$DEPLOY_ENV" \
    --env-file "$APP_DIR/.env.database" \
    --env-file "$APP_DIR/.env.runtime" \
    --env-file "$APP_DIR/.env.monitoring" \
    -f "$COMPOSE_FILE" \
    up -d --no-deps backend
}

# Both health and image identity must pass before any state is claimed.
backend_ready() {
  local expected="$1" attempt running
  for attempt in $(seq 1 "$HEALTH_POLLS"); do
    if curl --fail --silent --show-error --max-time 5 "$HEALTH_URL" >/dev/null 2>&1; then
      running="$(docker inspect --format '{{.Config.Image}}' school-mgt-backend 2>/dev/null || true)"
      [[ "$running" == "$expected" ]] && return 0
    fi
    sleep 2
  done
  return 1
}

# ---------------------------------------------------------------------------
# Preflight validation BEFORE changing any container.
# ---------------------------------------------------------------------------
[[ "$HEALTH_POLLS" =~ ^[0-9]+$ ]] || die "HEALTH_POLLS must be a positive integer"
(( HEALTH_POLLS >= 1 && HEALTH_POLLS <= 600 )) \
  || die "HEALTH_POLLS must be between 1 and 600"

for file in "$COMPOSE_FILE" "$DEPLOY_ENV" "$APP_DIR/.env.database" \
            "$APP_DIR/.env.runtime" "$APP_DIR/.env.monitoring" "$STATE_FILE"; do
  assert_root_controlled "$file"
done
[[ -s "$STATE_FILE" ]] || die "No previous image recorded at $STATE_FILE"

# Resolve the management port from .env.deploy as data (never source env files).
management_host_port="$(env_file_value "$DEPLOY_ENV" MANAGEMENT_HOST_PORT)"
[[ -n "$management_host_port" ]] || management_host_port=9090
[[ "$management_host_port" =~ ^[0-9]+$ ]] || die "MANAGEMENT_HOST_PORT in $DEPLOY_ENV must be numeric"
management_bind_address="$(env_file_value "$DEPLOY_ENV" MANAGEMENT_BIND_ADDRESS)"
[[ -n "$management_bind_address" ]] || management_bind_address=127.0.0.1
case "$management_bind_address" in
  0.0.0.0|'::'|'*') management_bind_address=127.0.0.1 ;;
esac
HEALTH_URL="http://${management_bind_address}:${management_host_port}/actuator/health"

# Capture and validate what is actually running BEFORE changing anything.
original_image="$(docker inspect --format '{{.Config.Image}}' school-mgt-backend 2>/dev/null || true)"
valid_image_ref "$original_image" \
  || die "currently running image '$original_image' is not a pinned ghcr.io/elusiee/school-os digest; refusing to change it"
target_image="$(cat "$STATE_FILE")"
valid_image_ref "$target_image" \
  || die "previous-image is not a pinned ghcr.io/elusiee/school-os digest"

if [[ "$original_image" == "$target_image" ]]; then
  echo "Already running the requested rollback image: $target_image" >&2
  exit 0
fi

echo "Rolling backend back from $original_image to $target_image (database migrations are NOT reversed)." >&2

rollback_ok=0
if apply_image "$target_image"; then
  if backend_ready "$target_image"; then
    rollback_ok=1
  fi
fi

if [[ "$rollback_ok" -eq 1 ]]; then
  # Only now may success be recorded: current was target, previous becomes the
  # image we rolled back from.
  commit_success_state "$target_image" "$original_image"
  record_attempt "rollback-success" "$original_image" "$target_image"
  echo "Rollback is healthy: $target_image"
  exit 0
fi

# The requested rollback image failed. Restore the image that was running when
# we started and require both health and identity verification again.
echo "Rollback target $target_image did not become healthy; restoring $original_image" >&2
restore_ok=0
if apply_image "$original_image"; then
  if backend_ready "$original_image"; then
    restore_ok=1
  fi
fi

if [[ "$restore_ok" -eq 1 ]]; then
  record_attempt "rollback-failed-original-restored" "$original_image" "$target_image" \
    "rollback target failed verification; original image restored and verified"
  echo "Rollback failed; original image $original_image was restored and verified." >&2
  echo "No state files were changed. See $ATTEMPT_FILE for details." >&2
  exit 1
fi

record_attempt "rollback-failed-restoration-failed" "$original_image" "$target_image" \
  "rollback target failed verification AND restoration of original failed"
echo "CRITICAL: rollback to $target_image failed and restoration of $original_image also failed." >&2
echo "Administrator investigation required; see $ATTEMPT_FILE. No state files were changed." >&2
exit 1
