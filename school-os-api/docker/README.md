# Docker startup

## Start the application

1. Copy `.env.docker.example` to the project root as `.env` and replace all placeholder secrets. Set unique database admin, migration, and runtime credentials and `JWT_SECRET_KEY` (at least 32 characters) and Paystack keys.
2. Build the application images: `./docker/build-images.ps1`.
3. Start PostgreSQL: `./docker/run-database.ps1`.
4. Start the backend after PostgreSQL is healthy: `./docker/run-backend.ps1`. It runs Flyway once in a short-lived migration container, then starts the API with only the DML runtime database credentials.

### Server monitoring

Prometheus, Grafana and Prometheus Node Exporter have been removed. On the Azure staging VM, server monitoring is provided by **Beszel** (Hub + Agent), defined in `deploy/azure/docker-compose.yml`. The Hub is bound exclusively to the VM's Tailscale address `100.113.111.23:8090` and is not publicly reachable. The Agent uses `network_mode: host` for host network statistics and a filtered Docker socket proxy (`127.0.0.1:2375`) for per-container metrics. A read-only `docker.sock` bind alone does not restrict Docker API operations; the proxy allows only the GET endpoints Beszel needs and blocks all POST/mutating calls. Container inspection and logs remain a Portainer CE responsibility, and application log lines remain in the backend data volume.

The backend still exposes Actuator `/health` on management port `9090` inside Docker only; deployment health checks use it. The `/actuator/prometheus` endpoint is still present but has no scraper in this repository. The normal application port remains `8080`. Do not publish port `9090` to the host.

Use `docker logs -f school-mgt-backend` for application startup and runtime state, and Portainer CE for container logs. Beszel provides host and container resource metrics and alerts, not centralized log search or advanced application-level metrics (JVM/HTTP histograms).

## Containers, ports, and persistence

The scripts use the shared `school-mgt-network` network. Named volumes preserve PostgreSQL data (`school-mgt-database-data`) and backend log files (`school-mgt-backend-data`). On Azure staging, Beszel Hub and Agent state use `school-mgt-beszel-data` and `school-mgt-beszel-agent-data`. The old `school-mgt-prometheus-data` and `school-mgt-grafana-data` volumes are retained for rollback only. PostgreSQL is private by default; set `POSTGRES_HOST_PORT` only when local maintenance access is required. The API binds to a loopback host address by default. Never expose the database or API directly to the public network without an HTTPS ingress and firewall rules.

The PostgreSQL image creates a non-superuser migration role and a DML-only runtime role on a fresh volume. The one-shot migration container receives migration credentials; the long-running API receives only runtime credentials. The init scripts run only when PostgreSQL initializes an empty data volume. For an existing volume, take a backup, start the database container, then run `./docker/provision-database-roles.ps1` before starting the backend. Keep the `DB_ADMIN_*` credentials for database administration only. Direct non-Docker production launches must run the application once with the `migrate` profile and `SPRING_MAIN_WEB_APPLICATION_TYPE=none` before starting the API with the `prod` profile.

Beszel's Agent requires an ARM64 Linux Docker host for full host metrics; it is deployed only on the Azure staging VM in `deploy/azure/`. There is no Beszel deployment on OCI production.

Keep `.env` and the host-only `.env.monitoring` private: the scripts pass values into containers and do not bake them into images. Beszel and socket-proxy images are pinned by immutable digest; review and update them deliberately as part of maintenance.

## Environment variable layout

The project root `.env` is the **local** environment file. `docker/Import-ProjectEnvironment.ps1` loads every key from it into the process before Gradle or the Docker scripts run. It is organized into commented sections that mirror `src/main/resources/application.properties`:

- runtime profile and task execution
- databases and connection pools
- URLs, CORS and the browser-origin gate
- authentication, JWT and encryption
- email/SMTP
- notification providers
- reCAPTCHA
- rate limiting and Redis
- Tomcat/HTTP tuning
- storage, support and antivirus
- tenant deletion and archives
- subscription billing
- tenant-fee Paystack (separate from subscription billing)
- ZAP scan exemption
- local/CI tooling

Rules:

- A value in `.env` overrides the matching `${VAR:default}` in `application.properties`.
- An empty value means “use the application default” unless that setting is required.
- Do **not** move variables between files. The deployment pipeline expects specific keys in specific host files.

On the deployment host, Compose uses separate host-only files, wired in `deploy/oci/docker-compose.yml`:

- `.env.database` — PostgreSQL and migration/runtime database credentials
- `.env.migration` — migration-only settings
- `.env.runtime` — API runtime settings (CORS, URLs, JWT, SMTP, subscription keys, etc.)
- `.env.monitoring` — Beszel Hub URL, agent public key and token
- `.env.admin` — one-shot platform-admin bootstrap credentials
- `.env.deploy` — deployment settings, including the persisted `IMAGE_REF`

`deploy/oci/deploy.sh` writes the successfully deployed `IMAGE_REF` to both `.env.deploy` and `.env`, so later Compose commands from `/opt/school-os-api` resolve the last good image without extra scripting. Keep all of these files private and out of Git.
