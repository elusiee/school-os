#!/usr/bin/env bash
set -Eeuo pipefail

docker network inspect school-mgt-network >/dev/null 2>&1 \
  || docker network create school-mgt-network
for v in school-mgt-database-data school-mgt-backend-data school-mgt-redis-data \
         school-mgt-clamav-data school-mgt-prometheus-data school-mgt-grafana-data; do
  docker volume create "$v" >/dev/null
done

APP_DIR="${APP_DIR:-/opt/school-mgt-system}"
COMPOSE_FILE="$APP_DIR/docker-compose.yml"
DEPLOY_ENV="$APP_DIR/.env.deploy"
STATE_FILE="$APP_DIR/previous-image"
SUCCESS_FILE="$APP_DIR/current-image"
MIGRATION_FILE="$APP_DIR/last-migration"
LOCK_FILE="$APP_DIR/deploy.lock"

require_file() { [[ -f "$1" ]] || { echo "Missing $1" >&2; exit 2; }; }
require_file "$COMPOSE_FILE"
require_file "$DEPLOY_ENV"
require_file "$APP_DIR/.env.database"
require_file "$APP_DIR/.env.migration"
require_file "$APP_DIR/.env.runtime"
require_file "$APP_DIR/.env.monitoring"
[[ -n "${IMAGE_REF:-}" ]] || { echo "IMAGE_REF is required" >&2; exit 2; }

HEALTH_URL="http://127.0.0.1:${MANAGEMENT_HOST_PORT:-9090}/actuator/health"

exec 9>"$LOCK_FILE"
flock -n 9 || { echo "Another deployment is already running" >&2; exit 3; }
cd "$APP_DIR"

compose() {
  docker compose \
    --env-file "$DEPLOY_ENV" \
    --env-file "$APP_DIR/.env.database" \
    --env-file "$APP_DIR/.env.runtime" \
    --env-file "$APP_DIR/.env.monitoring" \
    -f "$COMPOSE_FILE" "$@"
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
  fi
  exit "$status"
}
trap rollback ERR

# Per-service health budget, in 2-second polls.
#
# ClamAV on a fresh volume downloads ~250 MB of signature databases and
# then test-loads them (peak RSS ~2.5 GB) before clamd starts. That takes
# 8-12 minutes on first run. The other services come up in tens of seconds.
# 900 polls = 30 minutes for ClamAV, 90-180 polls for the rest, so a slow
# first-run ClamAV no longer aborts the deploy while still bounding the
# wait so a genuinely broken service doesn't hang forever.
declare -A SERVICE_HEALTH_POLLS=(
  [school-mgt-database]=90          # 3 min
  [school-mgt-redis]=90             # 3 min
  [school-mgt-clamav]=900           # 30 min (first-run DB download + test)
  [school-mgt-prometheus]=90        # 3 min
  [school-mgt-node-exporter]=90     # 3 min
  [school-mgt-grafana]=180          # 6 min
)

IMAGE_REF="$IMAGE_REF" compose up -d postgres redis clamav prometheus node-exporter grafana
for service in school-mgt-database school-mgt-redis school-mgt-clamav school-mgt-prometheus school-mgt-node-exporter school-mgt-grafana; do
  max_polls="${SERVICE_HEALTH_POLLS[$service]:-120}"
  health=""
  for attempt in $(seq 1 "$max_polls"); do
    health="$(docker inspect --format '{{.State.Health.Status}}' "$service" 2>/dev/null || true)"
    [[ "$health" == "healthy" ]] && break
    [[ "$health" == "unhealthy" ]] && { echo "$service is unhealthy" >&2; exit 1; }
    sleep 2
  done
  if [[ "$health" != "healthy" ]]; then
    echo "$service did not become healthy after $((max_polls * 2))s" >&2
    docker logs --tail=80 "$service" >&2 || true
    exit 1
  fi
done

IMAGE_REF="$IMAGE_REF" compose pull migrate backend

# Run Flyway migrations using the dedicated migration role (school_migrator,
# which owns the public schema). The backend container is not allowed to run
# Flyway: it connects as school_runtime, which has USAGE but not CREATE on
# public, so it can only do DML, not schema changes.
echo "Running database migrations (profile: migrate)..." >&2
if ! IMAGE_REF="$IMAGE_REF" compose run --rm --no-deps migrate; then
  echo "Migration failed; aborting before backend restart" >&2
  exit 1
fi
printf '%s\n' "$IMAGE_REF" > "$MIGRATION_FILE.tmp"
mv -f "$MIGRATION_FILE.tmp" "$MIGRATION_FILE"

docker run --rm -v school-mgt-backend-data:/data alpine:3 \
  chown -R 65532:65532 /data >/dev/null 2>&1 || true
IMAGE_REF="$IMAGE_REF" compose up -d --no-deps backend

# Backend is a JVM container: 90 polls x 2s = 3 min floor, ~10 min ceiling
# (if curl itself times out each attempt). Plenty for cold start.
for attempt in $(seq 1 90); do
  if curl --fail --silent --show-error --max-time 5 "$HEALTH_URL" >/dev/null; then
    running_image="$(docker inspect --format '{{.Config.Image}}' school-mgt-backend)"
    [[ "$running_image" == "$IMAGE_REF" ]] || {
      echo "Running image $running_image does not match $IMAGE_REF" >&2
      exit 1
    }
    if [[ -n "$previous_image" && "$previous_image" != "$IMAGE_REF" ]]; then
      printf '%s\n' "$previous_image" > "$STATE_FILE.tmp"
      mv -f "$STATE_FILE.tmp" "$STATE_FILE"
    fi
    printf '%s\n' "$IMAGE_REF" > "$SUCCESS_FILE.tmp"
    mv -f "$SUCCESS_FILE.tmp" "$SUCCESS_FILE"
    trap - ERR
    echo "Deployment is healthy: $IMAGE_REF"
    exit 0
  fi
  sleep 2
done

echo "Backend did not become healthy at $HEALTH_URL" >&2
docker logs --tail=100 school-mgt-backend >&2 || true
exit 1