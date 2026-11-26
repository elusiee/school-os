#!/bin/sh
# Provision the migration role (both databases) and a DISTINCT application
# runtime role per database. The bootstrap superuser is never reused by the
# application. Environment variables are supplied by .env.database; the
# INIT_ADMIN_DB_* mirror values come from .env.runtime at provisioning time.
set -eu

provision() {
  database="$1"
  runtime_user="$2"
  runtime_password="$3"

  # Migration role comes from the shared template so fresh and existing
  # volumes are reconciled with exactly the same SQL.
  psql --username "$POSTGRES_USER" --dbname "$database" \
    --set=ON_ERROR_STOP=1 \
    --set=db="$database" \
    --set=migration_user="$DB_MIGRATION_USERNAME" \
    --set=migration_password="$DB_MIGRATION_PASSWORD" \
    --file /docker-entrypoint-initdb.d/migration-role.sql.tmpl

  # Runtime role uses its own shared template with exactly the same privileges
  # on fresh and existing volumes.
  psql --username "$POSTGRES_USER" --dbname "$database" \
    --set=ON_ERROR_STOP=1 \
    --set=db="$database" \
    --set=migration_user="$DB_MIGRATION_USERNAME" \
    --set=runtime_user="$runtime_user" \
    --set=runtime_password="$runtime_password" \
    --file /docker-entrypoint-initdb.d/runtime-role.sql.tmpl
}

# school_db runtime role: DB_USERNAME / DB_PASSWORD (mirrors .env.runtime).
provision school_db "$DB_USERNAME" "$DB_PASSWORD"
# school_admin_db runtime role: INIT_ADMIN_DB_* mirrors ADMIN_DB_* in .env.runtime.
provision school_admin_db "$INIT_ADMIN_DB_USERNAME" "$INIT_ADMIN_DB_PASSWORD"
