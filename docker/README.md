# Docker startup

## Start the application and monitoring

1. Copy `.env.docker.example` to the project root as `.env` and replace all placeholder secrets. Set unique database admin, migration, and runtime credentials, `JWT_SECRET_KEY` (at least 32 characters), Paystack keys, and `GRAFANA_ADMIN_PASSWORD`.
2. Build the application images: `./docker/build-images.ps1`.
3. Start PostgreSQL: `./docker/run-database.ps1`.
4. Start the backend after PostgreSQL is healthy: `./docker/run-backend.ps1`. It runs Flyway once in a short-lived migration container, then starts the API with only the DML runtime database credentials.
5. On a Linux production host, start host metrics: `./docker/run-node-exporter.ps1`.
6. Start Prometheus: `./docker/run-prometheus.ps1`.
7. Start Grafana: `./docker/run-grafana.ps1`.

Grafana binds to `127.0.0.1:<GRAFANA_HOST_PORT>` (default port `3000`). On the server, access it through an SSH tunnel or an HTTPS reverse proxy with administrator access controls. Log in with `GRAFANA_ADMIN_USER` and `GRAFANA_ADMIN_PASSWORD` from `.env`. The provisioned **School Management System Overview** dashboard is under the **School Management** folder. Its Prometheus data source is configured automatically. Prometheus itself is only reachable on the Docker network, not published on a host port.

The backend exposes Actuator on management port `9090` inside Docker only. Prometheus scrapes `/actuator/prometheus` there; the normal application port remains `8080`. Health and Prometheus endpoints are not published to the host. Do not add a public port mapping for `9090`.

The backend dashboard includes scrape status, HTTP request rate, JVM memory, and Linux host CPU and memory. To explore more metrics in Grafana, open **Explore**, select **Prometheus**, and try queries such as `up`, `http_server_requests_seconds_count`, `jvm_memory_used_bytes`, `node_cpu_seconds_total`, or `node_memory_MemAvailable_bytes`. Prometheus begins collecting when its container starts; charts fill as requests and scrape samples arrive. A backend `up` value of `1` means Prometheus can scrape it; `0` means the target is unreachable or unhealthy.

To follow startup and runtime state from the server, use `docker logs -f school-mgt-backend`, `docker logs -f school-mgt-prometheus`, or `docker logs -f school-mgt-grafana`. This Grafana/Prometheus setup collects metrics, not application log lines. Centralized log search and log alerts require a log collector and store such as Grafana Alloy and Loki, which are not included here.

## Containers, ports, and persistence

The scripts use the shared `school-mgt-network` network. Named volumes preserve PostgreSQL data (`school-mgt-database-data`), backend log files (`school-mgt-backend-data`), Prometheus time-series data (`school-mgt-prometheus-data`), and Grafana users/dashboards (`school-mgt-grafana-data`). PostgreSQL is private by default; set `POSTGRES_HOST_PORT` only when local maintenance access is required. The API and Grafana bind to loopback host addresses by default for a local HTTPS reverse proxy. Never expose the database, API, or Grafana directly to the public network without an HTTPS ingress and firewall rules.

The PostgreSQL image creates a non-superuser migration role and a DML-only runtime role on a fresh volume. The one-shot migration container receives migration credentials; the long-running API receives only runtime credentials. The init scripts run only when PostgreSQL initializes an empty data volume. For an existing volume, take a backup, start the database container, then run `./docker/provision-database-roles.ps1` before starting the backend. Keep the `DB_ADMIN_*` credentials for database administration only. Direct non-Docker production launches must run the application once with the `migrate` profile and `SPRING_MAIN_WEB_APPLICATION_TYPE=none` before starting the API with the `prod` profile.

Node Exporter is for Linux Docker hosts. It needs host PID visibility and a read-only mount of `/`; run it only on the production Linux host (it will not provide Windows host metrics through Docker Desktop). If not running it, the Linux host panels will have no data; application metrics still work.

In production, put Grafana behind HTTPS and restrict access with your firewall or reverse proxy. Keep `.env` private: the scripts pass values into containers and do not bake `.env` into images. Image tags are pinned in the scripts; review and update them deliberately as part of maintenance.
