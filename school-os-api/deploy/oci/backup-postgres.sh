#!/bin/sh
set -eu

APP_DIR="${APP_DIR:-/opt/school-os-api}"
DATABASE_CONTAINER="${DATABASE_CONTAINER:-school-mgt-database}"
BACKUP_DIR="${BACKUP_DIR:-$APP_DIR/backups}"
timestamp="$(date -u +%Y%m%dT%H%M%SZ)"

if [ ! -f "$APP_DIR/.env.database" ]; then
  echo "Missing $APP_DIR/.env.database" >&2
  exit 2
fi

# shellcheck disable=SC1091
. "$APP_DIR/.env.database"
umask 077
mkdir -p "$BACKUP_DIR"

for database in school_db school_admin_db; do
  output="$BACKUP_DIR/${database}-${timestamp}.dump"
  docker exec -e PGPASSWORD="$DB_ADMIN_PASSWORD" "$DATABASE_CONTAINER" \
    pg_dump --format=custom --no-owner --username "$DB_ADMIN_USERNAME" \
    --dbname "$database" > "$output"
  chmod 600 "$output"
  echo "Created $output"
done

# Old Prometheus/Grafana volumes are retained for rollback; no Beszel on production.
for volume in school-mgt-backend-data school-mgt-redis-data school-mgt-clamav-data school-mgt-prometheus-data school-mgt-grafana-data; do
  output="$BACKUP_DIR/${volume}-${timestamp}.tar.gz"
  docker run --rm \
    -v "$volume:/data:ro" \
    -v "$BACKUP_DIR:/backup" \
    alpine:3.20 tar -czf "/backup/$(basename "$output")" -C /data .
  chmod 600 "$output"
  echo "Created $output"
done
