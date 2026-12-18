#!/usr/bin/env bash
# Azure staging deployment script.
# Executed as root by the narrowly scoped /usr/local/sbin/school-os-deploy wrapper.
set -Eeuo pipefail

die() {
  echo "deploy.sh: $*" >&2
  exit 2
}

[[ "$(id -u)" -eq 0 ]] || die "deploy.sh must run as root"

umask 027

APP_DIR="${APP_DIR:-/opt/school-os}"
ADMIN_GROUP="${ADMIN_GROUP:-empuci}"
# One root-controlled lock path shared by deploy.sh and rollback.sh. The wrapper
# deliberately does NOT take this lock, so the wrapper -> deploy.sh chain never
# holds it twice, and direct root execution of either script is still covered.
LOCK_FILE="${LOCK_FILE:-/run/school-os-deploy.lock}"
COMPOSE_FILE="$APP_DIR/docker-compose.yml"
# IMAGE_REF is persisted in .env.deploy so any later Compose command that uses
# the standard env-file set can resolve the last successfully deployed image.
DEPLOY_ENV="$APP_DIR/.env.deploy"
STATE_FILE="$APP_DIR/previous-image"
SUCCESS_FILE="$APP_DIR/current-image"
MIGRATION_FILE="$APP_DIR/last-migration"

# Immutable image references only. The primary check and the rollback guard use
# the same pattern so they cannot drift apart.
IMAGE_REF_RE='^ghcr\.io/elusiee/school-os@sha256:[0-9a-f]{64}$'
valid_image_ref() {
  [[ "$1" =~ $IMAGE_REF_RE ]]
}

# Read a single KEY=VALUE from a host-owned env file without sourcing it. Env
# files are data, never shell code; sourcing them would execute their contents
# as root. Only the named key is read and optional surrounding quotes are removed.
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

require_file() {
  [[ -f "$1" && ! -L "$1" ]] || die "Missing or non-regular required file: $1"
}

# Verify root control before using privileged configuration. Group-readable
# files are fine for the empuci administrator, but deploy must not be in that
# group and nobody outside root/admin may have write access.
assert_config_file() {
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

secure_env_file() {
  local target="$1"
  chown root:"$ADMIN_GROUP" "$target" || die "cannot set ownership of $target"
  chmod 0660 "$target" || die "cannot set mode of $target"
}

# Replace a file atomically, preserving every unrelated variable. A failure
# leaves no partial file behind and aborts the deployment.
atomic_write() {
  local target="$1" tmp
  tmp="$(mktemp "${target}.tmp.XXXXXX")" || die "cannot create temp file for $target"
  if ! {
    grep -v '^IMAGE_REF=' "$target" > "$tmp" || [[ ! -s "$target" ]]
    printf 'IMAGE_REF=%s\n' "$2" >> "$tmp"
    chmod 0660 "$tmp"
    chown root:"$ADMIN_GROUP" "$tmp"
    mv -f "$tmp" "$target"
  }; then
    rm -f "$tmp"
    die "cannot update $target atomically"
  fi
}

persist_image_ref() {
  local ref="$1" target
  # .env.deploy is authoritative; .env is kept in sync for Compose defaults.
  for target in "$DEPLOY_ENV" "$APP_DIR/.env"; do
    atomic_write "$target" "$ref"
  done
}

# ---------------------------------------------------------------------------
# Preflight validation BEFORE any Docker resource is created.
# ---------------------------------------------------------------------------
require_file "$COMPOSE_FILE"
require_file "$DEPLOY_ENV"
require_file "$APP_DIR/.env.database"
require_file "$APP_DIR/.env.migration"
require_file "$APP_DIR/.env.runtime"
require_file "$APP_DIR/.env.monitoring"
require_file "$APP_DIR/.env.admin"
assert_config_file "$COMPOSE_FILE"
assert_config_file "$DEPLOY_ENV"
assert_config_file "$APP_DIR/.env.database"
assert_config_file "$APP_DIR/.env.migration"
assert_config_file "$APP_DIR/.env.runtime"
assert_config_file "$APP_DIR/.env.monitoring"
assert_config_file "$APP_DIR/.env.admin"

[[ -n "${IMAGE_REF:-}" ]] || die "IMAGE_REF is required"
valid_image_ref "$IMAGE_REF" \
  || die "IMAGE_REF must be a pinned ghcr.io/elusiee/school-os digest (64 lowercase hex characters)"

docker info >/dev/null 2>&1 || die "Docker daemon is not ready"

# Docker resolves a host-IP port binding when the container starts. If the
# Tailscale address is not assigned yet (for example during reboot before
# tailscaled is up), `docker compose up` fails with "cannot assign requested
# address". Check the interface and address BEFORE creating any Docker resource,
# and fail closed with an actionable message. `restart: unless-stopped` retries
# the Hub after reboot; an administrator must ensure Tailscale starts first.
require_tailscale_binding() {
  local expected='100.113.111.23' escaped link addr flags_file flags
  command -v ip >/dev/null 2>&1 \
    || die "ip (iproute2) is required to verify the Tailscale binding"
  escaped="${expected//./\\.}"
  grep -Eq "\"${escaped}:8090:8090\"" "$COMPOSE_FILE" \
    || die "Beszel Hub is not bound to the approved Tailscale address $expected:8090"
  link="$(ip -o link show dev tailscale0 2>/dev/null || true)"
  [[ -n "$link" ]] || die "Tailscale interface tailscale0 not found; start Tailscale before deployment"
  # The textual "state UP" is not authoritative. Linux exposes the interface
  # flags as a hex bitmask; IFF_UP is bit 0 (0x1). Fail closed if the flag file
  # is missing, malformed or the UP bit is clear.
  flags_file='/sys/class/net/tailscale0/flags'
  [[ -r "$flags_file" ]] || die "cannot read Linux interface flags: $flags_file"
  flags="$(<"$flags_file")"
  [[ "$flags" =~ ^0x[0-9a-fA-F]+$ ]] \
    || die "malformed Linux interface flags for tailscale0: $flags"
  (( (flags & 1) == 1 )) \
    || die "Tailscale interface tailscale0 does not have the Linux IFF_UP flag"
  addr="$(ip -4 -o addr show dev tailscale0 scope global 2>/dev/null || true)"
  grep -Eq "(^|[[:space:]])${escaped}/[0-9]+" <<<"$addr" \
    || die "Tailscale interface tailscale0 does not have $expected"
}
require_tailscale_binding

secure_env_file "$APP_DIR/.env.admin"
grep -Eq '^PLATFORM_ADMIN_EMAIL=.+$' "$APP_DIR/.env.admin" \
  || die "PLATFORM_ADMIN_EMAIL is missing or empty in .env.admin"
grep -Eq '^PLATFORM_ADMIN_PASSWORD=.+$' "$APP_DIR/.env.admin" \
  || die "PLATFORM_ADMIN_PASSWORD is missing or empty in .env.admin"

# MANAGEMENT_HOST_PORT is defined in .env.deploy, which is passed to Compose but
# never sourced into this shell. Read exactly that key as data and validate it.
management_host_port="$(env_file_value "$DEPLOY_ENV" MANAGEMENT_HOST_PORT)"
[[ -n "$management_host_port" ]] || management_host_port=9090
[[ "$management_host_port" =~ ^[0-9]+$ ]] || die "MANAGEMENT_HOST_PORT in $DEPLOY_ENV must be numeric"
management_bind_address="$(env_file_value "$DEPLOY_ENV" MANAGEMENT_BIND_ADDRESS)"
[[ -n "$management_bind_address" ]] || management_bind_address=127.0.0.1
case "$management_bind_address" in
  0.0.0.0|'::'|'*') management_bind_address=127.0.0.1 ;;
esac
HEALTH_URL="http://${management_bind_address}:${management_host_port}/actuator/health"

exec 9>>"$LOCK_FILE"
flock -n 9 || { echo "Another deployment or rollback is already running" >&2; exit 3; }

docker network inspect school-mgt-network >/dev/null 2>&1 \
  || docker network create school-mgt-network || die "cannot create Docker network"

# Retain the old Prometheus/Grafana volumes on existing hosts for rollback.
# Their data is never deleted; the services simply no longer use them.
for v in school-mgt-database-data school-mgt-backend-data school-mgt-redis-data \
         school-mgt-clamav-data school-mgt-prometheus-data school-mgt-grafana-data \
         school-mgt-beszel-data school-mgt-beszel-agent-data; do
  docker volume create "$v" >/dev/null || die "cannot create Docker volume $v"
done

cd "$APP_DIR" || die "cannot enter $APP_DIR"

compose() {
  docker compose \
    --env-file "$DEPLOY_ENV" \
    --env-file "$APP_DIR/.env.database" \
    --env-file "$APP_DIR/.env.runtime" \
    --env-file "$APP_DIR/.env.monitoring" \
    -f "$COMPOSE_FILE" "$@"
}

# Health alone is not enough: the running container must also be the image we
# intended to deploy. Used by the failure handler before any state is written.
backend_ready() {
  local expected="$1" attempts="$2" attempt running
  for attempt in $(seq 1 "$attempts"); do
    if curl --fail --silent --show-error --max-time 5 "$HEALTH_URL" >/dev/null 2>&1; then
      running="$(docker inspect --format '{{.Config.Image}}' school-mgt-backend 2>/dev/null || true)"
      [[ "$running" == "$expected" ]] && return 0
    fi
    sleep 2
  done
  return 1
}

previous_image=""
if docker inspect school-mgt-backend >/dev/null 2>&1; then
  previous_image="$(docker inspect --format '{{.Config.Image}}' school-mgt-backend)"
fi

rollback() {
  # Capture the original failure status first, then disarm the ERR trap and
  # errexit so a failure during recovery cannot re-enter this handler or
  # replace the deployment's exit status. All outcomes below are checked.
  local status=$?
  trap - ERR
  set +e

  if [[ -n "$previous_image" ]]; then
    if ! valid_image_ref "$previous_image"; then
      echo "Deployment failed; refusing rollback: '$previous_image' is not a pinned" >&2
      echo "ghcr.io/elusiee/school-os@sha256:<64 lowercase hex> image. No rollback was attempted." >&2
      echo "The running image was left unchanged; administrator review is required." >&2
      exit "$status"
    fi

    echo "Deployment failed; restoring previous image" >&2
    if IMAGE_REF="$previous_image" compose up -d --no-deps backend; then
      if backend_ready "$previous_image" 60; then
        if persist_image_ref "$previous_image"; then
          if ! { printf '%s\n' "$previous_image" > "$SUCCESS_FILE.tmp" \
                 && mv -f "$SUCCESS_FILE.tmp" "$SUCCESS_FILE"; }; then
            echo "Automatic rollback could not write current-image; state files are inconsistent." >&2
          fi
        else
          echo "Automatic rollback could not persist IMAGE_REF; state files were left unchanged." >&2
        fi
      else
        echo "Automatic rollback to $previous_image did not become healthy." >&2
        echo "State files were left unchanged; administrator review is required." >&2
      fi
    else
      echo "Automatic rollback command failed; state files were left unchanged." >&2
    fi
  fi

  exit "$status"
}

trap rollback ERR

# Per-service health budgets, in 2-second polls.
#
# ClamAV on a fresh volume downloads approximately 250 MB of signature
# databases and test-loads them before clamd starts. This can take 8-12
# minutes on first run. The 900-poll budget allows up to 30 minutes.
declare -A SERVICE_HEALTH_POLLS=(
  [school-mgt-database]=90
  [school-mgt-redis]=90
  [school-mgt-clamav]=900
  [school-mgt-beszel-hub]=90
  [school-mgt-beszel-agent]=90
)

# The socket proxy has no healthcheck; it starts before the agent that uses it.
IMAGE_REF="$IMAGE_REF" compose up -d \
  postgres redis clamav beszel-socket-proxy beszel-hub beszel-agent \
  || die "cannot start infrastructure services"

for service in \
  school-mgt-database \
  school-mgt-redis \
  school-mgt-clamav \
  school-mgt-beszel-hub \
  school-mgt-beszel-agent; do

  max_polls="${SERVICE_HEALTH_POLLS[$service]:-120}"
  health=""

  for attempt in $(seq 1 "$max_polls"); do
    health="$(docker inspect --format '{{.State.Health.Status}}' "$service" 2>/dev/null || true)"

    [[ "$health" == "healthy" ]] && break

    if [[ "$health" == "unhealthy" ]]; then
      echo "$service is unhealthy" >&2
      false
    fi

    sleep 2
  done

  if [[ "$health" != "healthy" ]]; then
    echo "$service did not become healthy after $((max_polls * 2))s" >&2
    docker logs --tail=80 "$service" >&2 || true
    false
  fi
done

# Existing PostgreSQL volumes never re-run docker-entrypoint-initdb.d, so the
# migration and runtime roles can be missing or stale. Reconcile them with the
# SAME SQL templates used by 10-provision-roles.sh before Flyway and the backend
# start. Values are read as data from root-owned env files; nothing is sourced
# or printed. Runtime roles stay least-privileged and never receive migration
# rights, and no image is rebuilt.
reconcile_migration_role() {
  local template="$APP_DIR/postgres-init/migration-role.sql.tmpl"
  local db_template="$APP_DIR/postgres-init/admin-database.sql.tmpl"
  local runtime_template="$APP_DIR/postgres-init/runtime-role.sql.tmpl"
  local admin_user admin_password migration_user migration_password db exists
  local school_runtime_user school_runtime_password admin_runtime_user admin_runtime_password
  local runtime_user runtime_password

  require_file "$template"
  require_file "$db_template"
  require_file "$runtime_template"

  admin_user="$(env_file_value "$APP_DIR/.env.database" POSTGRES_USER)"
  admin_password="$(env_file_value "$APP_DIR/.env.database" POSTGRES_PASSWORD)"
  migration_user="$(env_file_value "$APP_DIR/.env.database" DB_MIGRATION_USERNAME)"
  migration_password="$(env_file_value "$APP_DIR/.env.database" DB_MIGRATION_PASSWORD)"

  # Authoritative runtime credentials live in .env.runtime, not .env.database.
  school_runtime_user="$(env_file_value "$APP_DIR/.env.runtime" DB_USERNAME)"
  school_runtime_password="$(env_file_value "$APP_DIR/.env.runtime" DB_PASSWORD)"
  admin_runtime_user="$(env_file_value "$APP_DIR/.env.runtime" ADMIN_DB_USERNAME)"
  admin_runtime_password="$(env_file_value "$APP_DIR/.env.runtime" ADMIN_DB_PASSWORD)"

  [[ -n "$admin_user" ]] || die "POSTGRES_USER is missing in .env.database"
  [[ -n "$admin_password" ]] || die "POSTGRES_PASSWORD is missing in .env.database"
  [[ -n "$migration_user" ]] || die "DB_MIGRATION_USERNAME is missing in .env.database"
  [[ -n "$migration_password" ]] || die "DB_MIGRATION_PASSWORD is missing in .env.database"
  [[ -n "$school_runtime_user" ]] || die "DB_USERNAME is missing in .env.runtime"
  [[ -n "$school_runtime_password" ]] || die "DB_PASSWORD is missing in .env.runtime"
  [[ -n "$admin_runtime_user" ]] || die "ADMIN_DB_USERNAME is missing in .env.runtime"
  [[ -n "$admin_runtime_password" ]] || die "ADMIN_DB_PASSWORD is missing in .env.runtime"

  for db in school_db school_admin_db; do
    exists="$(docker exec -i -e PGPASSWORD="$admin_password" school-mgt-database \
      psql -U "$admin_user" -d postgres -At <<SQL
SELECT 1 FROM pg_database WHERE datname = '$db';
SQL
)"
    if [[ "$exists" != "1" ]]; then
      # An existing volume may predate school_admin_db. Create only that missing
      # empty database with the same SQL used by 00-create-databases.sh; never
      # touch an existing database or its contents.
      [[ "$db" == "school_admin_db" ]] \
        || die "database $db does not exist; refusing to run migrations with a partial reconciliation"
      docker exec -i -e PGPASSWORD="$admin_password" school-mgt-database \
        psql -U "$admin_user" -d postgres -v ON_ERROR_STOP=1 \
          --set=admin_db="$db" \
          -f - < "$db_template" \
        || die "cannot create missing database $db"
      echo "Created missing database $db" >&2
    fi

    docker exec -i -e PGPASSWORD="$admin_password" school-mgt-database \
      psql -U "$admin_user" -d "$db" -v ON_ERROR_STOP=1 \
        --set=migration_user="$migration_user" \
        --set=migration_password="$migration_password" \
        --set=db="$db" \
        -f - < "$template" \
      || die "migration role reconciliation failed for $db"

    case "$db" in
      school_db)
        runtime_user="$school_runtime_user"
        runtime_password="$school_runtime_password"
        ;;
      school_admin_db)
        runtime_user="$admin_runtime_user"
        runtime_password="$admin_runtime_password"
        ;;
      *)
        die "no runtime role configured for database $db"
        ;;
    esac

    docker exec -i -e PGPASSWORD="$admin_password" school-mgt-database \
      psql -U "$admin_user" -d "$db" -v ON_ERROR_STOP=1 \
        --set=migration_user="$migration_user" \
        --set=runtime_user="$runtime_user" \
        --set=runtime_password="$runtime_password" \
        --set=db="$db" \
        -f - < "$runtime_template" \
      || die "runtime role reconciliation failed for $db"
  done

  echo "Migration and runtime roles reconciled for school_db and school_admin_db" >&2
}
reconcile_migration_role

IMAGE_REF="$IMAGE_REF" compose pull migrate backend || die "cannot pull application images"

# Free the backend's memory before Flyway starts. The configured Compose
# stop_grace_period allows Spring Boot to shut down gracefully.
# If stopping or any subsequent deployment step fails, the ERR handler below
# attempts to restore the previous immutable backend image and verify health.
if docker inspect school-mgt-backend >/dev/null 2>&1; then
  echo "Stopping backend gracefully before database migrations..." >&2
  if ! IMAGE_REF="$IMAGE_REF" compose stop --timeout 40 backend; then
    echo "deploy.sh: cannot stop backend before migration" >&2
    false
  fi
fi

# Run Flyway migrations using the dedicated migration role.
# Both school and admin databases are migrated by the migrate profile.
echo "Running database migrations (profile: migrate)..." >&2

if ! IMAGE_REF="$IMAGE_REF" compose run --rm --no-deps migrate; then
  echo "Migration failed; aborting before backend restart" >&2
  false
fi

printf '%s\n' "$IMAGE_REF" > "$MIGRATION_FILE.tmp"
mv -f "$MIGRATION_FILE.tmp" "$MIGRATION_FILE"

# Verified immutable utility image for the one-shot volume ownership fix.
# Source: Docker Hub v2 API for library:alpine tag "3",
# https://hub.docker.com/v2/repositories/library/alpine/tags/3
# Retrieved 2026-11-24; media type application/vnd.oci.image.index.v1+json,
# tag last pushed 2026-11-08. The index includes linux/arm64 (variant v8,
# image digest sha256:1829893486be257df5049ab3b7fc95afbd0fc09d89803cbc580bda1ba5386b29),
# so this pinned index is ARM64-compatible. Re-verify before changing it.
readonly ALPINE_UTILITY_IMAGE='alpine@sha256:f59abe656b692d901e184be3445e084786602108599d2a51d229c0f5a48c71bf'
echo "Preparing backend storage permissions..." >&2
docker run --rm -v school-mgt-backend-data:/data "$ALPINE_UTILITY_IMAGE" \
  chown -R 65532:65532 /data \
  || { echo "deploy.sh: volume ownership preparation failed for school-mgt-backend-data" >&2; false; }

echo "Starting the new backend..." >&2
IMAGE_REF="$IMAGE_REF" compose up -d --no-deps backend \
  || { echo "deploy.sh: cannot start backend" >&2; false; }

# Wait for the backend to become healthy before bootstrapping the admin.
backend_healthy=false

for attempt in $(seq 1 90); do
  if curl --fail --silent --show-error --max-time 5 "$HEALTH_URL" >/dev/null; then
    running_image="$(docker inspect --format '{{.Config.Image}}' school-mgt-backend)"

    if [[ "$running_image" != "$IMAGE_REF" ]]; then
      echo "Running image $running_image does not match $IMAGE_REF" >&2
      false
    fi

    backend_healthy=true
    break
  fi

  sleep 2
done

if [[ "$backend_healthy" != "true" ]]; then
  echo "Backend did not become healthy at $HEALTH_URL" >&2
  docker logs --tail=100 school-mgt-backend >&2 || true
  false
fi

echo "Backend is healthy. Running platform administrator bootstrap..." >&2

# This is a one-shot service. Its profile is activated only for this command.
# The existing .env.admin is injected by the service's Compose env_file.
# --no-deps prevents Compose from restarting already-healthy dependencies.
if ! IMAGE_REF="$IMAGE_REF" compose \
  --profile admin-bootstrap \
  run --rm --no-deps admin-bootstrap; then
  echo "deploy.sh: platform administrator bootstrap failed" >&2
  false
fi

echo "Platform administrator bootstrap completed successfully." >&2

# Only record the deployment as successful after bootstrap also succeeds.
if [[ -n "$previous_image" && "$previous_image" != "$IMAGE_REF" ]]; then
  printf '%s\n' "$previous_image" > "$STATE_FILE.tmp"
  mv -f "$STATE_FILE.tmp" "$STATE_FILE"
fi

printf '%s\n' "$IMAGE_REF" > "$SUCCESS_FILE.tmp"
mv -f "$SUCCESS_FILE.tmp" "$SUCCESS_FILE"
persist_image_ref "$IMAGE_REF"

trap - ERR

echo "Deployment and platform administrator bootstrap succeeded: $IMAGE_REF"
