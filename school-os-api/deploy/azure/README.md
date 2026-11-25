# Azure staging deployment (School OS)

This directory adapts the existing OCI deployment stack for the Azure staging VM. It preserves the immutable GHCR image strategy, Compose services, Flyway migration flow, health checks, monitoring, backups and rollback behavior. The OCI directory is intentionally left unchanged.

## Confirmed target

- VM: Ubuntu Server 24.04 LTS ARM64, hostname `school-os-staging-01`
- Preserved service hostname: `empuci-staging.duckdns.org`
- Deployment directory: `/opt/school-os`
- Human administrator: `empuci`
- Restricted CI account: `deploy` (system account, no Docker group, no general sudo)
- Image: `ghcr.io/elusiee/school-os@sha256:<64 lowercase hex>`
- GHCR package: private
- Root already has working, private GHCR pull credentials; this configuration does not add another remote login.
- HTTPS remains required. The repository does not define the TLS terminator; that remains an infrastructure decision.

## Backup and disaster recovery

A dedicated backup layer is documented in [`BACKUP_AND_DR.md`](BACKUP_AND_DR.md). It adds pgBackRest WAL/PITR backups to independent Azure Blob storage, independent daily logical database backups, quiesced uploads/configuration snapshots, encrypted off-server upload, administrator-operated offline drives, restore runbooks and monitoring. It uses the separate `docker-compose.backup.yml` overlay and backup-specific env files (`.env.backup`, `.env.backup-secrets`); the base deployment stack, wrapper, sudoers rule and ClamAV settings are unchanged. Nothing in this layer has been installed or tested on the Azure host. Local logical restores and PostgreSQL archive-command handoff are tested; real pgBackRest repository backup/PITR, Azure Blob access and the full DR rehearsal are **not** claimed as working.

## Security architecture

GitHub Actions connects only as `deploy`. That account cannot run Docker, read root's Docker config, edit Compose files or read environment files. It has one sudo privilege:

```
sudo -n /usr/local/sbin/school-os-deploy <pinned-image-ref>
```

`/usr/local/sbin/school-os-deploy` is root-owned (`root:root`, `0750`) and accepts exactly one argument. It validates:

```
^ghcr\.io/elusiee/school-os@sha256:[0-9a-f]{64}$
```

It then verifies host invariants before doing anything else:

- `/`, `/opt`, `/run`, `/opt/school-os`, `/usr/local/sbin`, the wrapper itself, `deploy.sh`, `docker-compose.yml` and all required `.env.*` files must be regular files or directories, root-owned, not symlinks, and never world-writable. Group access is permitted only where the `empuci` administrator needs it, and only when `deploy` is verified not to be in that group.
- **Supplementary-group isolation:** for every protected path the wrapper checks the path's owning GID against `id -G deploy` and rejects the path if `deploy` is in that group. The wrapper also rejects `deploy` membership in `docker`, `root`, `sudo` and `empuci` outright. `azure-host-setup.sh` removes `deploy` from those groups and from every group found owning anything under `/opt/school-os` (except `deploy`'s own primary group). `prepare-host.sh` re-checks the account and group configuration on every run.
- **Complete Compose-input coverage:** the wrapper enumerates `monitoring/` and `postgres-init/` into a regular temporary file so a failed `find` cannot be hidden. It detects symlinks and unexpected file types, checks ownership/permissions/ACLs on every entry, verifies enumeration completed, and aborts on any failure or incompleteness. `docker-compose.yml`, every required `.env.*`, `.env` when present, the Docker socket and root's Docker config are checked too.
- **ACL validation:** `getfacl` is mandatory and inspection failures fail closed. Named ACL entries for `deploy` and for every name and numeric GID to which `deploy` belongs are checked, including `default:` entries on directories. Effective permissions are computed against the relevant ACL mask, so a mask-only grant cannot be missed. Group names are compared literally, never injected into a regular expression.
- **Docker access and credentials:** `/var/run/docker.sock` must exist as a real root-owned Unix socket with no world access and no ACL grant to `deploy`. `/root/.docker/config.json` must exist as a regular root-owned, root-only file. Its contents are never printed.
- **Symlink safety:** both setup scripts run a full-tree symlink preflight before any filesystem write, rejecting symlinks at `/opt/school-os`, in monitoring/postgres-init, and anywhere beneath the tree, and failing closed if the scan cannot complete. No `chown`/`chmod` follows a symlink.

After validation it clears the inherited environment and runs `/opt/school-os/deploy.sh` as root with only `APP_DIR` and `IMAGE_REF` set. The wrapper rejects extra arguments, script paths, Compose files, arbitrary repositories, mutable tags and shell metacharacters.

**Shebang requirement:** `deploy.sh` must begin with `#!/usr/bin/env bash` on line 1. Direct root execution relies on the kernel honouring the shebang; a leading blank line would cause `/bin/sh` (dash) to be used and the script would fail.

`deploy.sh` validates all required files, file types, ownership and the immutable image reference before creating Docker resources, and requires `docker info` to succeed. Environment files are parsed as data and never sourced. State and `IMAGE_REF` updates use temporary files in the target directory and atomic replacement; ownership and permission failures abort instead of being suppressed.

### Sudoers argument matching

Sudoers joins command-line arguments into a single string and shell-style `*` matches white space. The earlier rule `... school-os-deploy ghcr.io/elusiee/school-os@sha256:*` therefore also permitted extra arguments after the digest. `sudoers-deploy` restricts the arguments with this anchored POSIX extended regular expression:

```
^ghcr\.io/elusiee/school-os@sha256:[0-9a-f]{64}$
```

as used in the rule:

```
Cmnd_Alias SCHOOL_OS_DEPLOY = /usr/local/sbin/school-os-deploy ^ghcr\.io/elusiee/school-os@sha256:[0-9a-f]{64}$
```

Anchors are mandatory and no whitespace class is present, so extra arguments cannot match. This requires **sudo >= 1.9.10**, the first version supporting POSIX ERE for command arguments. `azure-host-setup.sh` checks `sudo -V`, validates the source with `visudo -cf` **before any installation**, stages the file root-owned `0440`, re-validates it, and installs it atomically. If any check fails, the temporary file is removed and no sudoers configuration is installed. Host-side `visudo -cf` and `sudo -l -U deploy` have **not** been run locally.

### Host setup and preparation

`azure-host-setup.sh` validates all required sources, both PostgreSQL initialization scripts (`00-create-databases.sh`, `10-provision-roles.sh`), the administrator account/group membership, the sudoers source, shell syntax of the deployment scripts, the sudo version, and the full-tree symlink preflight **before** account, permission or filesystem changes. It never overwrites existing environment files. Beszel configuration lives in `docker-compose.yml` and the host-only `.env.monitoring`; no monitoring configuration files are installed. It does **not** install the backup layer (see `BACKUP_AND_DR.md`); that is a separate administrator action.

`prepare-host.sh` validates the `deploy` and `empuci` accounts/groups, requires `docker info`, checks the existing `school-mgt-database-data` volume **before** creating directories, networks, volumes or environment files, and stops with exit 4 unless `ALLOW_EXISTING_DATABASE_VOLUME=1` is explicitly supplied. An existing database is **not** automatically safe. It creates the network and eight external volumes idempotently: database, backend, Redis, ClamAV, the two legacy Prometheus/Grafana volumes (rollback only), and the two Beszel volumes. It preserves environment-file content, requires those files to be regular files, and confirms all Compose configuration directories exist. It never starts application containers.

### Beszel / Tailscale startup ordering

`deploy.sh` now checks, before creating any Docker resource, that the Tailscale interface `tailscale0` exists, that its Linux interface flag bitmask (`/sys/class/net/tailscale0/flags`) has `IFF_UP` (bit `0x1`) set, and that it holds `100.113.111.23/32`; it also verifies that Compose still binds the Hub only to `100.113.111.23:8090`. A missing interface or address fails the deployment immediately with an actionable message. This matters because Docker resolves a host-IP port binding when the container **starts**: without the address the Hub container fails with `cannot assign requested address`. After a reboot, `restart: unless-stopped` retries the Hub, but it can restart-loop until Tailscale is up. The administrator must therefore ensure `tailscaled` starts before Docker recreates the Hub; host systemd ordering is deliberately not changed here. Do not change the binding to `0.0.0.0`.

### Docker socket proxy port 2375

A repository-wide check found no other Azure service or configuration using `127.0.0.1:2375`; the only references are the socket proxy binding and the agent's `DOCKER_HOST` in `docker-compose.yml`. Cockpit and Portainer are not managed in this repository, so their host configuration must be checked by the administrator before enabling the stack. The approved proxy architecture is unchanged.

### Unified lock model

One root-controlled lock file is used for both deployment and manual rollback: `/run/school-os-deploy.lock` (not the world-writable `/run/lock`). `flock -n` is taken by `deploy.sh` and `rollback.sh` at startup; the wrapper intentionally does not take it. Losers exit with rc 3. Backup jobs use the same `/run/school-os-deploy.lock`; parent backup scripts set `BACKUP_SKIP_LOCK=1` when calling `backup-upload.sh` so the lock is not acquired twice. `backup-files.sh` additionally stops the backend for a consistent snapshot and always attempts to restore its original state.

### Management health checks

`MANAGEMENT_HOST_PORT` and `MANAGEMENT_BIND_ADDRESS` are read from root-owned `.env.deploy` with a key-specific parser; environment files are never sourced. `MANAGEMENT_HOST_PORT` must be a plain decimal number; inline `#` comments are not interpreted and would be rejected as non-numeric. Wildcard bind addresses are normalised to `127.0.0.1` for the probe. `rollback.sh` uses the same logic, validates `HEALTH_POLLS` as an integer between 1 and 600, and uses the same Compose interpolation set (`.env.deploy`, `.env.database`, `.env.runtime`, `.env.monitoring`).

## Permissions and ownership

Installed by `azure-host-setup.sh` (paths under `/opt/school-os` unless noted):

| Path | Owner:group | Mode | Why |
| --- | --- | --- | --- |
| `/` , `/opt` | `root:root` | `0755` | no `deploy` write access to path components |
| `/opt/school-os` | `root:empuci` | `2750` | setgid shared admin dir; `deploy` cannot enter |
| `deploy.sh`, `rollback.sh`, `prepare-host.sh` | `root:empuci` | `0750` | executable by root/admin; backup scripts are installed separately |
| `docker-compose.yml`, `.env.admin.example` | `root:empuci` | `0640` | non-executable data files |
| `.env.database`, `.env.migration`, `.env.runtime`, `.env.deploy`, `.env.monitoring`, `.env.admin` | `root:empuci` | `0660` | administrator maintains; `deploy` has no access; content never overwritten |
| `postgres-init/` | `root:empuci` | `0755` | required by the postgres entrypoint |
| `postgres-init/*.sh` | `root:empuci` | `0644` | readable by the container's `postgres` user; no literal credentials |
| `backups/` | `root:empuci` | `2750` | `deploy` cannot list backups; created empty until the backup layer is installed |

Backup env files are installed separately and are `root:root 0600`:

| Path | Owner:group | Mode |
| --- | --- | --- |
| `.env.backup` | `root:root` | `0600` |
| `.env.backup-secrets` | `root:root` | `0600` |
| `monitoring/**` | `root:empuci` | `2750` dirs / `0640` files | admin-controlled; content preserved on re-run |
| `/usr/local/sbin/school-os-deploy` | `root:root` | `0750` | root-owned wrapper |
| `/etc/sudoers.d/99-school-os-deploy` | `root:root` | `0440` | validated before atomic installation |
| `/run/school-os-deploy.lock` | `root:root` | created `0640` | single deploy/rollback lock |
| `rollback-attempt` | `root:empuci` | `0640` | diagnostic rollback outcome, not a success marker |

## State and image references

- `current-image` — last successful image
- `previous-image` — image before the last successful deploy
- `last-migration` — image whose migrations last ran
- `.env.deploy` is authoritative for `IMAGE_REF`; `.env` is kept in sync for Compose defaults
- `rollback-attempt` records the last manual rollback outcome

There is no `.env.image` file.

## Deployment flow

1. Administrator runs `azure-host-setup.sh` as root on the Azure VM and reviews the sudoers audit output.
2. Administrator populates `/opt/school-os/.env.*` and runs `prepare-host.sh`.
3. CI builds the immutable image in the existing build job.
4. With separate, explicitly approved Azure workflow changes, CI would invoke only:

   ```bash
   sudo -n /usr/local/sbin/school-os-deploy \
     ghcr.io/elusiee/school-os@sha256:<64 lowercase hex>
   ```

5. The wrapper validates the argument and host invariants, then runs the root deployment script. `deploy.sh` takes the single shared lock for the whole operation.

No workflow was modified as part of this task.

## Rollback warning

Rolling back the container image does **not** reverse Flyway migrations or schema changes. Restore the previous image only when it is compatible with the current schema. If a schema change must be undone, restore the database from a backup as a separately approved, administrator-controlled operation.

Manual rollback (`rollback.sh`) captures and validates the currently running image before changing anything, applies and verifies the requested image, restores and re-verifies the original image if the rollback fails, and records outcomes without claiming success prematurely. State files are committed atomically with backups; on a failed write, earlier changes are restored where possible and the failure is reported. `deploy.sh`'s automatic failure handler disarms its `ERR` trap, preserves the original exit status, and writes state only after health and image identity pass.

## Utility images

The one-shot volume ownership command uses a verified immutable digest:

```
alpine@sha256:f59abe656b692d901e184be3445e084786602108599d2a51d229c0f5a48c71bf
```

Source: Docker Hub v2 API for `library:alpine` tag `3` (`https://hub.docker.com/v2/repositories/library/alpine/tags/3`), retrieved 2026-11-24. The response is an OCI image index (`application/vnd.oci.image.index.v1+json`, tag last pushed 2026-11-08) containing `linux/arm64` (variant `v8`, image digest `sha256:1829893486be257df5049ab3b7fc95afbd0fc09d89803cbc580bda1ba5386b29`), so the pinned index is ARM64-compatible. The ownership command no longer suppresses failures.

`backup-postgres.sh` no longer uses a mutable utility image or sources `.env.database`. The complete backup layer is documented in [`BACKUP_AND_DR.md`](BACKUP_AND_DR.md).

## Validation status

### Performed locally (no Azure connection, deployment, commit or push)

- `bash -n` on every shell script, including `postgres-init/*.sh`.
- Sudoers argument-regex acceptance/rejection via POSIX ERE tooling (not `visudo -cf`).
- Image-reference acceptance/rejection for wrapper, deploy and rollback.
- YAML parse of `docker-compose.yml` and env-reference checks; ClamAV `mem_limit: 4g` / `mem_reservation: 3g` unchanged.
- Static checks for source validation order, sudoers pre-install validation, required postgres scripts, existing-volume safeguard, ACL/group/symlink logic, atomic state updates and lock ownership.
- Mocked rollback success/failure/restoration, lock contention, ACL/group isolation, symlink rejection and incomplete-enumeration tests.
- Backup-specific local tests: env parser malicious/malformed values, lock and partial-file handling, manifest/checksum verification, mocked GPG round-trip, mocked upload failure/retry, retention-safety and production-restore guards. See `BACKUP_AND_DR.md`.
- `git diff --check`.

### Still requires the actual Ubuntu 24.04 ARM64 host

- `visudo -cf` on the installed file and `sudo -l -U deploy` for real argument matching.
- Real POSIX ACL behaviour and `getfacl` output, including masks and default ACLs.
- Real `find -P`, `flock`, Docker daemon/socket permissions, volume/network behaviour.
- Real deployment, health checks, Flyway migration, bootstrap and rollback.

## Unresolved decisions requiring approval

- Adding an Azure staging job/step to GitHub Actions and associated secrets/variables (forbidden here).
- HTTPS termination for `empuci-staging.duckdns.org`.
- Confirmation that `empuci` exists with the intended group on the VM.
- CI SSH authentication as `deploy`.
- Backup retention/off-site policy; see `BACKUP_AND_DR.md` for the proposed schedule and Azure lifecycle settings.
- Existing Docker volume/network names; Beszel Hub is bound only to the Tailscale address `100.113.111.23:8090`. Old Prometheus/Grafana volumes remain for rollback.
- Production remains on OCI.
- Outcome of the sudoers grant audit on the real host.
- Backup-specific Azure resources, managed identity, GPG recovery keys and offline drives (see `BACKUP_AND_DR.md`).
- Timed staging restore drill before any RPO/RTO claim.
