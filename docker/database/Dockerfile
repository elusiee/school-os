ARG POSTGRES_VERSION=17-alpine
FROM postgres:${POSTGRES_VERSION}

COPY database/init/ /docker-entrypoint-initdb.d/
RUN chmod +x /docker-entrypoint-initdb.d/10-create-app-roles.sh

USER postgres

HEALTHCHECK --interval=10s --timeout=5s --start-period=10s --retries=10 \
  CMD pg_isready -U "$POSTGRES_USER" -d "$POSTGRES_DB"
