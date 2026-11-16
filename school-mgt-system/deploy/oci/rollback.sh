#!/usr/bin/env bash
set -Eeuo pipefail

APP_DIR="${APP_DIR:-/opt/school-mgt-system}"
COMPOSE_FILE="$APP_DIR/docker-compose.yml"
DEPLOY_ENV="$APP_DIR/.env.deploy"
STATE_FILE="$APP_DIR/previous-image"
HEALTH_URL="http://127.0.0.1:${MANAGEMENT_HOST_PORT:-9090}/actuator/health"

[[ -f "$DEPLOY_ENV" ]] || { echo "Missing $DEPLOY_ENV" >&2; exit 2; }
[[ -f "$APP_DIR/.env.runtime" ]] || { echo "Missing $APP_DIR/.env.runtime" >&2; exit 2; }
[[ -f "$APP_DIR/.env.monitoring" ]] || { echo "Missing $APP_DIR/.env.monitoring" >&2; exit 2; }
HEALTH_URL="http://127.0.0.1:${MANAGEMENT_HOST_PORT:-9090}/actuator/health"

[[ -s "$STATE_FILE" ]] || { echo "No previous image recorded at $STATE_FILE" >&2; exit 1; }
previous_image="$(cat "$STATE_FILE")"
IMAGE_REF="$previous_image" docker compose \
  --env-file "$DEPLOY_ENV" \
  --env-file "$APP_DIR/.env.runtime" \
  --env-file "$APP_DIR/.env.monitoring" \
  -f "$COMPOSE_FILE" \
  up -d --no-deps backend

for attempt in $(seq 1 60); do
  if curl --fail --silent --show-error --max-time 5 "$HEALTH_URL" >/dev/null; then
    running_image="$(docker inspect --format '{{.Config.Image}}' school-mgt-backend)"
    [[ "$running_image" == "$previous_image" ]] || {
      echo "Rollback image mismatch: $running_image" >&2
      exit 1
    }
    echo "Rollback is healthy: $previous_image"
    exit 0
  fi
  sleep 2
done

echo "Rollback did not become healthy at $HEALTH_URL" >&2
exit 1
