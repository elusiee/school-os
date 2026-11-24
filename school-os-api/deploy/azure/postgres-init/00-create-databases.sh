#!/bin/sh
set -eu

psql --username "$POSTGRES_USER" --dbname postgres \
  --set=ON_ERROR_STOP=1 \
  --set=admin_db=school_admin_db <<'SQL'
SELECT format('CREATE DATABASE %I', :'admin_db')
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = :'admin_db') \gexec
SQL
