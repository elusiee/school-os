# School Management System: Beginner Deployment Guide

This guide explains how to deploy the current project from GitHub to an ARM64 Ubuntu server on OCI.

## Important status before you begin

The project is **not production-approved yet**. Local tests and builds pass, but production must remain blocked until the mandatory GitHub and staging security jobs pass:

- Dependency-Check with a working NVD feed/API key
- CodeQL, Semgrep, Gitleaks, OSV-Scanner and Trivy
- Authenticated OWASP ZAP scans
- Tenant/branch isolation and other staging security tests

Do not skip the security gate or deploy real customer data while those checks are incomplete.

## The simple picture

1. You push code to the `main` branch.
2. GitHub runs security checks and tests.
3. GitHub builds a Linux ARM64 Docker image.
4. GitHub publishes the image to GitHub Container Registry (GHCR).
5. GitHub connects to the OCI server over SSH.
6. The server runs database migrations, starts the services, and checks health.
7. GitHub stops if any required check fails.

## What you need first

- A GitHub repository containing this project.
- An ARM64 OCI Ubuntu server. The deployment scripts require `aarch64` and Ubuntu.
- Docker Engine and the Docker Compose plugin installed on that server.
- A DNS name and reverse proxy/firewall plan if the application will be internet-facing.
- An SMTP account, JWT secret, encryption key, database passwords, Redis password and Grafana password.
- A separate isolated staging environment with synthetic data.
- An NVD API key from the National Vulnerability Database.

Never put real passwords, private keys or API keys in Git files, `application.properties`, workflow YAML, issues or chat messages.

## Part 1: Configure GitHub

Open the repository on GitHub:

1. Click **Settings**.
2. Open **Secrets and variables**.
3. Open **Actions**.
4. Add the values below under **Secrets** unless the table says **Variable**.

### GitHub Actions secrets

| Name | What it is | Where to obtain it |
|---|---|---|
| `NVD_API_KEY` | Allows Dependency-Check to download NVD data reliably | Create an account/API key at NVD |
| `STAGING_URL` | Origin such as `https://staging.example.com` | The HTTPS address of the isolated staging server |
| `STAGING_USERNAME` | Email address of a dedicated synthetic staging user | Create a test user in the staging database |
| `STAGING_PASSWORD` | Password for that synthetic staging user | Set it when creating the staging user |
| `STAGING_SCHOOL_SLUG` | Tenant slug such as `demo-school` | The staging organization’s login URL slug |
| `OCI_SSH_PRIVATE_KEY` | Private SSH key for the deployment user | Generate with `ssh-keygen`; install only the public key on OCI |
| `OCI_KNOWN_HOSTS` | SSH host-key line for the OCI server | Run `ssh-keyscan -H your-server-hostname` from a trusted machine and verify it |
| `OCI_HOST` | OCI public IP or DNS name | OCI instance details |
| `OCI_USER` | Dedicated non-root deployment user | The user created on the OCI server |
| `GHCR_DEPLOY_TOKEN` | GitHub token allowing the OCI host to pull private images | Fine-grained token with only package read access |

### GitHub Actions variables

Open **Settings → Secrets and variables → Actions → Variables**:

| Name | Example | Meaning |
|---|---|---|
| `OCI_APP_DIR` | `/opt/school-mgt-system` | Optional server directory; leave unset to use this default |

`NVD_API_KEY`, SSH keys, registry tokens and staging authentication tokens are secrets, not variables.

## Part 2: Configure GitHub environments

Create these environments under **Settings → Environments**:

### `staging-security`

Add `STAGING_URL`, `STAGING_USERNAME`, `STAGING_PASSWORD` and `STAGING_SCHOOL_SLUG` as environment secrets. The workflow logs into `${STAGING_URL}/${STAGING_SCHOOL_SLUG}/api/v1/auth/login`, extracts the real `accessToken` field from the `LoginResponse`, masks it, and uses it only for the ZAP job. Protect this environment so only approved staging deployments or maintainers can use it.

### `production`

Enable **Required reviewers** and add at least one trusted reviewer. This creates the manual approval step before the production build/deploy job can run.

Do not put database passwords or the production JWT secret in GitHub Actions. They belong on the OCI server in protected files.

## Part 3: Protect the `main` branch

Under **Settings → Branches**, add a branch protection rule for `main`:

- Require a pull request before merging.
- Require approval from another person.
- Require status checks to pass.
- Select the security gate and test checks after the first workflow run creates them.
- Block force pushes and branch deletion.
- Restrict direct pushes.

## Part 4: Prepare the OCI server

Use an ARM64 Ubuntu OCI instance. Create a dedicated deployment user with Docker access and SSH-key authentication. Do not use root for GitHub deployment.

Install Docker Engine and verify:

```bash
uname -m
# Must print: aarch64

docker --version
docker compose version
```

Copy the repository's `deploy/oci/prepare-host.sh` to the server and run it:

```bash
sudo mkdir -p /opt/school-mgt-system
sudo chown "$USER":"$USER" /opt/school-mgt-system
cd /opt/school-mgt-system
./prepare-host.sh
```

The GitHub workflow later copies the deployment scripts and monitoring files into this directory. The script creates persistent Docker volumes and protected environment-file placeholders.

If this is an existing installation, do not run host preparation casually. First make a database backup and use:

```bash
ALLOW_EXISTING_DATABASE_VOLUME=1 ./prepare-host.sh
```

Only use that flag after confirming the existing database is backed up and its migrations are understood.

## Part 5: Create the five OCI environment files

These files are read by Docker Compose and must exist on the server:

```text
/opt/school-mgt-system/.env.database
/opt/school-mgt-system/.env.migration
/opt/school-mgt-system/.env.runtime
/opt/school-mgt-system/.env.deploy
/opt/school-mgt-system/.env.monitoring
```

Set permissions:

```bash
chmod 600 /opt/school-mgt-system/.env.*
```

Generate strong random values instead of using the examples:

```bash
openssl rand -base64 48
openssl rand -base64 32
```

### `.env.database`

This file is used by PostgreSQL initialization and health checks:

```dotenv
POSTGRES_USER=db_admin
POSTGRES_PASSWORD=REPLACE_WITH_A_LONG_RANDOM_PASSWORD
DB_ADMIN_USERNAME=db_admin
DB_ADMIN_PASSWORD=REPLACE_WITH_A_DIFFERENT_LONG_RANDOM_PASSWORD
DB_MIGRATION_USERNAME=db_migrator
DB_MIGRATION_PASSWORD=REPLACE_WITH_A_DIFFERENT_LONG_RANDOM_PASSWORD
DB_USERNAME=school_runtime
DB_PASSWORD=REPLACE_WITH_A_DIFFERENT_LONG_RANDOM_PASSWORD
```

The database admin account is for PostgreSQL administration only. The migration account is for Flyway migrations. The runtime account is for normal application traffic.

### `.env.migration`

This file is used only by the one-shot migration container:

```dotenv
DB_MIGRATION_USERNAME=db_migrator
DB_MIGRATION_PASSWORD=THE_SAME_VALUE_AS_DATABASE_FILE
SCHOOL_DB_URL=jdbc:postgresql://school-mgt-database:5432/school_db
ADMIN_DB_URL=jdbc:postgresql://school-mgt-database:5432/school_admin_db
APP_ENCRYPTION_KEY=REPLACE_WITH_A_PRODUCTION_ENCRYPTION_KEY
JWT_SECRET_KEY=REPLACE_WITH_A_LONG_RANDOM_JWT_SECRET
```

Do not change the encryption key after encrypted production data exists unless you have a tested key-rotation procedure.

### `.env.runtime`

This file is used by the backend:

```dotenv
DB_USERNAME=school_runtime
DB_PASSWORD=THE_SAME_VALUE_AS_DATABASE_FILE
SCHOOL_DB_URL=jdbc:postgresql://school-mgt-database:5432/school_db
ADMIN_DB_URL=jdbc:postgresql://school-mgt-database:5432/school_admin_db
APP_ENCRYPTION_KEY=THE_SAME_PRODUCTION_ENCRYPTION_KEY
JWT_SECRET_KEY=THE_SAME_PRODUCTION_JWT_SECRET
JWT_EXPIRATION_MINUTES=15
JWT_IMPERSONATION_EXPIRATION_MINUTES=10

REDIS_PASSWORD=REPLACE_WITH_A_LONG_RANDOM_PASSWORD
SMTP_HOST=REPLACE_WITH_YOUR_SMTP_HOST
SMTP_PORT=465
SMTP_USERNAME=REPLACE_WITH_SMTP_USERNAME
SMTP_PASSWORD=REPLACE_WITH_SMTP_PASSWORD
SMTP_AUTH=true
SMTP_SSL_ENABLE=true
SMTP_STARTTLS_ENABLE=false

# Configure these only if the application integration requires them.
PAYSTACK_SECRET_KEY=REPLACE_WITH_PRODUCTION_PROVIDER_SECRET
PAYSTACK_PUBLIC_KEY=REPLACE_WITH_PRODUCTION_PROVIDER_PUBLIC_KEY
```

Use the real production provider settings only after payment webhook signature, replay and idempotency tests pass in staging.

### `.env.deploy`

This file controls the deployment directory and safe local bindings:

```dotenv
APP_DIR=/opt/school-mgt-system
APP_BIND_ADDRESS=127.0.0.1
APP_HOST_PORT=8080
MANAGEMENT_BIND_ADDRESS=127.0.0.1
MANAGEMENT_HOST_PORT=9090
GRAFANA_BIND_ADDRESS=127.0.0.1
GRAFANA_HOST_PORT=3000
```

Keep management, Grafana, PostgreSQL, Redis, ClamAV, Prometheus and Node Exporter private. Put a properly authenticated reverse proxy in front of only the public application port.

### `.env.monitoring`

```dotenv
GRAFANA_ADMIN_USER=REPLACE_WITH_A_NONDEFAULT_ADMIN_NAME
GRAFANA_ADMIN_PASSWORD=REPLACE_WITH_A_LONG_RANDOM_PASSWORD
```

## Part 6: First deployment to staging

Use a separate OCI host or isolated environment and synthetic data.

1. Create the five environment files with staging credentials.
2. Configure `STAGING_URL`, `STAGING_USERNAME`, `STAGING_PASSWORD` and `STAGING_SCHOOL_SLUG` in the `staging-security` GitHub environment.
3. Push a pull request.
4. Wait for repository validation, secret scanning, SAST, dependency scans, infrastructure scans and tests.
5. Fix every failure. Do not suppress a finding just to make the workflow green.
6. Run the authenticated ZAP checks against staging.
7. Execute negative tests: cross-organization UUID access, cross-branch access, missing tenant context, unauthorized admin operations, invalid payment webhooks, unsafe uploads and refresh-token replay.

The staging run is not production approval. It is evidence that the deployment and security controls work together.

## Part 7: Production deployment

Only proceed after the security gate is green and the release has been approved.

1. Confirm production OCI environment files are complete and permissions are `600`.
2. Confirm a recent PostgreSQL backup exists.
3. Confirm OCI firewall rules expose only the reverse proxy/application ports and SSH.
4. Merge the reviewed pull request into `main`, or use **Actions → Build and deploy ARM64 native image → Run workflow**.
5. GitHub runs the reusable security workflow first.
6. The production environment pauses for required reviewer approval.
7. After approval, GitHub compiles the ARM64 native image, pushes it to GHCR, logs into OCI, runs migrations, starts the backend and verifies all services.
8. Check the workflow's final verification step before announcing the release.

The deployment uses an immutable image reference tied to the Git commit. It does not deploy an unreviewed `latest` image.

## Part 8: Verify after deployment

On the OCI host:

```bash
cd /opt/school-mgt-system
docker compose --env-file .env.deploy \
  --env-file .env.database \
  --env-file .env.runtime \
  --env-file .env.monitoring \
  -f docker-compose.yml ps

curl --fail http://127.0.0.1:9090/actuator/health
docker logs --tail=100 school-mgt-backend
```

The GitHub workflow also verifies PostgreSQL databases and migrations, Redis authentication, ClamAV, Prometheus, Grafana, Node Exporter, backend health and persistent storage.

## Part 9: Backups

Run the supplied backup script:

```bash
cd /opt/school-mgt-system
./backup-postgres.sh
ls -lh backups/
```

Copy encrypted backups to storage outside the server. Test a restore into an isolated database regularly. A backup that has never been restored is not proven reliable.

## Part 10: Rollback

If the new release is unhealthy and the previous image is known good:

```bash
cd /opt/school-mgt-system
./rollback.sh
```

Then verify:

```bash
curl --fail http://127.0.0.1:9090/actuator/health
docker inspect --format '{{.Config.Image}}' school-mgt-backend
```

Database migrations are forward-only. Rolling back the application image does not undo a migration. If a migration is incompatible, stop and use a reviewed forward-fix migration; do not delete database data or manually edit Flyway history.

## Common problems

### “NVD_API_KEY is required”

Add `NVD_API_KEY` under **Repository Settings → Secrets and variables → Actions → Secrets**. Do not add it to the YAML file.

### “STAGING_URL is required”

Add `STAGING_URL` as a secret in the `staging-security` environment. It must point to an isolated staging system.

### “OCI_SSH_PRIVATE_KEY” or host-key errors

Verify the private key matches the public key in the OCI deployment user's `~/.ssh/authorized_keys`, and regenerate `OCI_KNOWN_HOSTS` from a trusted machine after checking the server fingerprint.

### “Database volume already exists”

This is a safety stop. Back up the database, inspect the existing installation, then deliberately rerun host preparation with `ALLOW_EXISTING_DATABASE_VOLUME=1`.

### Backend does not become healthy

Check:

```bash
docker logs school-mgt-backend
docker logs school-mgt-database
docker logs school-mgt-redis
docker logs school-mgt-clamav
```

Check that the environment-file names and passwords match, that migrations completed, and that the OCI host has enough memory and disk space.

### Never make these shortcuts

- Do not deploy directly from a laptop with `docker compose up`.
- Do not expose PostgreSQL, Redis, ClamAV, Prometheus, Grafana or Node Exporter publicly.
- Do not commit `.env.*` files.
- Do not use the development JWT secret in production.
- Do not use `latest` as a rollback reference.
- Do not bypass the security gate or production approval.
- Do not run destructive ZAP scans against production.

## Release checklist

- [ ] Security workflow passed completely.
- [ ] No unresolved Critical or High findings.
- [ ] Staging authorization and tenant-isolation tests passed.
- [ ] Production environment approval configured.
- [ ] OCI host is ARM64 Ubuntu with Docker Compose.
- [ ] Five OCI environment files exist, are correct and have mode `600`.
- [ ] Database backup completed and restore process is known.
- [ ] Firewall and reverse proxy expose only intended ports.
- [ ] Deployment image is tied to the reviewed commit.
- [ ] Post-deployment health checks passed.
- [ ] Monitoring and alerting are working.
