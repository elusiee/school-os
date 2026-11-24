# How this project is built, authenticated and authorized

This note records what the scan runner was designed against. It is derived from
the source code, Flyway migrations, and the two PostgreSQL backups in the project
root. It is intentionally limited to facts that affect security testing.

## 1. API surfaces

Spring MVC builds three separate URL tiers in
`config/WebConfig.java` and `config/OpenApiConfig.java`.

| Surface | URL shape | How it is created | Auth |
| --- | --- | --- | --- |
| Public | `/api/v1/**` (except `/api/v1/admin/**`) | Controllers outside `modules.admin` that are not tenant-prefixed | Mixed; mostly `permitAll` |
| Tenant | `/{schoolSlug}/api/v1/**` | `addPathPrefix("/{schoolSlug}/api/v1", ...)` for every `@RestController` except `AuthController`, admin controllers, public-legal controllers and springdoc | Tenant JWT |
| Platform admin | `/api/v1/admin/**` | `addPathPrefix("/api/v1/admin", ...)` for `modules.admin` | Platform-admin JWT |

`AuthController` declares its own paths, so it is reachable both as
`/{schoolSlug}/api/v1/auth/**` (login, refresh, logout, forgot/reset password,
`me`, `has-permission`) and as the unprefixed `/api/v1/auth/register` and
`/api/v1/public/config`.

OpenAPI exposes three groups used by the runner:

- `GET /v3/api-docs/zap-public`
- `GET /v3/api-docs/zap-tenant`
- `GET /v3/api-docs/platform`

If the application is not running, the runner falls back to the bundled
read-only snapshots `zap-public-readonly.json` and `zap-tenant-readonly.json`
for GET-only runs. `--include-writes` deliberately disables that fallback: write
bodies require the live `requestBody` schemas.

## 2. Tenant authentication

Flow (`modules/identity/controller/AuthController.java`,
`modules/identity/service/AuthService.java`):

1. `POST /{schoolSlug}/api/v1/auth/login`
   body: `email`, `password`, optional `recaptchaToken`.
2. `RecaptchaService.verify(...)` runs first. reCAPTCHA is controlled by the
   platform admin's `RECAPTCHA_ENABLED` feature flag and, when the platform
   allows it, by each school's own reCAPTCHA setting. When enabled, automated
   login needs an exempt account/IP or a real token.
3. The response contains `accessToken`, `refreshToken` and a `user` object with
   the current role assignments and permissions.
4. `POST /{schoolSlug}/api/v1/auth/refresh-token` exchanges the refresh token.
   Access tokens default to 30 minutes, refresh tokens to 7 days
   (`app.jwt.expiration-minutes`). Impersonation tokens are 10 minutes and carry
   `type=impersonation`, `acting_admin_id` and `target_organization_id`.

Access-token claims (`security/JwtService.java`):

| Claim | Meaning |
| --- | --- |
| `sub` | tenant user UUID |
| `organization_id` | school UUID; compared with the URL slug by `TenantInterceptor` |
| `email` | account e-mail |
| `iat`, `exp` | issue time / expiry |

`security/JwtAuthenticationFilter.java` validates the signature with the tenant
secret, then reloads the user's **current** permissions from the database on
every request. Database changes therefore take effect without waiting for token
expiry. If the token is missing or invalid, the request continues anonymously
and Spring Security returns `401` for protected routes.

## 3. Authorization model (tenant)

There are no static `ROLE_*` authorities. Every granted authority is a
permission code such as `STUDENT_VIEW`, `FEE_CREATE`, `RESULT_OVERRIDE`:

- `SecurityConfig.java` applies coarse URL rules with
  `hasAuthority("<CODE>")`.
- Controllers and services add finer `@PreAuthorize` checks.
- `AuthorizationService.getUserPermissions(userId, organizationId, branchId)`
  resolves effective assignments from the RBAC tables and returns the permission
  codes used as authorities.

Effective access is the union of assignments that match the current user,
organization and active branch. The important tables are listed in section 6.

Scope types:

- `ORGANIZATION` - applies across the whole school; may omit `X-Active-Branch`.
- `BRANCH` - applies only to one branch and requires `X-Active-Branch`.
- Resource scopes (`assignment_resource_scopes`) can narrow a permission to
  specific resources (class sections, subjects, etc.).

### Tenant and branch enforcement

`security/TenantInterceptor.java`:

- Extracts `schoolSlug` from the route.
- Resolves the organization by slug (unknown slug -> `404`).
- Compares the `organization_id` claim with the slug's organization and returns
  `403` on a mismatch. This is the primary cross-tenant guard.

`security/BranchInterceptor.java`:

- Exempts auth, calendar events, parent `me/children`, Paystack webhooks and
  public legal paths.
- With no `X-Active-Branch`, organization-scoped users pass; branch-only users
  get `400 Missing branch context`.
- With a header, checks the branch belongs to the user's organization and that
  the user has an effective assignment for it; otherwise `400`/`403`.
- Malformed branch UUIDs return `400`.

The scan runner logs in as a real account, reads the branch from the login
response (or the backup as a fallback), and sends the same `X-Active-Branch`
header on every tenant request.

## 4. Platform-admin authentication

Flow (`modules/admin/controller/AdminAuthController.java`,
`modules/admin/service/AdminAuthService.java`):

1. `POST /api/v1/admin/auth/login` with `email` and `password`.
2. `AdminJwtService` issues a separate token, signed with the platform secret.
3. `AdminJwtAuthenticationFilter` loads current permission codes from the
   platform RBAC tables and puts them in the security context.
4. `AdminSecurityConfig` (order 1, matcher `/api/v1/admin/**`) only distinguishes
   public auth paths from authenticated paths. Fine-grained checks live in
   controller `@PreAuthorize` annotations, e.g. `ADMIN_*` codes.

Admin surface scanning is opt-in (`scan.includeAdmin` or `--include-admin`)
because some admin endpoints change platform-wide state. By default the runner
still limits itself to safe `GET` operations. All methods are planned for the
admin surface only when both `--include-admin` and `--include-writes` are given.

## 5. Cross-cutting controls relevant to scanning

- **Rate limiting** (`security/RateLimitingInterceptor.java`): in-memory bucket
  by IP (100 requests / 60 s), optional device ID and account buckets. The
  runner defaults to 45 requests/minute in small batches with a delay, so a scan
  does not trip the `429` limiter.
- **CORS** (`WebConfig.addCorsMappings`): configured origins only, credentials
  allowed, `X-Active-Branch` and `Authorization` exposed. Worth checking in a
  ZAP passive scan.
- **Frontend-origin gate** (`security/FrontendOriginFilter`): CORS is not
  access control, so every `/{slug}/api/**`, `/api/**` and SpringDoc browser
  request must carry an allowed `Origin` (`http://localhost:5173` or
  `http://localhost:5174`). Webhooks and actuator health/prometheus are exempt
  because they are not browser calls. The ZAP-only token bypass is disabled by
  default and must only be enabled on a disposable scan backend.
- **Stateless sessions**: no cookies for authentication; the only session-like
  state is the refresh token stored server-side.
- **CSRF disabled** by design for the stateless JSON API.
- **Actuator**: `health` and `prometheus` are public; `metrics` needs
  `AUDIT_LOG_VIEW`.
- **OpenAPI/Swagger** are public and are used for discovery, not treated as a
  vulnerability by themselves.

## 6. Tables used to derive test identities

All values below come from the PostgreSQL `COPY` blocks in
`school_db_backup.sql` and `school_admin_db_backup.sql`. Password hashes are
never read or printed by the runner.

### Tenant database (`school_db_backup.sql`)

| Table | Useful columns | Why it matters |
| --- | --- | --- |
| `organizations` | `id`, `name`, `slug`, `has_branches`, `default_branch_id` | Tenant identity; `slug` is the URL segment |
| `branches` | `id`, `organization_id`, `name`, `is_default` | `X-Active-Branch` values |
| `users` | `id`, `organization_id`, `email`, `password_hash`, `is_active` | Test identities; hashes only |
| `roles` | `id`, `organization_id`, `name`, `is_system_role`, `is_active` | System and school-custom roles |
| `user_role_assignments` | `id`, `user_id`, `role_id`, `organization_id`, `branch_id`, `scope_type` | Effective grant; `ORGANIZATION` vs `BRANCH` |
| `permissions` | `id`, `code`, `module` | Permission codes used as authorities |
| `role_permissions` | `role_id`, `permission_id` | Role -> permission mapping |
| `assignment_resource_scopes` | `assignment_id`, `resource_type`, `resource_id` | Per-resource restrictions |
| `refresh_tokens` | token hash, user, expiry/revocation | Session revocation tests |

Entity tables used for IDOR/business-logic data and path-parameter resolution:
`student_profiles`, `parent_student_maps`, `classes`, `class_sections`,
`subjects`, `class_section_subjects`, `academic_sessions`, `terms`,
`attendance_records`, `assessment_configs`, `student_scores`, `term_results`,
`fee_structures`, `student_bills`, `transactions`, `transaction_items`,
`payment_adjustments`, `library_books`, `library_loans`, `announcements`,
`announcement_broadcasts`, `report_jobs`, `support_tickets`,
`support_ticket_attachments`, `legal_documents`, `legal_document_versions`,
`data_subject_requests`, `assets`, `calendar_events`, `audit_logs`.

### Admin database (`school_admin_db_backup.sql`)

| Table | Useful columns | Why it matters |
| --- | --- | --- |
| `platform_admins` | `id`, `email`, `password_hash`, `status` | Platform identities |
| `platform_roles` | `id`, `name`, `code`, `is_system_role` | Platform roles |
| `platform_admin_roles` | `admin_id`, `role_id` | Admin -> role mapping |
| `platform_permissions` | `id`, `code` | `ADMIN_*` permission codes |
| `platform_role_permissions` | `role_id`, `permission_id` | Role -> permission mapping |
| `plans`, `subscriptions`, `payments` | ids and status | Subscription/payment IDOR and business logic |

### Seeded identities discovered by the runner

`python zap_scan.py discover` currently reports:

- **3 organizations**: Madison High School (`madison-high`), Greenfield Academy
  (`greenfield-academy`), Riverside College (`riverside-college`).
- **19 tenant users** across the three schools.
- Greenfield branches: Main Campus
  (`20000000-0000-4000-8000-000000000001`, default) and Annex Campus
  (`20000000-0000-4000-8000-000000000002`).
- Greenfield branch-scoped roles: `SCHOOL_ADMINISTRATOR`, `TEACHER`,
  `ACCOUNTANT`, `PARENT`; the organization-scoped account is
  `super@greenfield.edu.ng` (`SCHOOL_OWNER`).
- **3 platform admins**: `super.admin@empuci.dev` (ACTIVE, several roles),
  `ops.admin@empuci.dev` (ACTIVE, Support Admin),
  `support.admin@empuci.dev` (SUSPENDED).

> **Passwords are one-way bcrypt hashes.** The runner can read the e-mail
> addresses and roles, but it cannot recover a password. Supply the seed
> password you use locally in `zap-scan.config.json` (or `ZAP_TENANT_PASSWORD`).
> The seeded users in the backup share one hash, so the same local seed password
> is likely to work for several accounts.

## 7. Opt-in write surface

`--include-writes` (or `scan.includeWrites` / `ZAP_INCLUDE_WRITES=true`) is the
only switch that adds `POST`, `PUT`, `PATCH` or `DELETE` requestor entries. It is
independent of `scan.mode`: `--mode active` and `--mode full` never enable
write requests by themselves.

The runner uses the live OpenAPI documents in write mode. JSON request bodies
are generated from `requestBody` schemas with local `$ref`/`allOf` resolution,
enums, formats and seeded values. Backup-derived IDs, the configured school
slug and the authenticated session's organization/user/branch IDs are preferred
over invented values; generated UUIDs and dates fill remaining required fields.
Operations with unsupported content types, missing schemas, unresolved
required fields or action/singleton path segments are skipped and recorded with
reasons in `write-endpoints.json`.

DELETE requests require an explicit allow-list entry in `write-fixtures.json`
(`deleteAllowList`) or `scan.deleteAllowList`. This prevents a write scan from
removing organizations, settings, roles, plans or other critical singleton
state. `write-fixtures.json` can also override bodies/headers or skip specific
operation keys; it is git-ignored.

The optional authorization suite normally samples one GET per resource family.
`scan.authzIncludeAll` removes that budget and probes every discovered tenant
endpoint with its original method and generated body, including resolved
resource IDs and intentionally public routes. Because that mode mutates data,
it belongs on the same disposable clone backend used for write scans.

Before a real write or active run the runner verifies that both
`school_db_backup.sql` and `school_admin_db_backup.sql` exist and are non-empty.
It does not create backups or restore them. Dry runs only warn.

For authenticated contexts, the AF plan declares manual authentication and
header session management using
`Authorization: Bearer {%env:ZAP_AUTH_HEADER_VALUE%}` plus the session's
`X-Active-Branch`. The token is injected as an environment variable when ZAP
starts, so it is not written into the YAML plan. The `activeScan` job references
the context's named user.

Because the API now gates browser origins, a scan backend must opt in to the
token exemption (`ZAP_ORIGIN_EXEMPTION_ENABLED=true`) and the runner must send
the matching `X-ZAP-Scan-Token` (`ZAP_ORIGIN_EXEMPTION_TOKEN`). The runner adds
it to its HTTP client, requestor headers and AF session-management parameters
using `{%env:ZAP_ORIGIN_EXEMPTION_TOKEN%}`. This bypass only relaxes the origin
check; the real tenant/admin JWT is still required. Keep the backend flag closed
outside the scan and redact/delete token-bearing plans after the run.

## 8. What the runner intentionally does not do

- It sends only `GET`, `HEAD` and `OPTIONS` by default; `POST`, `PUT`, `PATCH`
  and `DELETE` are never planned unless `--include-writes` is supplied.
- It excludes auth flows, exports/prints, file download/content paths, and
  mutation-looking path segments (`activate`, `publish`, `refund`, `transfer`,
  `assign`, etc.).
- It never guesses business rules or invents endpoints; it uses the live OpenAPI
  documents or the checked-in read-only snapshots.
- It does not dump JWTs or passwords into reports. Temporary plans are deleted
  after use, and report/log text is redacted.
- Active scanning (`--mode active`) is opt-in and should only be used against a
  disposable database that can be restored. It does not imply `--include-writes`.

## 9. Known gaps before a full assessment

- The backend must be running for authenticated scanning
  (`http://localhost:8080` by default).
- A plaintext password for a real test account is required.
- The bundled tenant OpenAPI snapshot is read-only; write mode must use the
  live spec. Multi-step mutation workflows (fees, results, student transfers,
  role assignment, notifications) still need dedicated, data-aware tests with
  disposable records and carefully chosen fixtures, as described in
  `OWASP-ZAP.md`.
- Cross-tenant checks need a second school account with a known password
  (`secondTenant`). Branch isolation needs one branch-scoped account assigned to
  a single branch (`branchIdentities`), for example
  `principal@greenfield.edu.ng` for Main Campus only.
- Platform admin scanning is opt-in and has no bundled OpenAPI fallback; the
  live `/v3/api-docs/platform` document is required.
