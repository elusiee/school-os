#!/bin/sh
set -eu

# Shared idempotent SQL, also used by deploy.sh on existing volumes.
psql --username "$POSTGRES_USER" --dbname postgres \
  --set=ON_ERROR_STOP=1 \
  --set=admin_db=school_admin_db \
  --file /docker-entrypoint-initdb.d/admin-database.sql.tmpl
