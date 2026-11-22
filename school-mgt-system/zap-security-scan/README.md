# ZAP security scan

A self-contained OWASP ZAP runner for this project. It is designed to be run
from the project root and to be safe by default:

- **GET-only by default.** The generated plan sends `GET` requests and lets
  ZAP's passive scanner inspect the responses. No request bodies, no
  `POST`/`PUT`/`PATCH`/`DELETE`, no fuzzing. Write methods require the explicit
  `--include-writes` switch; `--mode active`/`--mode full` do **not** enable them.
- **Allow-listed target.** Every URL is built from `baseUrl` in the config; the
  script refuses a non-HTTP(S) base URL.
- **Real identities, no guessing.** `discover` reads the two SQL backups to find
  organizations, slugs, branches, users, roles and platform admins. Passwords in
  the backups are one-way hashes and are never read, printed or exported.
- **Bounded request rate.** Requests are sent in batches with a delay so the
  application's own rate limiter (100 requests / 60 s per IP by default) is not
  tripped.
- **Secrets stay out of reports.** Temporary automation plans are deleted after
  the run, and generated logs/reports are scrubbed for JWTs, `Authorization`
  headers and passwords before they are kept.
- **No accidental data mutation.** Mutation keywords (archive, publish,
  activate, send, transfer, refund, etc.) are filtered out even if a future spec
  lists them as `GET` endpoints. File downloads and print/export endpoints are
  excluded too. Explicit `--include-writes` runs are documented below.

## Layout

```
zap-security-scan/
  run-scan.ps1                  PowerShell entry point
  zap_scan.py                   orchestrator (discovery, plans, ZAP, reports)
  ARCHITECTURE.md               verified auth/authz model and backup table map
  zap-scan.config.example.json  template configuration
  write-fixtures.example.json   example write bodies and DELETE allow-list format
  write-fixtures.json           local write overrides (ignored by git)
  backups/                      SQL dumps required before write/active scans
    school_db_backup.sql
    school_admin_db_backup.sql
  zap-public-readonly.json      bundled fallback spec for the public surface
  zap-tenant-readonly.json      bundled fallback spec for the tenant surface
  tenant-write-endpoints.csv    inventory of tenant mutations (reference only)
  generated/                    temporary plans and discovery output (ignored)
  reports/                      per-run reports and summaries (ignored)
  .zap-home/                    isolated ZAP home, deleted after a run (ignored)
```

## Prerequisites

1. Python 3.10+ on `PATH` (`python --version`).
2. OWASP ZAP installed. The default is
   `C:\Program Files\ZAP\Zed Attack Proxy`; override `zap.path` if needed.
3. The backend running and reachable at `baseUrl` (default
   `http://localhost:8080`).
4. A test account password for the tenant you want to scan. The backup contains
   hashes, not plaintext, so the password must be supplied deliberately.

## Quick start

```powershell
cd D:\Projects\IntelliJ\school-os\school-mgt-system\zap-security-scan

# 0. Check Python, ZAP, the backups and the running backend.
.\run-scan.ps1 doctor

# 1. See which tenants, users, roles and admins exist.
.\run-scan.ps1 discover

# 2. Create the local config from the example (the wrapper does this
#    automatically the first time, but you can do it explicitly).
Copy-Item zap-scan.config.example.json zap-scan.config.json
notepad zap-scan.config.json

# 3. Build the plans without starting ZAP or sending scan requests.
#    (Login/health probes still run so the plan reflects the real identity;
#    bearer tokens are replaced with <DRY_RUN_TOKEN> in the saved plan.)
.\run-scan.ps1 scan --dry-run

# 4. Run the passive scan.
.\run-scan.ps1 scan
```

Reports are written to `reports/<timestamp>/`. Start with `summary.md`, then
open `zap-<surface>-report.html`.

## What the scanner knows about the app

`ARCHITECTURE.md` records the verified security model: the public, tenant and
platform-admin route tiers; the tenant and admin JWT flows; permission-code
authorization; the `X-Active-Branch` checks; and the exact backup tables used to
find organizations, users, roles and admins. Read it before changing the plans.

In short:

- Tenant JWT authorities are permission codes (`STUDENT_VIEW`,
  `FEE_CREATE`, ...), reloaded from the database on every request.
- `TenantInterceptor` rejects a token whose `organization_id` does not match the
  URL's `schoolSlug`.
- `BranchInterceptor` requires `X-Active-Branch` for branch-scoped users and
  rejects branches that do not belong to the organization.
- Platform-admin endpoints use a separate JWT and `ADMIN_*` permissions.
- Passwords in both `.sql` backups are bcrypt hashes, so the runner reads
  e-mails and roles but never recovers a password. Supply one local seed
  password in the config.

## Choosing an identity

`discover` prints the organizations and accounts found in the backups. For the
seeded data:

| Organization | Slug | Branch-scoped accounts | Org-scoped account |
| --- | --- | --- | --- |
| Greenfield Academy | `greenfield-academy` | `admin@greenfield.edu.ng`, `principal@greenfield.edu.ng`, `john.ade@greenfield.edu.ng`, ... | `super@greenfield.edu.ng` |
| Riverside College | `riverside-college` | `admin@riverside.edu.ng`, `teacher1@riverside.edu.ng`, ... | `super@riverside.edu.ng` |
| Madison High School | `madison-high` | `elusieemmanuel@gmail.com` (owner) | - |

- A **branch-scoped** account (for example `admin@greenfield.edu.ng`) must send
  `X-Active-Branch`. The script reads the branch from the login response, and
  falls back to the user's assignment or the organization's default branch in
  the backup. You can override it with `tenant.branchId`.
- An **organization-scoped** account (for example `super@greenfield.edu.ng`)
  may omit the branch header, but it has a much wider blast radius. Prefer a
  branch-scoped administrator for a realistic tenant scan.

Platform administrators found in the admin backup:

| E-mail | Role(s) | Status |
| --- | --- | --- |
| `super.admin@empuci.dev` | Super Administrator, Read-Only Auditor, Feature Manager | ACTIVE |
| `ops.admin@empuci.dev` | Support Admin | ACTIVE |
| `support.admin@empuci.dev` | Read-Only Auditor | SUSPENDED |

Only use admin scanning against a disposable environment. Admin endpoints can
change platform-wide state even when the request looks innocuous.

## Configuration

`zap-scan.config.json` is git-ignored because it holds a password. Every field
can also be supplied through an environment variable, which is safer for CI:

| Config key | Environment variable |
| --- | --- |
| `baseUrl` | `ZAP_BASE_URL` |
| `schoolSlug` | `ZAP_SCHOOL_SLUG` |
| `tenant.email` | `ZAP_TENANT_EMAIL` |
| `tenant.password` | `ZAP_TENANT_PASSWORD` |
| `tenant.branchId` | `ZAP_TENANT_BRANCH_ID` |
| `admin.email` | `ZAP_ADMIN_EMAIL` |
| `admin.password` | `ZAP_ADMIN_PASSWORD` |
| `secondTenant.schoolSlug` | `ZAP_SECOND_SCHOOL_SLUG` |
| `secondTenant.email` | `ZAP_SECOND_TENANT_EMAIL` |
| `secondTenant.password` | `ZAP_SECOND_TENANT_PASSWORD` |
| `zap.path` | `ZAP_PATH` |
| `scan.mode` | `ZAP_SCAN_MODE` |
| `scan.authzMaxEndpoints` | `ZAP_AUTHZ_MAX_ENDPOINTS` |
| `scan.authzMaxAdminEndpoints` | `ZAP_AUTHZ_MAX_ADMIN_ENDPOINTS` |
| `scan.authzIncludeAll` | `ZAP_AUTHZ_INCLUDE_ALL` (parseable as true/false) |
| `scan.includeWrites` | `ZAP_INCLUDE_WRITES` (parseable as true/false) |
| `scan.writeFixtures` | `ZAP_WRITE_FIXTURES` |
| `scan.originExemption.header` | `ZAP_ORIGIN_EXEMPTION_HEADER` |
| `scan.originExemption.token` | `ZAP_ORIGIN_EXEMPTION_TOKEN` |

Useful `scan` settings:

| Key | Default | Meaning |
| --- | --- | --- |
| `mode` | `passive` | `passive`, `active` or `full` |
| `includePublic` | `true` | Global `/api/v1/**` surface |
| `includeTenant` | `true` | `/{schoolSlug}/api/v1/**` surface |
| `includeAdmin` | `false` | `/api/v1/admin/**` surface |
| `maxRequestsPerMinute` | `45` | Batch size / delay budget |
| `maxEndpointsPerSurface` | `250` | Hard cap on planned requests |
| `authzChecks` | `false` | Authorization checks (unauthenticated, tenant isolation, branch isolation, admin token) |
| `authzIncludeAll` | `false` | Probe every discovered endpoint, including writes and resolved resource IDs; use only on a disposable scan backend |
| `authzMaxEndpoints` | `12` | Representative tenant endpoints used by the authorization checks |
| `authzMaxAdminEndpoints` | `4` | Tenant endpoints probed with the platform-admin token |
| `maxActiveScanMinutes` | `15` | Active scan time cap |
| `includeWrites` | `false` | Include generated POST/PUT/PATCH/DELETE requests |
| `writeFixtures` | `write-fixtures.json` | Optional local body/header overrides and DELETE allow-list |
| `deleteAllowList` | `[]` | Additional operation IDs/keys permitted to send DELETE |
| `originExemption.header` | `X-ZAP-Scan-Token` | Header used to carry the scan-only origin-bypass token |
| `originExemption.token` | `""` | Token sent with scan requests; leave empty outside an authorized scan |

CLI overrides are available for the common switches:

```powershell
.\run-scan.ps1 scan --mode passive --exclude-admin
.\run-scan.ps1 scan --include-admin --authz-checks
.\run-scan.ps1 scan --include-writes --authz-include-all --authz-checks --write-fixtures .\write-fixtures.json
.\run-scan.ps1 scan --exclude-tenant           # anonymous public-only smoke test
.\run-scan.ps1 scan --tenant-email user@school.edu.ng --tenant-password '...'
```

`--authz-include-all` sends real POST/PUT/PATCH/DELETE requests with generated
bodies, so use it only against a disposable clone backend and restore the clone
after the run.

Prefer the environment variables or the ignored config file over
`--tenant-password`, because command lines are visible in process listings.

## What is scanned

The script asks the running application for its live OpenAPI groups
(`/v3/api-docs/zap-public`, `/v3/api-docs/zap-tenant`, `/v3/api-docs/platform`)
and falls back to the bundled read-only specs **only for GET-only runs**. Write
mode deliberately refuses those snapshots because they contain no request body
schemas. By default only `GET`, `HEAD` and `OPTIONS` operations are kept. With
`--include-writes`, JSON request bodies are generated from the live
`requestBody` schema using backup-derived IDs, seeded demo values, the school
slug, branch/organization/user IDs, UUIDs, dates and enums. Path parameters are
filled from real UUIDs and keys found in the backups, so the requests hit real
records instead of placeholder strings.

The following are always excluded: auth flows, logout, refresh, password reset,
registration, webhooks, impersonation, exports, print/receipt endpoints, file
content/download/attachments, and every mutation-style action (activate,
archive, publish, send, broadcast, retry, cancel, refund, transfer, finalize,
approve, reject, assign, reset, generate, verify, test).

## Opt-in all-methods write scanning

The default command never sends a state-changing request. To generate and plan
`POST`, `PUT`, `PATCH` and `DELETE` operations from the live OpenAPI documents,
pass `--include-writes` explicitly. The exact mutation-capable command is:

```powershell
.\run-scan.ps1 scan --include-writes --mode active
```

`--mode active` or `--mode full` by itself still produces a GET-only request
plan; ZAP's active rules may mutate parameters, but the runner does not add
write operations without `--include-writes`.

### Before a real write/active run

Create fresh SQL backups of both databases first, in `backups/`:

- `backups/school_db_backup.sql`
- `backups/school_admin_db_backup.sql`

The runner verifies that both files exist and are non-empty, then prints their
paths in `summary.md`/`summary.json`. A dry run only warns about missing
backups. A real `--include-writes`, `--mode active` or `--mode full` run refuses
to start if either backup is missing or empty. The tool does **not** run
`pg_dump` and does not write backups itself; create them outside this tool and
restore them yourself after testing.

### Bodies, fixtures and skips

For each write operation the runner:

1. Resolves path/query values from the backups and seeded context values.
2. Prefers `application/json` request bodies; generates realistic JSON from
   `requestBody` schemas, including local `$ref`, `allOf`, enums, formats and
   nested objects.
3. Skips operations whose body cannot be safely generated, and records the
   reason instead of silently dropping them.
4. Skips auth/action/file/admin/documentation path segments and multipart-only
   bodies.
5. Sends `DELETE` **only** when the operation is explicitly allow-listed.
   Singleton/critical routes (organizations, settings, plans, roles, etc.) are
   never deleted without an allow-list entry.

Override generated bodies or skip problematic routes with a local
`write-fixtures.json` copied from `write-fixtures.example.json`:

```json
{
  "deleteAllowList": ["DELETE /api/v1/calendar-events/{eventId}"],
  "endpoints": {
    "enrollStudent": {
      "contentType": "application/json",
      "headers": ["X-ZAP-Scan: write-fixture"],
      "body": { "firstName": "ZAP", "lastName": "Scan" }
    },
    "tenant:PATCH /api/v1/academics/classes/{classId}": {
      "body": { "name": "ZAP Scan Class" }
    },
    "problemOperation": { "skip": true, "reason": "needs manual fixture" }
  }
}
```

Fixture keys may be an `operationId`, `METHOD {template}`, or
`surface:METHOD {template}` (`surface` is `public`, `tenant` or `admin`). A
`body` may be a JSON object or a raw JSON string. `deleteAllowList` uses the
same key formats. The file is git-ignored because it can contain disposable
test-record IDs.

Every discovered write operation appears in `reports/<timestamp>/write-endpoints.json`
with either an inclusion (content type, body source and body keys) or an
explicit skip reason/category. `summary.md` and `summary.json` report include
and skip counts and warn whenever write mode is enabled. Prefer create/update
requests against dedicated test records; only allow-list DELETE for records you
created for the scan.

### Active-scan authentication

When a session exists, the AF context uses manual authentication plus header
session management. `Authorization: Bearer {%env:ZAP_AUTH_HEADER_VALUE%}` is
resolved from the token passed to the ZAP process, and `X-Active-Branch` is set
from the same session. The `activeScan` job is associated with that context and
named user. Public-surface active scans remain unauthenticated.

### Browser-origin gate and the scan-only exemption

The backend now rejects API requests whose `Origin` header is not an explicitly
allowed frontend (`http://localhost:5173` for the portal, `http://localhost:5174`
for the admin console). CORS alone cannot stop a browser on another origin from
sending a request, so this is a separate servlet filter. It does **not** replace
JWT authorization: a scan still needs real credentials and permissions.

The filter has a deliberately narrow exemption for ZAP. It is **off by default**
on the backend (`ZAP_ORIGIN_EXEMPTION_ENABLED=false`). Only open it on the
disposable scan backend, and close it immediately after the run:

```powershell
# Generate a one-off token for this scan session.
$scanToken = -join ((1..48) | ForEach-Object { '{0:x2}' -f (Get-Random -Max 256) })

# Start ONLY the isolated scan backend (for example port 8082) with the flag open.
$env:ZAP_ORIGIN_EXEMPTION_ENABLED = 'true'
$env:ZAP_ORIGIN_EXEMPTION_TOKEN = $scanToken
# ... start the backend with its isolated DB clones ...

# Give the same token to the runner. It adds the header to login, health,
# OpenAPI discovery, authorization checks, requestor calls and AF sessions.
$env:ZAP_BASE_URL = 'http://localhost:8082'
$env:ZAP_ORIGIN_EXEMPTION_TOKEN = $scanToken
.\run-scan.ps1 scan --include-writes --mode active --include-admin --authz-checks

# Close the exemption: stop the isolated scan backend and clear the variables.
# Do not leave the flag enabled on the normal 8080 application.
Remove-Item Env:ZAP_ORIGIN_EXEMPTION_ENABLED -ErrorAction SilentlyContinue
Remove-Item Env:ZAP_ORIGIN_EXEMPTION_TOKEN -ErrorAction SilentlyContinue
```

A blank token never bypasses the filter, even when the backend flag is on.
Webhooks and actuator health are explicitly exempt paths because they are
server-to-server/operational calls and cannot supply a browser `Origin`.
The token is redacted from logs and reports; temporary plans are deleted after
each run.

## Authorization checks (`authzChecks`)

When `authzChecks` is enabled, the runner sends a bounded set of additional
requests before ZAP starts. By default these are **GET-only** and never change
application data.

Endpoint selection is representative rather than "the first 12": one
collection-style endpoint per resource family (students, staff, grading,
finance, academics, branches, users, roles, ...). Endpoints that need a
resource UUID, an unavailable path parameter, or that are intentionally public
are skipped and listed under **Endpoints not tested** in `summary.md` and in
`authorization-checks.json`.

Set `authzIncludeAll: true` (or pass `--authz-include-all`) to remove the
sampling budget and probe every discovered endpoint. This mode preserves each
endpoint's original HTTP method and generated body, so POST/PUT/PATCH/DELETE
requests **will** be sent. Use it only against a disposable clone backend; it
is intended for closing the "Endpoints not tested" gap after the normal
GET-only authorization pass. Intentionally public endpoints are executed and
classified as `intended-public` rather than as authorization bypasses.

| Check | Direction | Meaning |
| --- | --- | --- |
| `tenant-unauthenticated` | anonymous -> tenant | A 2xx is REVIEW (possible bypass); 401/403/404 are denials |
| `cross-tenant` | tenant A token -> tenant B URL | Greenfield token against Riverside routes |
| `cross-tenant` | tenant B token -> tenant A URL | Riverside token against Greenfield routes |
| `branch-metadata-org-scope` | branch A identity -> branch B metadata | `GET /api/v1/branches/{branchId}` is school-scoped reference data; a same-organization 2xx is intended, not a bypass |
| `branch-isolation` | branch A identity -> branch B resource | Used when a discovered branch-keyed endpoint is a branch-scoped business resource; requires two discovered branches and a branch-scoped identity |
| `branch-isolation-control` | branch A identity -> own branch | Must be 2xx before a cross-branch result is trusted |
| `admin-token-on-tenant-route` | platform admin -> tenant URL | Rejection is a platform/tenant boundary, not a tenant permission failure |

Branch metadata is intentionally organization-scoped. `BRANCH_VIEW` is a
school-module permission granted to school owners, administrators and
principals, and `BranchResponse` exposes only id, name, code, default flag,
address, timezone and the parent organization reference. It never serializes
student or staff records. `OrganizationQueryService` filters branch reads by
organization, so a Main-assigned identity reading Annex metadata is expected;
cross-tenant branch access remains denied. The scanner therefore evaluates this
surface with `branch-metadata-org-scope` instead of treating every 2xx as a
branch-isolation bypass.

Result meanings:

- `PASS`: 401/403, or 404. A 404 is recorded with
  `evidence: ambiguous-404` because it can mean either "denied" or "not found";
  it is not treated as proof of isolation. A same-organization 2xx on branch
  metadata is also `PASS` with `evidence: intended-organization-scope`.
- `REVIEW`: a 2xx response (possible bypass) or an inconclusive status such as
  400/405/409/429.
- `FAIL`: a 5xx response or a transport failure; investigate before trusting
  the control.
- `NOT TESTED`: the check was not executed because required data is missing
  (no second tenant, no branch-scoped identity, fewer than two branches, no
  branch-scoped resource endpoint, the same tenant in both config slots, or
  admin login disabled). This is deliberately different from `PASS`.

Branch checks use only configured identities with real branch assignments:

```json
"branchIdentities": [
  { "label": "greenfield-main", "email": "principal@greenfield.edu.ng", "password": "...", "branchId": "20000000-0000-4000-8000-000000000001" }
]
```

The identity must be scoped to one branch. An account assigned to both
branches (for example `admin@greenfield.edu.ng`) cannot prove branch isolation:
access to the other branch is expected, so those targets are reported as
`NOT TESTED` instead of a misleading `REVIEW`. If `branchIdentities` is empty
and the primary `tenant` account is branch-scoped, that account is reused. An
organization-scoped account cannot establish branch isolation and the check is
reported as `NOT TESTED`. `X-Active-Branch` is always taken from the same
session as the token; a branch header is never paired with another tenant's
token.

The same records are written to `authorization-checks.json`. No token,
Authorization header, password or response body is stored.

## Reports and evidence

Each run produces:

| File | Purpose |
| --- | --- |
| `summary.md` | Human-readable totals, scope, top alerts, warnings |
| `summary.json` | Machine-readable equivalent |
| `zap-<surface>-report.html` | Risk/confidence report |
| `zap-<surface>-report.json` | Traditional JSON report |
| `zap-<surface>-report.md` | Traditional Markdown report |
| `zap-<surface>.log` | Redacted ZAP console output |
| `authorization-checks.json` | Present only when `authzChecks` is enabled |
| `write-endpoints.json` | Every discovered write operation with include/skip decisions |

`summary.md` and `summary.json` report executed authorization checks separately
from endpoints that were skipped during selection. `authorizationSummary`
contains `executedChecks`, `notTestedChecks`, `skippedEndpoints`,
`executedResults`, `notTestedResults` and `skippedEndpointResults`. Skipped
endpoints are never counted as executed checks, and `NOT TESTED` remains
distinct from `PASS`; each skipped endpoint keeps its own reason in
`authorization-checks.json` and in the Markdown table.

Temporary plans (which contain the bearer token) are written under
`generated/` only for the duration of the ZAP run and are deleted in a `finally`
block. The isolated `.zap-home/` directory is deleted after the run as well. If
you point `zap.homeDirectory` somewhere else, it is left untouched and a warning
is added to the summary.

## Troubleshooting

| Symptom | Cause / fix |
| --- | --- |
| `Tenant credentials are required` | Fill `tenant.email` and `tenant.password`, or set the `ZAP_TENANT_*` variables. |
| Login returns 400/403 | reCAPTCHA is enabled. Check `GET /api/v1/public/config`; disable it locally or use an exempt test account. |
| Most tenant requests return `400 Missing branch context` | The account is branch-scoped and no branch was resolved. Set `tenant.branchId` to a branch UUID printed by `discover`. |
| Most requests return `403` | The account lacks the permission for that endpoint. Re-run with a school administrator or owner. |
| `429` responses | Lower `maxRequestsPerMinute` and increase the delay between batches. |
| `Refusing to start a write/active scan...` | Create/verify `school_db_backup.sql` and `school_admin_db_backup.sql` before a real write/active run; dry runs do not fail. |
| Write endpoints are all skipped with `not-requested` | `--include-writes` was not supplied; `--mode active/full` alone does not enable write requests. |
| Write spec fallback warning | Write mode requires the live OpenAPI group because the bundled snapshots are read-only. Start the backend or use GET-only mode. |
| Admin surface is skipped | `/v3/api-docs/platform` was unreachable. Admin scanning has no bundled fallback because the old V11 document is stale. |
| ZAP exits with a non-zero code | Inspect `reports/<timestamp>/zap-<surface>.log`; the log is already redacted. |
| `Could not find zap.bat/zap.sh` | Set `zap.path` to the directory containing `zap.bat`. |

## Active scanning (optional, deliberately opt-in)

Active scanning sends attack payloads and can create records, trigger emails or
change state. Only enable it against a disposable database that you can restore,
and only after the passive run is clean:

```powershell
.\run-scan.ps1 scan --mode active --exclude-admin
```

The plan still filters the requestor endpoint list to `GET` operations unless
`--include-writes` is also passed, and it still applies the request-rate cap.
ZAP's active rules, however, will mutate parameters and follow redirects, and
are associated with the authenticated context/user described above. Both SQL
backups must be verified before the run. Restore the database afterwards.

## Safety notes

- Do not add real production credentials to `zap-scan.config.json`.
- Never enable `ZAP_ORIGIN_EXEMPTION_ENABLED` on the normal application. Open it only on the isolated scan backend and close it as soon as the run ends.
- Do not commit anything under `generated/`, `reports/` or `.zap-home/`.
- Review `summary.md` before sharing it; it masks e-mails but still contains
  internal hostnames, UUIDs and endpoint paths.
- The script never prints password hashes from the backups.
