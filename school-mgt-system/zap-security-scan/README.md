# ZAP security scan

A self-contained OWASP ZAP runner for this project. It is designed to be run
from the project root and to be safe by default:

- **Passive mode only by default.** The generated plan sends `GET` requests and
  lets ZAP's passive scanner inspect the responses. No request bodies, no
  `POST`/`PUT`/`PATCH`/`DELETE`, no fuzzing.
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
- **No data mutation.** Mutation keywords (archive, publish, activate, send,
  transfer, refund, etc.) are filtered out even if a future spec lists them as
  `GET` endpoints. File downloads and print/export endpoints are excluded too.

## Layout

```
zap-security-scan/
  run-scan.ps1                  PowerShell entry point
  zap_scan.py                   orchestrator (discovery, plans, ZAP, reports)
  ARCHITECTURE.md               verified auth/authz model and backup table map
  zap-scan.config.example.json  template configuration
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

Useful `scan` settings:

| Key | Default | Meaning |
| --- | --- | --- |
| `mode` | `passive` | `passive`, `active` or `full` |
| `includePublic` | `true` | Global `/api/v1/**` surface |
| `includeTenant` | `true` | `/{schoolSlug}/api/v1/**` surface |
| `includeAdmin` | `false` | `/api/v1/admin/**` surface |
| `maxRequestsPerMinute` | `45` | Batch size / delay budget |
| `maxEndpointsPerSurface` | `250` | Hard cap on planned requests |
| `authzChecks` | `false` | GET-only authorization checks (unauthenticated, tenant isolation, branch isolation, admin token) |
| `authzMaxEndpoints` | `12` | Representative tenant endpoints used by the authorization checks |
| `authzMaxAdminEndpoints` | `4` | Tenant endpoints probed with the platform-admin token |
| `maxActiveScanMinutes` | `15` | Active scan time cap |

CLI overrides are available for the common switches:

```powershell
.\run-scan.ps1 scan --mode passive --exclude-admin
.\run-scan.ps1 scan --include-admin --authz-checks
.\run-scan.ps1 scan --exclude-tenant           # anonymous public-only smoke test
.\run-scan.ps1 scan --tenant-email user@school.edu.ng --tenant-password '...'
```

Prefer the environment variables or the ignored config file over
`--tenant-password`, because command lines are visible in process listings.

## What is scanned

The script asks the running application for its live OpenAPI groups
(`/v3/api-docs/zap-public`, `/v3/api-docs/zap-tenant`, `/v3/api-docs/platform`)
and falls back to the bundled read-only specs when the live document is
unavailable. Only `GET`, `HEAD` and `OPTIONS` operations are kept. Path
parameters are filled from real UUIDs and keys found in the backups, so the
requests hit real records instead of placeholder strings.

The following are always excluded: auth flows, logout, refresh, password reset,
registration, webhooks, impersonation, exports, print/receipt endpoints, file
content/download/attachments, and every mutation-style action (activate,
archive, publish, send, broadcast, retry, cancel, refund, transfer, finalize,
approve, reject, assign, reset, generate, verify, test).

## Authorization checks (`authzChecks`)

When `authzChecks` is enabled, the runner sends a small, bounded set of
additional **GET-only** requests before ZAP starts. It never sends POST, PUT,
PATCH or DELETE and never changes application data.

Endpoint selection is representative rather than "the first 12": one
collection-style endpoint per resource family (students, staff, grading,
finance, academics, branches, users, roles, ...). Endpoints that need a
resource UUID, an unavailable path parameter, or that are intentionally public
are skipped and listed under **Endpoints not tested** in `summary.md` and in
`authorization-checks.json`.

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

The plan still filters the endpoint list to `GET` operations and still applies
the request-rate cap, but ZAP's active rules will mutate parameters and follow
redirects. Restore the database afterwards.

## Safety notes

- Do not add real production credentials to `zap-scan.config.json`.
- Do not commit anything under `generated/`, `reports/` or `.zap-home/`.
- Review `summary.md` before sharing it; it masks e-mails but still contains
  internal hostnames, UUIDs and endpoint paths.
- The script never prints password hashes from the backups.
