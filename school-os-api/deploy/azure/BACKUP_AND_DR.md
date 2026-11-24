# School OS Azure staging — backup and disaster recovery

This document is the authoritative design and runbook for the backup layer under
`school-os-api/deploy/azure/`. It is a **reviewable implementation**, not a claim
that staging or production recovery has been demonstrated. Nothing here has been
installed on Azure, and no Azure resources were created.

## 1. Architecture and data flow

Four independent recovery layers are implemented or specified:

1. **Continuous physical/WAL layer (pgBackRest → Azure Blob).**
   PostgreSQL `archive_mode=on` invokes the pinned pgBackRest binary for every
   WAL segment and `archive_timeout=60` forces a segment switch at most every
   60 seconds. pgBackRest stores a continuous WAL archive plus time-based full
   backups and differential backups in an **independent** Azure Blob container,
   with client-side AES-256-CBC encryption and managed-identity authentication.
   This is the cluster-level point-in-time recovery (PITR) path.
2. **Independent daily logical backups.**
   `backup-postgres.sh` runs `pg_dump --format=custom` for `school_db` and
   `school_admin_db` plus `pg_dumpall --globals-only`. Each artifact is verified
   (`pg_restore --list`, role checks), checksummed, GPG-encrypted, and uploaded
   to a separate Blob container. Two separate `pg_dump` runs are **not** one
   atomic cross-database snapshot; pgBackRest provides the cluster-consistent
   path.
3. **Durable uploads and recovery-critical configuration.**
   `backup-files.sh` briefly stops the backend, takes a consistent tar of the
   `/app/storage` volume (assets + support attachments + tenant archives when
   configured) and a tar of Compose/PostgreSQL-init/monitoring/env files, then
   restarts the backend. Everything is tarred with numeric owner/permissions and
   encrypted before upload. Plaintext env files are never placed in a cloud or
   offline archive without encryption.
4. **Offline and cloud copies.**
   Verified encrypted sets are uploaded with managed identity. An administrator
   rotates two encrypted external drives weekly using `backup-offline.sh`;
   sets are downloaded from cloud, re-verified, copied to a drive, re-verified
   on the drive, recorded, unmounted and stored separately.

A single root-owned lock (`/run/school-os-deploy.lock`) is shared by deployment,
rollback and all backup jobs, so no filesystem-mutating backup can interleave
with a deployment. `backup-upload.sh` skips re-acquiring it (`BACKUP_SKIP_LOCK=1`)
when called by a parent backup script, avoiding self-deadlock. The deployment
wrapper/sudoers architecture is unchanged. WAL freshness is derived from actual
`pg_stat_archiver` state by `backup-wal-status.sh`, not from a successful check.

### pgBackRest runtime permissions (verified from pinned image source)

The pinned `woblerr/pgbackrest:2.60.1` image is built from upstream pgBackRest
release tarballs. Its Dockerfile sets `BACKREST_USER=pgbackrest`,
`BACKREST_UID=2001`, `BACKREST_GROUP=pgbackrest`, `BACKREST_GID=2001`, and installs
`/entrypoint.sh` as the image entrypoint. The entrypoint, when started as root,
uses `groupmod`/`usermod` to apply `BACKREST_GID`/`BACKREST_UID`, re-owns its own
runtime directories, then `exec gosu ${BACKREST_USER} "$@"`. Therefore the
overlay must **not** override the entrypoint; doing so would leave the sidecar
running as root and skip UID/GID application. The overlay now only overrides the
command (a sleep loop) and keeps `/entrypoint.sh`.

The official `postgres:18-alpine3.23` image creates `postgres` with UID/GID 70,
sets `PGDATA=/var/lib/postgresql/18/docker`, and declares the volume at
`/var/lib/postgresql`. The `empuci` deployment overlay sets `BACKREST_UID=70`
and `BACKREST_GID=70`, so the pgBackRest process must run as 70:70, matching
PGDATA ownership. `configure-wal-archive.sh` proves this at runtime:

1. PGDATA is exactly `/var/lib/postgresql/18/docker` and stat is `70:70 700`.
   PGDATA is never made world-readable.
2. The sidecar's image entrypoint is `/entrypoint.sh`.
3. Effective sidecar `id -u`/`id -g` equals the PostgreSQL `postgres` UID/GID.
4. The sidecar can read PGDATA/PG_VERSION.
5. The extracted pgBackRest binary executes with `LD_LIBRARY_PATH=/opt/pgbackrest/lib`
   inside the PostgreSQL container and all `ldd` dependencies resolve.
6. Both containers see the same host spool directory with matching `70:70 700`
   ownership/mode; a marker written by pgBackRest is read back by PostgreSQL.

No real container test has been run locally (Docker is unavailable here); these
are implemented as runtime preflight checks plus a dedicated simulated test.

## 2. Data inventory and classification

| Store | Location | Classification | Backup treatment |
| --- | --- | --- | --- |
| `school_db` | volume `school-mgt-database-data`, PGDATA `/var/lib/postgresql/18/docker` | **Critical business data** | pgBackRest PITR + daily logical dump |
| `school_admin_db` | same volume | **Critical business data** | pgBackRest PITR + daily logical dump |
| PostgreSQL globals/roles | same volume | **Critical configuration** | `pg_dumpall --globals-only` + pgBackRest PITR |
| `/app/storage` (`school-mgt-backend-data`) | assets, support attachments, tenant archives | **Critical business data** | quiesced consistent tar, encrypted |
| `.env.*`, Compose, `postgres-init/`, monitoring provisioning | host `/opt/school-os` | **Configuration/secrets** | encrypted config tar; secrets encrypted at rest |
| Redis (`school-mgt-redis-data`) | AOF with rate-limit counters only | **Rebuildable** | no raw backup; resets in-flight rate limits |
| ClamAV (`school-mgt-clamav-data`) | signature databases | **Rebuildable** | no backup; re-download on first start |
| Prometheus (`school-mgt-prometheus-data`) | 15-day TSDB | **Disposable monitoring history** | config backed up, metrics not prioritized |
| Grafana (`school-mgt-grafana-data`) | users, UI dashboards, alert drift | **Recoverable app state** | configuration provisioned from repo; UI state should be backed up if relied upon (see risk) |
| node-exporter | read-only host mount | **No persistent state** | none |

**Ambiguities that must be verified on the host:**
- `DB_ADMIN_USERNAME` is not created by `postgres-init/10-provision-roles.sh`; it
  must equal `POSTGRES_USER` or be pre-created manually.
- RESOLVED: `APP_DELETION_ARCHIVE_DIRECTORY` is now set both in Compose and in
  `.env.runtime.example` to `/app/storage/tenant-archives`, inside the persistent
  backend volume. `backup-files.sh` fails if the configured path resolves outside
  `/app/storage`; the entire volume (including tenant archives) is backed up and
  restored by `backup-restore-files.sh`.
- Grafana provisioned dashboards are `editable: true`; UI edits stored in the
  Grafana volume can diverge from the repo. Design decision: the version-controlled
  provisioning files are authoritative for dashboards and datasources; UI-created
  edits are **not** treated as authoritative and are not backed up. The Grafana
  volume can be rebuilt from provisioning plus `.env.monitoring`. If an operator
  relies on UI-created alerts/users, include that volume in a separate
  configuration snapshot before declaring it rebuildable. Redis (rate-limit
  counters), ClamAV signatures and Prometheus 15-day TSDB remain rebuildable /
  disposable as classified above.

## 3. Implemented scripts and configuration

| File | Purpose |
| --- | --- |
| `backup-lib.sh` | Safe env parsing (data only), locking, checksums, manifest, atomic publish, GPG encrypt/decrypt. |
| `backup.env.example` | Non-secret backup configuration template. |
| `.env.backup-secrets.example` | Template for the root-only pgBackRest cipher pass. |
| `backup-configure.sh` | Generates root-controlled pgBackRest config from env files. |
| `backup-extract-bin.sh` | Extracts pgBackRest binary/libs from the pinned image for `archive_command`. |
| `configure-wal-archive.sh` | Enables `archive_mode`, `archive_timeout`, `archive_command`; restarts PostgreSQL; runs `stanza-create` and `check`. |
| `backup-physical.sh` | `full` or `incr` pgBackRest backup with pre/post `check`. |
| `backup-postgres.sh` | Independent logical backups of both databases + globals. |
| `backup-files.sh` | Quiesced uploads/config snapshot. |
| `backup-upload.sh` | Managed-identity upload with download+SHA-256 verification. |
| `backup-verify.sh` | Manifest, checksum, GPG structure and optional decryption verification. |
| `backup-status.sh` | Timestamped backup status and freshness alerts. |
| `backup-monitor.sh` | Non-secret health probe; optional pgBackRest check. |
| `backup-restore.sh` | Isolated logical restore with production guards. |
| `backup-pitr.sh` | Isolated pgBackRest PITR with production guards. |
| `backup-offline.sh` | Administrator-operated offline drive copy/verify/eject. |
| `docker-compose.backup.yml` | Optional overlay adding the pgBackRest sidecar and mounts; base Compose untouched. |

### Pinned images and provenance

- pgBackRest sidecar:
  `woblerr/pgbackrest:2.60.1@sha256:3c403d2d866a4cce60d6defed0cd8296bd15012aae3f3c2f463bef5f48be0f14`.
  Verified from Docker Hub v2 API
  (`https://hub.docker.com/v2/repositories/woblerr/pgbackrest/tags/2.60.1`,
  retrieved 2026-11-24). The OCI image index includes `linux/arm64` (digest
  `sha256:e9c3367995436cf8f6c289795058a58f1b87ce791f7c9ee4e4e94d04187d0b80`).
  Publisher `woblerr` is a community maintainer, not the pgBackRest project;
  review before production use.
- Utility tar image:
  `alpine@sha256:f59abe656b692d901e184be3445e084786602108599d2a51d229c0f5a48c71bf`.
  Docker Hub v2 API for `library:alpine` tag `3`, retrieved 2026-11-24; OCI index
  includes linux/arm64. `backup-postgres.sh` no longer uses any mutable utility tag;
  `backup-postgres.sh` uses no Alpine image at all.
- `backup-postgres.sh` uses `pg_dump`/`pg_restore` inside the existing pinned
  application database image; no unverified third-party image is introduced.

## 4. Azure resources and least-privilege provisioning (administrator action)

No resources were provisioned here. An administrator must:

1. Create a dedicated **Azure Blob Storage account** (`Standard_LRS` or ZRS,
   no hierarchical namespace/ADLS Gen2 — pgBackRest `expire` breaks with HNS)
   and **two private containers**: one for pgBackRest, one for logical/file sets.
2. Enable **soft delete** and blob **versioning**. Consider time-based retention
   or immutability only after understanding that an WORM lock that prevents
   deletion conflicts with pgBackRest `expire` and Azure lifecycle cleanup.
   Locking an immutability policy is effectively irreversible; do not do it
   without a separate approval and test.
3. Create a **system-assigned managed identity** on the staging VM (or one
   explicitly selected user-assigned identity; pgBackRest `auto` cannot select
   among multiple identities). Grant the identity only:
   - `Storage Blob Data Contributor` on the two containers.
   - No GHCR, VM contributor, database or application role.
   Command shape:
   `az role assignment create --role "Storage Blob Data Contributor" --assignee <principal-id> --scope /subscriptions/<sub>/resourceGroups/<rg>/providers/Microsoft.Storage/storageAccounts/<account>/containers/<container>`.
4. Install Azure CLI on the host (or document a pinned CLI container) so
   `az login --identity` and `az storage blob upload --auth-mode login` work.
   No storage account keys or SAS tokens are placed in application config.
5. Populate `/opt/school-os/.env.backup` from `backup.env.example` and
   `/opt/school-os/.env.backup-secrets` from its template (`chmod 0600`,
   `root:root`). Generate the cipher pass with `openssl rand -base64 48`.
6. Provision a GPG **recipient public key** for backup encryption on the host;
   keep the private recovery key offline, separately from the drives.

### Retention proposal (not applied in Azure)

- pgBackRest: `repo1-retention-full-type=time`, full retention 84 days
  (covers 12 weekly fulls), differential retention 14, WAL retained for all
  retained backups. Do **not** set a short `repo1-retention-archive` that would
  expire WAL needed by retained base backups.
- Blob lifecycle (logical/file sets): daily 14 days, weekly 8 weeks, monthly
  12 months — administrator applies after cost review.
- `expire-auto=y` means successful backups trigger pgBackRest expiry; ensure
  Azure lifecycle never removes objects pgBackRest still needs.

### Administrator checklist for the two Blob containers

1. **pgBackRest container** (`PGBACKREST_REPO_AZURE_CONTAINER`): no Azure
   lifecycle deletion rule. pgBackRest `expire` alone manages retention. Soft
   delete and versioning may be enabled as recovery safety nets, but any
   time-based retention must be tested against pgBackRest's own expiration so
   WAL required by retained base backups is never deleted. Hierarchical
   namespace MUST be off.
2. **Logical/file container** (`BACKUP_AZURE_CONTAINER`): separate lifecycle
   rule is acceptable (proposal: daily 14 days, weekly 8 weeks, monthly 12
   months). Verify soft-delete/versioning through a controlled delete/restore
   test.
3. Do not lock a WORM/immutability policy on either container until a separate
   compatibility test proves pgBackRest `expire` and lifecycle cleanup still
   work. Locking is effectively irreversible.
4. `backup-status.sh` and `backup-wal-status.sh` expose non-secret timestamps
   only; feed urgent alerts for WAL failure/staleness/backlog, missed logical or
   files backups, checksum/encryption failures and upload failures.

### pgBackRest image provenance risk

`woblerr/pgbackrest` is a community-maintained Docker Hub repository, not an
official pgBackRest project image. The pgBackRest project publishes test/doc
images but no production runtime image. Verified 2026-11-24:

- Publisher/user: `woblerr`; repository registered 2021-03-09, status active,
  `pull_count` 159623, `star_count` 6; last updated 2026-11-19.
- Source repository: `https://github.com/woblerr/docker-pgbackrest` with GitHub
  Actions build badge; releases show active pgBackRest version additions.
- Build provenance: since pgBackRest 2.59.0 the Ubuntu Dockerfile builds from
  the upstream release distribution tarball (`pgbackrest/pgbackrest` GitHub
  releases), based on `ubuntu:24.04`; earlier versions used source archives.
  `2.60.1` continues that model (the Docker Hub README text still lists 2.59.1
  as latest and is stale; the API tag itself was pushed 2026-11-19).
- Security history: the GitHub repository has no SECURITY.md and no published
  security advisories; no CVE audit was possible locally.
- ARM64: the pinned OCI index explicitly includes `linux/arm64`.
- Alternatives: no official production pgBackRest runtime image was found. If
  the community publisher is not accepted, the safe alternative is a locally
  built image from the upstream pgBackRest source with a newly verified digest.

Risk acceptance: the image is pinned to a verified immutable digest, built from
upstream source, actively maintained and ARM64-compatible. It remains a
third-party runtime dependency and must be reviewed by the administrator before
staging installation. No unverified digest or mutable tag is used.

## 5. Backup schedules

All schedules are administrator-managed (cron/systemd timer); no workflow or
Azure automation is created here. Suggested staging schedule:

| Time (UTC) | Command | Purpose |
| --- | --- | --- |
| `*/5 * * * *` | `backup-monitor.sh` | Freshness/alert probe |
| `05 0 * * *` | `backup-physical.sh incr` | Daily incremental physical backup |
| `05 3 * * 0` | `backup-physical.sh full` | Weekly full physical backup |
| `30 1 * * *` | `backup-postgres.sh` | Daily logical DB backups + upload |
| `30 2 * * *` | `backup-files.sh --quiesce` | Daily uploads/config snapshot (brief backend stop) |
| weekly, admin | `backup-offline.sh ...` | Offline drive rotation |
| monthly, admin | restore drill (section 7) | Measured RPO/RTO |

**RPO caveat:** continuous WAL archiving plus `archive_timeout=60` targets a
five-minute RPO, but the real RPO depends on WAL volume, archive latency,
`archive_push_queue_max`, network failures and monitoring response. It is
**not proven** until measured in a drill. `backup-monitor.sh` must alert if the
last successful WAL archive is older than `BACKUP_MAX_WAL_AGE_MINUTES`.

## 6. Encryption and key handling

- pgBackRest repository: `repo1-cipher-type=aes-256-cbc`, passphrase injected as
  `PGBACKREST_REPO1_CIPHER_PASS` from the root-only secrets env file; it cannot
  be changed after stanza creation.
- Finished logical/file archives: GPG public-key encryption to
  `BACKUP_GPG_RECIPIENT`. The private key is never stored on the VM.
- Offline drives: use **VeraCrypt** for a cross-platform encrypted volume
  (Windows/Linux/macOS) or **LUKS2** if all recovery hosts are Linux. VeraCrypt
  is simpler for cross-platform administrators but adds a proprietary container
  format; LUKS2 is native Linux, well-audited and easier to script, but not
  natively readable on Windows. Keep recovery keys/passphrases in a separate
  secret store from the drives.
- No plaintext `.env.*` file is uploaded or copied to an offline drive; the
  config tar is encrypted first.

### Administrator manual drive procedure

The script never formats, repartitions, erases or automatically mounts a device.
The administrator must:

1. Identify the correct physical drive on the VM (`lsblk -o NAME,SIZE,TYPE,MOUNTPOINT,FSTYPE`)
   and confirm by size/label that it is one of the two rotation drives.
2. Create/mount an encrypted VeraCrypt or LUKS2 volume manually at
   `BACKUP_OFFLINE_MOUNT_POINT` and unlock it manually.
3. Run `backup-offline.sh copy <backup-id>`. It downloads the completed verified
   set from Azure, verifies manifest/SHA-256, verifies the mounted filesystem is
   a real non-root block device with a supported filesystem and sufficient free
   space, copies the set, verifies it again on the drive, records the set/drive
   identifiers, then the administrator runs `backup-offline.sh eject`.
4. Physically disconnect the drive and store it separately from the server and
   from the other rotation drive. Recovery keys/passphrases stay in a separate
   secret store, never on the VM or on the same drive as the backups.

## 7. Recovery target identification

Recovery never relies on blacklisting production names. All recovery targets
must be created deliberately and carry labels:

- Name convention: Docker volumes/containers start with `so-recovery-`.
- Database target names start with `so_recovery_`.
- Config directories must be named `so-recovery-<name>` and must not be under
  `/opt/school-os`.
- Required Docker labels:
  - `com.empuci.school-os.recovery=true`
  - `com.empuci.school-os.recovery.role=<pitr|logical-db|files>`
  - `com.empuci.school-os.recovery.created-by=backup-dr`

The scripts validate these labels, refuse existing unlabelled targets, refuse
live application volumes, and verify the target's real mount configuration before
writing. Recovery volumes/containers are never silently created by the scripts;
an administrator must provision them explicitly.

Example volume creation (run by administrator on the staging host):

```
docker volume create \
  --label com.empuci.school-os.recovery=true \
  --label com.empuci.school-os.recovery.role=pitr \
  --label com.empuci.school-os.recovery.created-by=backup-dr \
  so-recovery-pitr-01
```

## 8. Restore runbooks and verification

Always restore into an **isolated, labelled** recovery target. Never point these
scripts at production names.

1. **Logical databases and globals:** `backup-restore.sh --set <set>
   --gpg-home <keyring> --target-container <isolated-pg> --source-db all
   --target-suffix _restore`. It verifies the encrypted-only set, decrypts to a
   protected temp directory, verifies every plaintext checksum and dump format,
   restores globals first (skipping the target bootstrap superuser), then both
   databases into `school_db_restore` and `school_admin_db_restore`.
2. **PITR:** `backup-pitr.sh --target-volume <isolated-volume> --target-time
   '2026-11-24 03:00:00+00'`. It refuses the production volume. Start a
   disposable PostgreSQL container on that volume; pgBackRest writes
   `restore_command` into `postgresql.auto.conf` and creates `recovery.signal`.
3. **Uploads/config:** `backup-restore-files.sh --set <set> --gpg-home <keyring>
   --target-volume <isolated-volume> --target-config-dir <isolated-dir>`. It
   verifies manifest/checksums, decrypts to protected storage, rejects absolute
   paths, `..` traversal, symlinks and special files, then extracts uploads into
   an isolated volume and config into an isolated directory with numeric
   ownership preserved.
4. **VM loss:** provision a new ARM64 VM, restore config, databases (PITR then
   logical cross-check), uploads, then deploy the pinned image via the existing
   wrapper workflow.
5. **Cloud object corruption/deletion:** use soft-delete/versioned objects and
   `--repo-target-time`; restore from an offline drive if cloud copies are
   unusable.
6. **Compromised deploy/app credentials:** rotate credentials, restore from a
   verified backup taken before compromise, and re-verify tenant isolation.
7. **Offline-drive-only recovery:** mount the drive read-only, verify with
   `backup-verify.sh`, decrypt with separately stored recovery keys, restore.

**Validation queries/checks after restore:**

```sql
SELECT datname FROM pg_database WHERE datname IN ('school_db','school_admin_db');
SELECT count(*) FROM information_schema.tables WHERE table_schema='public';
SELECT rolname FROM pg_roles WHERE rolname IN
  ('<admin>','<migration>','<runtime>');
SELECT has_schema_privilege('<runtime>','public','USAGE');
```

Also verify: expected Flyway migration rows, readable application data,
uploaded documents present with matching manifest checksums, backend health
endpoint, login for a known school, and tenant isolation (a user from school A
cannot read school B records).

### Monthly restoration drill record template

| Field | Value |
| --- | --- |
| Drill ID / date / operator | |
| Backup set ID and target time | |
| Restore target (isolated host/container) | |
| Restore start / end UTC | |
| Measured RPO (data loss window) | |
| Measured RTO (elapsed) | |
| Validation queries passed | |
| Tenant isolation check passed | |
| Problems / corrective actions | |

The four-hour RTO is an objective, **not** a demonstrated result until a timed
end-to-end drill completes.

## 9. Monitoring and alerts

`backup-wal-status.sh` reads real `pg_stat_archiver` state and records:
`last_archived_wal` and `last_archived_time` (only the last WAL that actually
reached the archive), `last_failed_wal`/`last_failed_time` and `failed_count`
(the last reported failure), and `ready_backlog` (unarchived `.ready` segments).
PostgreSQL does not expose a dedicated last-attempt field; `last_attempt_wal` is
**inferred** from whichever of the success/failure timestamps is newer and is
labelled as inferred in the output. It is never populated with `last_archived_wal`
when a later failure exists.
`backup-status.sh check` reports physical/logical/upload timestamps.
`backup-monitor.sh` runs both and can additionally run `pgbackrest check`.

A successful `pgbackrest check` is explicitly NOT proof of recent WAL delivery;
it forces a WAL switch and verifies archive_command at that moment. The monitor
alerts at `BACKUP_WAL_ALERT_MINUTES` (default 4) and fails at
`BACKUP_MAX_WAL_AGE_MINUTES` (default 5), before the five-minute RPO is breached.
It also fails on no archive ever, failed archive, backlog or unavailable source.
Alerts contain only timestamps/status, never school data or secrets.

## 10. Resource and cost considerations

The staging VM has 2 vCPUs / 4 GiB RAM; the pgBackRest sidecar is capped at
256 MiB (128 MiB reservation) and ClamAV memory is untouched (`4g`/`3g`).
`backup-files.sh` stops the backend briefly, so it must not overlap with
deployment. Cost cannot be estimated without measured database size, daily WAL
volume and upload transfer; measure these on staging before choosing Blob tier,
redundancy and lifecycle rules. Avoid duplicate copies beyond the required
three locations (cloud, local verified, offline).

## 11. Host-only and Azure-only verification still required

- `visudo`, wrapper and Docker socket behaviour (unchanged deployment layer).
- Real PostgreSQL 18 PGDATA/WAL values, archive_command execution, and the
  pgBackRest sidecar's effective UID/GID and spool access (run
  `test-pgbackrest-permissions.sh --real` in a maintenance window).
- Real pgBackRest `stanza-create`, `check`, full/incremental backups and PITR.
- Real Azure managed identity, RBAC, Blob upload/download and lifecycle rules.
- Real GPG recipient keyring and offline-drive encryption/decryption.
- Timed restore drill for RPO/RTO, including tenant isolation.

## 12. Verification layers and assessment

The following layers are explicitly distinguished. Passing an earlier layer does
not claim a later one:

1. **Local logical restore tests (real local PostgreSQL 18):** `test-backup-restore.sh`
   restores both databases and global roles from an encrypted-only set into a
   disposable local cluster.
2. **PostgreSQL archive-command handoff tests (real local PostgreSQL, stubbed
   pgBackRest command):** `test-wal-archive.sh` and `test-pg-stat-archiver.sh`
   prove PostgreSQL can invoke an archive command and record real
   `pg_stat_archiver` state (success, failure, recovery, stale and unavailable).
3. **Mocked safety tests (no real Docker, Azure or devices):**
   `test-pgbackrest-permissions.sh` (simulated identity/permission preflight),
   `test-recovery-targets.sh` (naming, labels, live-volume and mount refusal),
   `test-offline-drive.sh` (mounted block device, root-FS refusal, free space),
   `test-backup-wal-status.sh` (WAL status semantics). The `--real` mode of
   `test-pgbackrest-permissions.sh` is for the administrator on the staging host
   and applies real archive settings plus a PostgreSQL restart.
4. **Real pgBackRest repository backup/restore/PITR:** NOT PERFORMED. Requires the
   pinned binary, Azure Blob repository and an isolated PostgreSQL 18 target.
5. **Real Azure managed-identity and Blob Storage tests:** NOT PERFORMED.
6. **Full isolated disaster-recovery rehearsal with measured RPO/RTO:** NOT
   PERFORMED.

- **Locally validated:** yes - syntax, static security checks, env parsing,
  lock, manifest/checksum, GPG round-trip, mocked encryption/upload, mocked
  identity/permission checks, local logical restore, local archive handoff.
- **Ready for staging installation:** only after administrator provisioning in
  section 4 and a controlled review.
- **Ready for staging restore rehearsal:** not yet; requires real backups.
- **Ready for production data:** no. Physical PITR is not claimed operational
  until a real pgBackRest full backup, WAL upload, retrieval and isolated restore
  have all succeeded.
