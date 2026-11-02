# Production deployment runbook

## Architecture

The root Gradle project is the single Spring Boot application. GitHub's
`ubuntu-24.04-arm` runner executes tests, Spring AOT and GraalVM Native Image,
then publishes a `linux/arm64` image to GHCR. OCI only pulls and runs that
image. PostgreSQL 17 Alpine runs one container, `school-mgt-database`, with
independent `school_db` and `school_admin_db` databases on the private
`school-mgt-network`.

The application has two custom data sources:

| Database | JDBC host | Flyway location |
|---|---|---|
| `school_db` | `school-mgt-database:5432` | `classpath:db/migration` |
| `school_admin_db` | `school-mgt-database:5432` | `classpath:db/migration-admin` |

`prod` never runs Flyway. The `migrate` profile selects the migration account,
runs both Flyway beans, and exits nonzero if either migration fails. Hibernate
continues to use `ddl-auto=validate`.

## Files

Created:

- `.github/workflows/deploy.yml`
- `docker/backend/Dockerfile.native`
- `deploy/oci/docker-compose.yml`
- `deploy/oci/deploy.sh`
- `deploy/oci/rollback.sh`
- `deploy/oci/prepare-host.sh`
- `deploy/oci/backup-postgres.sh`
- `deploy/oci/postgres-init/00-create-databases.sh`
- `deploy/oci/postgres-init/10-provision-roles.sh`
- `src/main/java/com/empuci/school_mgt_system/config/MigrationRunner.java`
- `src/main/resources/db/migration-admin/V7__remove_seeded_payment_credentials.sql`
- `.env.database.example`
- `.env.migration.example`
- `.env.runtime.example`
- `.env.deploy.example`
- `.env.monitoring.example`

Modified:

- `build.gradle.kts`
- `.dockerignore`
- `.gitignore`
- `src/main/java/com/empuci/school_mgt_system/SchoolMgtSystemApplication.java`
- `src/main/java/com/empuci/school_mgt_system/config/FlywayConfig.java`
- `src/main/java/com/empuci/school_mgt_system/config/PaystackConfig.java`
- `src/main/resources/application-prod.properties`
- `src/main/resources/application-migrate.properties`
- `src/main/resources/application-dev.properties`
- `src/main/resources/application.properties`
- `docker/prometheus/prometheus.yml`
- `docker/grafana/provisioning/datasources/prometheus.yml`
- `deploy/oci/docker-compose.yml`

## Gradle and native build

The exact commands used by CI are:

```bash
./gradlew --no-daemon help
./gradlew --no-daemon test
./gradlew --no-daemon nativeCompile --stacktrace
test -x build/native/nativeCompile/school-mgt-system
file build/native/nativeCompile/school-mgt-system
```

The native executable is `build/native/nativeCompile/school-mgt-system`.
The regular JVM test task excludes only incompatible native test-AOT generated
repository sources; production `processAot` and `nativeCompile` remain enabled.
Native compilation and Docker construction must be verified by the ARM64
workflow, not on Windows.

## GitHub configuration

Required secrets:

- `OCI_HOST`
- `OCI_USER`
- `OCI_SSH_PRIVATE_KEY`
- `OCI_KNOWN_HOSTS`
- `GHCR_DEPLOY_TOKEN` with `read:packages`

Optional variable:

- `OCI_APP_DIR` (default `/opt/school-mgt-system`)

The workflow grants `GITHUB_TOKEN` only `contents: read` and `packages: write`.
Production deployments are serialized with a non-cancelling concurrency group.

## OCI preparation

Install Docker Engine and its Compose plugin using the approved OCI/Ubuntu
procedure. As the deployment user, run:

```bash
sudo mkdir -p /opt/school-mgt-system
sudo chown "$USER:$USER" /opt/school-mgt-system
scp deploy/oci/prepare-host.sh <oci-user>@<oci-host>:/opt/school-mgt-system/
ssh <oci-user>@<oci-host> 'chmod 700 /opt/school-mgt-system/prepare-host.sh && /opt/school-mgt-system/prepare-host.sh'
```

The script verifies Ubuntu/aarch64, Docker and Compose, creates the network
and volumes only when absent, and never overwrites environment files. If
`school-mgt-database-data` already exists, back it up and assess existing
schema/roles before changing initialization. Init scripts run only for an
empty PostgreSQL data directory.

Copy the five templates, remove `.example`, fill in real values, and set mode
`0600`:

```bash
for f in .env.database .env.migration .env.runtime .env.deploy .env.monitoring; do chmod 600 "/opt/school-mgt-system/$f"; done
```

`.env.database` is read by PostgreSQL provisioning and contains
`DB_ADMIN_USERNAME`, `DB_ADMIN_PASSWORD`, `DB_MIGRATION_USERNAME`,
`DB_MIGRATION_PASSWORD`, `DB_USERNAME`, `DB_PASSWORD`, and `POSTGRES_DB`.
`.env.migration` contains both JDBC URLs and only migration credentials.
`.env.runtime` contains both JDBC URLs and only runtime credentials plus
`JWT_SECRET_KEY`, `APP_ENCRYPTION_KEY`, mail, Paystack, Redis, notification,
rate-limit, and other application settings. `.env.deploy` contains bind
addresses/ports and memory limits. Never place admin or migration passwords
in `.env.runtime`.
`.env.monitoring` contains only the non-default `GRAFANA_ADMIN_USER` and
`GRAFANA_ADMIN_PASSWORD`. The Redis password belongs in `.env.runtime`; it is
passed to Redis and the backend but never published as a port.

The admin migration history includes a cleanup migration that removes the
old seeded Paystack test setting. Production Paystack values must be supplied
through `.env.runtime` and are never embedded in the image.

The PostgreSQL init scripts create both databases, `uuid-ossp` and `pgcrypto`,
the migration/runtime roles, migration ownership, and runtime DML/sequence
grants. For existing volumes, apply role changes only after backup with a
reviewed `psql` change; do not rerun initialization by deleting a volume.

## Production services, ports, and persistence

| Service | Image | Internal port(s) | Public host binding | Persistent volume |
|---|---|---:|---|---|
| `postgres` | `postgres:17-alpine` | 5432 | none | `school-mgt-database-data` |
| `redis` | `redis:7.4.2-alpine` | 6379 | none | `school-mgt-redis-data` |
| `clamav` | `clamav/clamav:1.4.3` | 3310 | none | `school-mgt-clamav-data` |
| `backend` | immutable GHCR ARM64 image | 8080, 9090 | `127.0.0.1:8080/9090` | `school-mgt-backend-data` |
| `prometheus` | `prom/prometheus:v3.5.0` | 9090 | none | `school-mgt-prometheus-data` |
| `grafana` | `grafana/grafana:12.1.1` | 3000 | loopback admin route only | `school-mgt-grafana-data` |
| `node-exporter` | `prom/node-exporter:v1.9.1` | 9100 | none | none |

Redis uses AOF (`everysec`) and `noeviction`; rate-limit keys have TTLs and
must not be silently evicted. Redis failures remain fail-closed through
`app.ratelimiter.redis.fail-open=false`. The backend receives
`RATELIMITER_STORAGE=redis`, `REDIS_HOST=redis`, `REDIS_PORT=6379`, and
`REDIS_PASSWORD`.

ClamAV receives no host port. Its signatures update inside the container;
the first startup can take several minutes and consumes substantial memory.
The backend is not started until the ClamAV healthcheck succeeds and
`ANTIVIRUS_ENABLED=true`, `ANTIVIRUS_FAIL_CLOSED=true`,
`ANTIVIRUS_HOST=clamav`, and `ANTIVIRUS_PORT=3310` are enforced. The existing
INSTREAM implementation rejects infected files with 400 and scanner
unavailability/timeouts with 503. The repository test suite covers clean,
EICAR, unavailable, error, fail-open, and disabled scanner cases; an OCI
smoke test should repeat clean/EICAR/unavailable cases using a disposable
test upload.

Prometheus keeps 15 days of data, scrapes itself, the backend management
endpoint, and node-exporter every 15 seconds, and has no public port.
Grafana uses the existing provisioning files and the datasource URL
`http://prometheus:9090`; it loads the existing dashboard automatically.
Only the authenticated loopback Grafana route should be exposed through an
additional protected administrative proxy route. Node-exporter uses host PID
and read-only `/` mounts to collect host CPU, memory, disk, and filesystem
metrics.

The backend maps `/app/storage` to `school-mgt-backend-data` and explicitly
sets `ASSETS_STORAGE_DIR=/app/storage/assets` and
`SUPPORT_STORAGE_DIR=/app/storage/support-attachments`. Uploaded logos,
documents, support attachments, and archived imports therefore survive
backend recreation.

Resource reservations are intentionally conservative: PostgreSQL 256 MiB,
Redis 128 MiB, ClamAV 512 MiB, backend 384 MiB, Prometheus/Grafana 192 MiB
each, and node-exporter 32 MiB. ClamAV may require temporary extra memory
during signature updates; stop Grafana or Prometheus temporarily before
starving PostgreSQL/backend, but do not stop Redis or ClamAV while accepting
traffic.

## Provider configuration audit

No containers are created for external providers. Set only the selected
provider in `.env.runtime`:

- **Email:** `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`,
  `SMTP_AUTH`, `SMTP_SSL_ENABLE`, `SMTP_STARTTLS_ENABLE`,
  `EMAIL_ADDRESS`, `EMAIL_REPLY_TO_ADDRESS`.
- **SMS/WhatsApp:** `NOTIFICATION_ACTIVE_PROVIDER` (`TERMII`,
  `SENDCHAMP`, `TWILIO`, or `AFRICAS_TALKING`) and the matching
  `*_API_BASE_URL`, `*_API_KEY`, sender/channel, Twilio SID/token, or
  Africa's Talking credentials already defined in `application.properties`.
  Do not populate unrelated providers unless the existing fallback path
  requires them.
- **Payments:** `PAYSTACK_SECRET_KEY` and `PAYSTACK_PUBLIC_KEY` must be
  production values. Webhook signature verification remains in the existing
  Paystack strategy; tenant-specific settings remain database-backed. No
  test credentials are used by production configuration.
- **reCAPTCHA:** leave `RECAPTCHA_ENABLED=false` unless the database-backed
  `RECAPTCHA.SITE_KEY`, `RECAPTCHA.SECRET_KEY`, and `RECAPTCHA.MIN_SCORE`
  values are configured and verified.

Secrets must remain in mode-`0600` files or GitHub/OCI secret stores and must
never be logged. The production management interface exposes only `health`
and `prometheus` on private port 9090.

## GHCR and deployment

Authenticate OCI with a read-only token:

```bash
printf '%s' "$GHCR_DEPLOY_TOKEN" |
  docker login ghcr.io --username <github-owner> --password-stdin
```

Push to `main` or run `workflow_dispatch`. CI uploads deployment scripts and
PostgreSQL init scripts, pulls `ghcr.io/<owner>/<repo>:sha-<commit>`, runs the
healthy PostgreSQL service, runs the one-shot migration service, and starts
the backend only after migration success. PostgreSQL has no published port.
The API is bound to `127.0.0.1:8080` and management to `127.0.0.1:9090`.

The real readiness check is:

```bash
curl --fail http://127.0.0.1:9090/actuator/health
```

The workflow also verifies ARM64, both database names, both
`flyway_schema_history` tables, the successful migration image marker, the
exact backend image tag, and PostgreSQL health. Logs are available with:

```bash
docker logs -f school-mgt-backend
docker logs -f school-mgt-database
```

## Backups and restore

Before risky migrations:

```bash
APP_DIR=/opt/school-mgt-system /opt/school-mgt-system/backup-postgres.sh
```

This writes mode-`0600` custom-format dumps outside the database container:
`school_db-<UTC timestamp>.dump` and `school_admin_db-<UTC timestamp>.dump`.
Store them off-host. Restore only during a planned maintenance window:

```bash
docker exec -i school-mgt-database pg_restore --clean --if-exists \
  --no-owner -U "$DB_ADMIN_USERNAME" -d school_db < school_db-backup.dump
docker exec -i school-mgt-database pg_restore --clean --if-exists \
  --no-owner -U "$DB_ADMIN_USERNAME" -d school_admin_db < school_admin_db-backup.dump
```

Use an interactive environment or `.pgpass` for restore authentication; do not
put passwords in command arguments or logs.

The same script creates timestamped mode-`0600` archives for
`school-mgt-backend-data`, `school-mgt-redis-data`,
`school-mgt-clamav-data`, `school-mgt-prometheus-data`, and
`school-mgt-grafana-data`. Restore a named
volume only while its service is stopped:

```bash
docker compose -f /opt/school-mgt-system/docker-compose.yml stop backend redis prometheus grafana
docker run --rm -v school-mgt-backend-data:/data -v /opt/school-mgt-system/backups:/backup alpine:3.20 \
  sh -c 'rm -rf /data/* && tar -xzf /backup/school-mgt-backend-data-<UTC>.tar.gz -C /data'
docker compose -f /opt/school-mgt-system/docker-compose.yml start redis prometheus grafana backend
```

Repeat for the other named volumes as needed. Never restore over a running
volume and never delete database volumes as part of application rollback.

## Rollback

`deploy.sh` records the previous working immutable image and updates that state
only after management health and image verification succeed. A failed
deployment restores the previous backend image without touching PostgreSQL or
volumes:

```bash
ssh <oci-user>@<oci-host> \
  'APP_DIR=/opt/school-mgt-system /opt/school-mgt-system/rollback.sh'
```

Rollback never reverses Flyway migrations. Review forward/backward schema
compatibility before deploying a rollback; restore database backups only as a
separately approved recovery action.

## Local verification and limitations

Verified locally:

- Gradle configuration and native task wiring.
- Full JVM test suite.
- Required deployment files and diff integrity.
- Spring AOT with both `prod,migrate` profiles.
- Unit-level VirusScanner clean/EICAR/fail-closed behavior.

Not verified locally by design:

- Linux ARM64 GraalVM native compilation.
- ARM64 Docker image construction or registry publication.
- OCI deployment.
- Real Redis, ClamAV, Prometheus, Grafana, and node-exporter runtime checks.

Those checks execute in GitHub Actions on `ubuntu-24.04-arm`. If native
compilation reports a dependency reachability issue, add a targeted Spring
`RuntimeHints` contribution rather than broad reflection configuration.
The workflow checks service health, Redis authentication, all three
Prometheus targets, Grafana health/provisioning files, node-exporter metrics,
the private Actuator endpoint, migration histories, and the backend storage
mount. A real EICAR upload and file survival test still requires an
authenticated application smoke-test fixture and should be performed during
the first OCI deployment rather than claiming local verification.
