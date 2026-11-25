
#!/usr/bin/env bash
set -Eeuo pipefail

docker network inspect school-mgt-network >/dev/null 2>&1 \
  || docker network create school-mgt-network

# Retain the old Prometheus/Grafana volumes on existing hosts for rollback.
# Their data is never deleted; production no longer runs those services.
for v in school-mgt-database-data school-mgt-backend-data school-mgt-redis-data \
         school-mgt-clamav-data school-mgt-prometheus-data school-mgt-grafana-data; do
  docker volume create "$v" >/dev/null
done

APP_DIR="${APP_DIR:-/opt/school-os-api}"
COMPOSE_FILE="$APP_DIR/docker-compose.yml"
# IMAGE_REF is persisted in .env.deploy so any later Compose command that uses
# the standard env-file set can resolve the last successfully deployed image.
DEPLOY_ENV="$APP_DIR/.env.deploy"
STATE_FILE="$APP_DIR/previous-image"
SUCCESS_FILE="$APP_DIR/current-image"
MIGRATION_FILE="$APP_DIR/last-migration"
LOCK_FILE="$APP_DIR/deploy.lock"

require_file() {
  [[ -f "$1" ]] || {
    echo "Missing required file: $1" >&2
    exit 2
  }
}

require_file "$COMPOSE_FILE"
require_file "$DEPLOY_ENV"
require_file "$APP_DIR/.env.database"
require_file "$APP_DIR/.env.migration"
require_file "$APP_DIR/.env.runtime"
require_file "$APP_DIR/.env.monitoring"
require_file "$APP_DIR/.env.admin"

[[ -n "${IMAGE_REF:-}" ]] || {
  echo "IMAGE_REF is required" >&2
  exit 2
}

# Keep platform administrator credentials readable only by the deployment user.
chmod 600 "$APP_DIR/.env.admin"

# Check required bootstrap settings without displaying their values.
grep -Eq '^PLATFORM_ADMIN_EMAIL=.+$' "$APP_DIR/.env.admin" || {
  echo "PLATFORM_ADMIN_EMAIL is missing or empty in .env.admin" >&2
  exit 2
}

grep -Eq '^PLATFORM_ADMIN_PASSWORD=.+$' "$APP_DIR/.env.admin" || {
  echo "PLATFORM_ADMIN_PASSWORD is missing or empty in .env.admin" >&2
  exit 2
}

HEALTH_URL="http://127.0.0.1:${MANAGEMENT_HOST_PORT:-9090}/actuator/health"

exec 9>"$LOCK_FILE"
flock -n 9 || {
  echo "Another deployment is already running" >&2
  exit 3
}

cd "$APP_DIR"

compose() {
  docker compose \
    --env-file "$DEPLOY_ENV" \
    --env-file "$APP_DIR/.env.database" \
    --env-file "$APP_DIR/.env.runtime" \
    --env-file "$APP_DIR/.env.monitoring" \
    -f "$COMPOSE_FILE" "$@"
}

persist_image_ref() {
  local ref="$1"
  local target tmp

  # .env.deploy is used by the deployment scripts; .env is Compose's default
  # when no --env-file is supplied. Keep both in sync without dropping other keys.
  for target in "$DEPLOY_ENV" "$APP_DIR/.env"; do
    tmp="${target}.tmp.$$"
    if [[ -f "$target" ]]; then
      grep -v '^IMAGE_REF=' "$target" > "$tmp" || true
    fi
    printf 'IMAGE_REF=%s\n' "$ref" >> "$tmp"
    mv -f "$tmp" "$target"
    chmod 600 "$target"
  done
}

previous_image=""
if docker inspect school-mgt-backend >/dev/null 2>&1; then
  previous_image="$(docker inspect --format '{{.Config.Image}}' school-mgt-backend)"
fi

rollback() {
  local status=$?

  if [[ -n "$previous_image" ]]; then
    echo "Deployment failed; restoring previous image" >&2
    IMAGE_REF="$previous_image" compose up -d --no-deps backend || true
    persist_image_ref "$previous_image"
    printf '%s\n' "$previous_image" > "$SUCCESS_FILE.tmp"
    mv -f "$SUCCESS_FILE.tmp" "$SUCCESS_FILE"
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
)

# Production has no Prometheus, Grafana, Node Exporter or Beszel deployment.
IMAGE_REF="$IMAGE_REF" compose up -d \
  postgres redis clamav

for service in \
  school-mgt-database \
  school-mgt-redis \
  school-mgt-clamav; do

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

IMAGE_REF="$IMAGE_REF" compose pull migrate backend

# Run Flyway migrations using the dedicated migration role.
# Both school and admin databases are migrated by the migrate profile.
echo "Running database migrations (profile: migrate)..." >&2

if ! IMAGE_REF="$IMAGE_REF" compose run --rm --no-deps migrate; then
  echo "Migration failed; aborting before backend restart" >&2
  false
fi

printf '%s\n' "$IMAGE_REF" > "$MIGRATION_FILE.tmp"
mv -f "$MIGRATION_FILE.tmp" "$MIGRATION_FILE"

docker run --rm -v school-mgt-backend-data:/data alpine:3 \
  chown -R 65532:65532 /data >/dev/null 2>&1 || true

IMAGE_REF="$IMAGE_REF" compose up -d --no-deps backend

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
IMAGE_REF="$IMAGE_REF" compose \
  --profile admin-bootstrap \
  run --rm --no-deps admin-bootstrap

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
