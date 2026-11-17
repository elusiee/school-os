#!/bin/sh
set -eu

APP_DIR="${APP_DIR:-/opt/school-mgt-system}"

[ "$(uname -m)" = "aarch64" ] || { echo "ARM64 OCI host required" >&2; exit 1; }
grep -q 'Ubuntu' /etc/os-release || { echo "Ubuntu host required" >&2; exit 1; }
command -v docker >/dev/null || { echo "Docker Engine is required" >&2; exit 1; }
docker compose version >/dev/null || { echo "Docker Compose plugin is required" >&2; exit 1; }

install -d -m 750 "$APP_DIR"
install -d -m 700 "$APP_DIR/postgres-init" "$APP_DIR/backups" \
  "$APP_DIR/monitoring/grafana/provisioning" "$APP_DIR/monitoring/grafana/dashboards"

docker network inspect school-mgt-network >/dev/null 2>&1 ||
  docker network create school-mgt-network >/dev/null
database_volume_exists=0
if docker volume inspect school-mgt-database-data >/dev/null 2>&1; then
  database_volume_exists=1
elif ! docker volume create school-mgt-database-data >/dev/null; then
  echo "Could not create school-mgt-database-data" >&2
  exit 1
fi
docker volume inspect school-mgt-backend-data >/dev/null 2>&1 ||
  docker volume create school-mgt-backend-data >/dev/null
for volume in school-mgt-redis-data school-mgt-clamav-data school-mgt-prometheus-data school-mgt-grafana-data; do
  docker volume inspect "$volume" >/dev/null 2>&1 || docker volume create "$volume" >/dev/null
done

for file in .env.database .env.migration .env.runtime .env.deploy .env.monitoring .env.admin; do
  if [ ! -e "$APP_DIR/$file" ]; then
    : > "$APP_DIR/$file"
    chmod 600 "$APP_DIR/$file"
    echo "Created empty $APP_DIR/$file; populate it before deployment."
  else
    chmod 600 "$APP_DIR/$file"
  fi
done

if docker ps -a --filter name='^school-mgt-database$' --format '{{.Names}}' | grep -qx school-mgt-database; then
  echo "Existing database container detected; review backups before changing initialization." >&2
fi
if [ "$database_volume_exists" -eq 1 ] && [ "${ALLOW_EXISTING_DATABASE_VOLUME:-0}" != "1" ]; then
  echo "Database volume already exists. Back it up and assess roles/migrations first." >&2
  echo "Re-run with ALLOW_EXISTING_DATABASE_VOLUME=1 only after that review." >&2
  exit 4
fi

echo "Host preparation checks completed for $APP_DIR."
