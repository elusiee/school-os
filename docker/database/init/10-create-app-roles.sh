#!/bin/sh
set -eu

psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  --set=ON_ERROR_STOP=1 \
  --set=db_name="$POSTGRES_DB" \
  --set=app_user="$DB_USERNAME" \
  --set=app_password="$DB_PASSWORD" \
  --set=migration_user="$DB_MIGRATION_USERNAME" \
  --set=migration_password="$DB_MIGRATION_PASSWORD" \
  --file=/docker-entrypoint-initdb.d/roles.sql
