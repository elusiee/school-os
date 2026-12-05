# SchoolOS Mobile App — Codebase Review, Gap Analysis & Implementation Plan

Date: 2026-11-29
Scope: `school-os-mobile-app/` compared with `school-os-frontend/` and the current backend API (`school-os-api/`).

This document is a research/planning artifact. It records what the mobile app is, what is already
implemented, how it differs from the web app, what backend endpoints are still unwired, and a
phased implementation plan. No application code was changed as part of this review.

---

## 1. Executive summary

The mobile app is **not a stub**. It is a substantial Kotlin Multiplatform application with a shared
Compose UI, a hand-written Ktor API layer, Koin DI, offline attendance sync, and 18 reachable
module areas. It covers most day-to-day school operations (students, staff, attendance, grading,
finance basics, parents, library, communication, reports, legal, support, settings).

It is, however, **behind the web app**, and critically **has zero coverage of the newest platform
work**:

- No subscription or plan-entitlement feature at all.
- No school payment settings, base currency endpoint, manual-payment proof upload, proof viewer,
  payment rejection, or status/sort filtering of transactions.
- No parent self-service timetable/assessments/assignments.
- No forms, 2FA, tenant export/deletion, recaptcha settings, timetable authoring, assignment
  authoring, or full assessment authoring.

Rough sizing: the web app exposes 45 nav items plus detail routes and a generated client with 200+
operations across 40+ generated endpoint groups. The mobile app exposes 18 module tiles and roughly
150 hand-written endpoint calls. By module count the mobile app covers about 40% of the web surface;
by business-critical new functionality it is effectively at 0% for subscription/payment settings.

The recommended starting point is: **fix the iOS/Koin and configuration foundation, then wire the
subscription and payment-settings endpoints with active-subscription gating.**

---

## 2. Tech stacks

### Mobile (`school-os-mobile-app`)

| Concern | Choice |
|---|---|
| Language / UI | Kotlin 2.4.21, Compose Multiplatform 1.12.1, Material3 1.12.0-alpha03, material-icons-extended 1.7.3 |
| Build | Gradle 9.5.1 (wrapper SHA pinned), AGP 9.1.1, `settings.gradle.kts` includes `:androidApp`, `:shared` |
| Android | compileSdk/targetSdk 37, minSdk 24, JVM target 11, namespace `com.empuci.schoolmgt.shared`, app id `com.empuci.schoolmgt` |
| iOS | `iosArm64()` + `iosSimulatorArm64()`, static framework `Shared`; SwiftUI host `iosApp/iosApp/iOSApp.swift` → `MainViewControllerKt.MainViewController()` |
| Networking | Ktor 3.6.0 (OkHttp on Android, Darwin on iOS), gzip via `ResponseCompression.kt`, `ContentNegotiation` with `ignoreUnknownKeys` |
| Serialization | kotlinx-serialization 1.11.0 |
| Async | kotlinx-coroutines 1.11.0, StateFlow |
| DI | Koin 4.2.2 (`koin-core`, `koin-compose`, `koin-compose-viewmodel`) |
| Local storage | multiplatform-settings-no-arg 1.3.0; Android `AndroidSecureSessionStore` |
| Navigation dependency | `androidx.navigation:navigation-compose` 2.9.2 is on the classpath but **not used as a NavGraph** |
| Tests | kotlin.test + `ktor-client-mock` 3.6.0; 27 `commonTest` files |

Key files: `gradle/libs.versions.toml`, `shared/build.gradle.kts`, `androidApp/build.gradle.kts`,
`shared/src/commonMain/kotlin/com/empuci/schoolmgt/App.kt`,
`shared/src/commonMain/kotlin/com/empuci/schoolmgt/di/AppModule.kt`.

### Web (`school-os-frontend`)

| Concern | Choice |
|---|---|
| UI | React 19.3, TypeScript 7, Vite 8, Tailwind CSS 4 |
| Routing | `@tanstack/react-router` 1.170, code-based route tree (`src/app/router.tsx`) |
| Server state | TanStack Query 5, scoped QueryClient per `(slug, user, branch)` |
| API client | Orval 8.40 generated from `openapi/openapi.yaml` (via `scripts/prepare-openapi.mjs`) into `src/lib/api/generated/endpoints` and `model` |
| HTTP | Axios instance injecting `/{slug}/api/v1`, Bearer token, `X-Active-Branch`, `X-Idempotency-Key`, single-flight 401 refresh |
| Local state | zustand 5 (`auth`, `workspace`, `theme`, `toast`) |
| Forms | react-hook-form 7.89 + zod 4 |
| UI primitives | Radix, lucide-react, `@react-pdf/renderer`, `qrcode.react` |
| Tests | vitest 5 + jsdom + Testing Library; 44 test files including app flow tests |
| Config | `VITE_API_BASE_URL`, `VITE_RECAPTCHA_SITE_KEY`, `VITE_APP_NAME` |

---

## 3. Mobile architecture and source layout

```
school-os-mobile-app/
├── androidApp/            # MainActivity: initKoin(AndroidSecureSessionStore), App()
├── iosApp/                # SwiftUI host; calls MainViewControllerKt.MainViewController()
├── shared/
│   ├── build.gradle.kts   # KMP targets, Compose, Ktor, Koin, serialization
│   └── src/
│       ├── commonMain/kotlin/com/empuci/schoolmgt/
│       │   ├── App.kt                       # session state root + attendance sync loop
│       │   ├── core/
│       │   │   ├── network/                 # HttpClientFactory, AuthenticatedSchoolApiClient, SchoolApiConfig
│       │   │   ├── security/                # SessionManager, PermissionEvaluator, EndpointAccess, PermissionCatalog
│       │   │   └── ui/                      # design system, components, theme
│       │   ├── di/                          # AppModule.kt, KoinInitializer.kt
│       │   └── feature/<module>/{data,domain,presentation}
│       ├── androidMain/                     # OkHttp engine, secure session store, platform UI hooks
│       ├── iosMain/                         # Darwin engine, MainViewController, platform hooks (partial)
│       ├── commonTest/                      # 27 logic/network-mock tests
│       ├── androidHostTest/, iosTest/       # placeholder host tests
├── gradle/libs.versions.toml
└── README.md / note.txt                     # installation/branding notes
```

### Request pipeline

`AuthenticatedSchoolApiClient` (core/network) is the single authenticated gateway:

- URL = `SchoolApiConfig.schoolApiUrl(schoolSlug, endpoint)` →
  `https://empuci.duckdns.org/{schoolSlug}/api/v1{endpoint}`.
- Explicit `SchoolRequestScope.ORGANIZATION` or `ACTIVE_BRANCH`.
- `ACTIVE_BRANCH` requires a selected branch; `ORGANIZATION` omits `X-Active-Branch` for
  organization-grant users but falls back to an explicitly authorized branch for branch-only users.
- Bearer token on every request; `X-Idempotency-Key` generated per mutation; stable across token refresh.
- 401 → one coalesced `refreshAfterUnauthorized()` retry; second 401 → sign-in required.
- Branch changed mid-request → `BranchContextChangedException` (stale responses discarded).
- Non-2xx → `SchoolApiHttpException` with the backend's `message` (500 sanitized).

### Session/permissions

- `SessionManager` holds session state (Loading / SignedOut / SignedIn / RestoreFailed) and active branch.
- `EndpointAccess.kt` is a generated RBAC catalog of endpoint rules (method, path, module, label,
  required permissions, schoolWide/ownChild flags). `AccessRules`, `PermissionCatalog`,
  `PermissionChecker`, `PermissionEvaluator` consume it to hide modules and guard actions.
- Important: this catalog is maintained alongside the backend, not derived at runtime; it can drift.

---

## 4. What is implemented on mobile

### Navigation / reachable screens

`App.kt` switches on session state: signed out → `LoginScreen`; signed in → `SchoolOSCampusShell { DashboardRoute(session) }`; restore failure → retry/sign-out. An attendance sync loop runs every 25 seconds and on branch change.

`DashboardRoute` uses boolean state, not a NavGraph. Reachable routes: Onboarding, Branch, GradeScale, SchoolSettings (+ AssetLibrary), AnnouncementBroadcast (+ BroadcastHistory), Reports, Library, Legal, Support, Communication (+ NotifyAdmin), Calendar, Finance, ReportCards, Assessment (+ SubjectMarkbook/SubjectExcel), Attendance (+ Missed/Insights), Parent, Staff, AcademicSetup, Academic, AccessAdmin, Students (detail/editor/movement/bulk).

The 18 dashboard modules are: Campuses, Grade scales, School settings & branding, School, Students,
Academic calendar, Academic setup, Staff, Parents & children, Attendance, Assessments, Announcement
broadcast, Reports & audit, Library management, Communication & notifications, Calendar & events,
School fees & finance, Report cards. All have destinations; the "Coming soon" fallback in
`SchoolOSDashboardHome.kt` is currently unused.

### Wired endpoint domains (summary)

All paths below are relative to `/{schoolSlug}/api/v1`.

| Domain | Representative wired endpoints |
|---|---|
| Auth | `POST /auth/login`, `GET /auth/me`, `POST /auth/refresh-token`, `POST /auth/logout`, `POST /auth/forgot-password`, `POST /auth/reset-password`, `POST /auth/register`, `GET /api/v1/public/config`, `GET /auth/branding/logo` |
| Shell/core | `GET /branches`, `GET /organizations/me`, `GET /dashboard/summary` |
| Campuses | `GET\|POST /branches`, `GET\|PUT /branches/{id}` |
| Grade scales | `GET\|POST /grade-scales`, `GET\|PUT\|DELETE /grade-scales/{id}` |
| Settings/branding | `GET /organizations/settings`, `GET /organizations/me`, `PATCH /organizations/settings`, `GET /branding`, `GET\|PUT\|DELETE /branding/logo` |
| Assets | `GET\|POST /assets`, `GET /assets/usage`, `GET /assets/{id}/content`, `DELETE /assets/{id}` |
| Support | `GET\|POST /support/tickets`, `GET /support/tickets/{id}`, reply/reopen/attachments |
| Legal | `GET /legal/requirements`, `GET\|POST /legal/acceptances`, `POST /legal/data-requests`, public legal documents/data request |
| Notifications/broadcast | `/notifications`, `/notifications/manage`, `/notifications/settings`, `/notifications/broadcast*`, `/notifications/broadcasts/*`, `/notifications/test/email`, `/communication/*` |
| Reports/audit | `GET\|POST /reports/jobs`, `GET /reports/jobs/{id}`, print/export, `GET /audit/logs` |
| Library | `/library/books`, `/library/books/{id}`, issue/archive/return, `/library/loans`, `/library/reports` |
| Calendar | `GET\|POST /calendar-events`, `PATCH\|DELETE /calendar-events/{id}` |
| Onboarding probes | `/branches`, `/academic-sessions`, `/academics/classes`, `/academics/subjects`, `/roles`, `/staff`, `/branding`, `/students`, `/fee-structures`, etc. |
| Students | `GET\|POST /students`, `GET\|PUT /students/{id}`, class/section/session filters, transfer, enrollment history, bulk upload, template download |
| Users/access/staff | `/users`, `/users/{id}`, `/users/{id}/roles*`, `/roles*`, `/staff*`, effective roles, enable/disable/reset |
| Academics | `/academic-sessions`, terms, activate/reactivate, term status, deletes |
| Academic setup | `/academics/classes`, `/academics/subjects`, `/academics/class-sections`, teacher assignment, reactivate/delete |
| Assessment/grading | `/grading/scores*`, `/grading/assessments`, `/grading/templates*`, `/assessment-configs*`, score override/submit/batch/upload |
| Attendance | `/attendance/sync`, `/attendance/subject`, `/attendance/daily`, `/attendance/report`, `/attendance/student/{id}`, `/attendance/missed`, PATCH/DELETE records |
| Finance | `/fee-structures`, `/finance/bills`, `/finance/transactions`, `/finance/payments`, refund/reverse, verify-manual, initialize checkout, receipt GET/POST/print, `/finance/reports` |
| Parents | `/parents/me/children`, `/parents/{id}/students`, `/parents/{id}/has-children`, `/parents/map-student` |
| Report cards | generate/finalize/override/status, student/staff report card endpoints |

### Wiring maturity

Fully layered (`data → domain interface/impl → presentation ViewModel → DI`): Students, Access,
Academics, AcademicSetup, Staff, Parents, Assessment, Attendance, Finance, Auth. Note that most
`domain/*Repository` interfaces are thin pass-throughs exposing data-layer DTOs.

Flattened but wired (API + repository + screen + ViewModel in fewer files): Branches, GradeScales,
Settings/Assets, Calendar, Communication/NotificationCenter/NotifyAdmin, Broadcast, Reports,
Library, Support, Legal, Onboarding, DashboardSummary.

Weak/orphaned: `TeacherScoreScreen.kt`, `BulkScoreScreen.kt` (no call sites); `ApiConnectionCheck.kt`
(developer smoke test, no call sites); some default interface methods throw `error("... unavailable")`
but are overridden by concrete APIs. `.bak` files and `backups/` are not compiled.

### Tests

27 `commonTest` files: response compression, access rules, theme/brand colors, recaptcha policy and
protocol, assessment validation/config/workbook, attendance API/grouping/offline queue/calendar,
broadcast domain/draft/template variables, assets, legal, notify-admin, support, grade-scale
validation, onboarding guide, phase-4 request bodies, report cards. There are **no UI tests** and
**no live/contract integration tests**. Android/iOS host tests are placeholders (`3 == 1 + 2`).

---

## 5. Web surface and gap analysis

The web app's `navigation.ts` has 45 nav items plus detail routes; all are registered in the router.
Its generated client covers 40+ controller groups. The mobile app covers the core workflows but is
missing entire domains.

| Domain | Mobile | Web / backend surface missing on mobile |
|---|---|---|
| Subscription & entitlements | **None** | `/subscription/current`, `/plans`, `/resources`, `/payments`, `/providers`, `POST /subscription/checkout`, `POST /subscription/payments/{reference}/verify`; plan/entitlement gating; payment callback result handling |
| Payment settings (new) | **None** | `GET\|PUT /finance/payment-settings`, `GET\|PUT /finance/school-currency`, `GET /finance/payment-instructions`, `POST /finance/manual-payments` (multipart), `GET /finance/manual-payments/{id}/receipt`, `POST /finance/transactions/{id}/reject-manual`, extended `GET /finance/transactions` with `status`, `sortBy`, `direction` |
| Parent self-service | `/parents/me/children` only | `/me/timetable`, `/me/assessments`, `/me/invigilation`, `/children/{id}/timetable`, `/children/{id}/assessments`, `/parents/me/assignments[/{id}]`, public timetable/assessments, `/schedule-public-settings` |
| Forms & custom fields | None | `/forms` (14 ops), `/forms/{id}/submissions` (4 ops), `/custom-fields/user-registration`, `/custom-fields/student-onboarding` |
| Assignments | None | `/assignments` CRUD, publish/archive/roster/stats/tracking, `/assignments/reports/overview` |
| 2FA / security | None | `/auth/2fa/status|setup|confirm|recovery-codes|disable|login`, `POST /auth/change-password` |
| Tenant lifecycle | None | `/organizations/me/exports*`, deletion-request/cancel |
| Recaptcha settings | None | `GET\|PUT /organizations/recaptcha` |
| Timetable authoring | None | `/timetables` (15 ops), `/timetable-periods` (5), `/venues` (5) |
| Assessment authoring | Grading/config only | Assessment versions, sessions, candidates, invigilators, changes (~20 ops) |
| Notification unread count | Not seen | `GET /notifications/unread-count` |
| Legal startup gate | Legal screen exists, not enforced at startup | Web `LegalGate` uses `GET /legal/requirements` before app usage |
| Entitlement gating | None | Web `useSchoolEntitlements`, active-subscription-only gate, `PlanGate`/`SubscriptionRestrictedPage` |

### New backend endpoints that must be wired (exact list)

These are the endpoints added by the recent Stage-5 / finance work; the mobile app has no references
to any of them:

```
GET    /subscription/current
GET    /subscription/plans
GET    /subscription/resources
GET    /subscription/payments
GET    /subscription/providers
POST   /subscription/checkout
POST   /subscription/payments/{reference}/verify

GET    /finance/payment-settings
PUT    /finance/payment-settings
GET    /finance/school-currency
PUT    /finance/school-currency
GET    /finance/payment-instructions
POST   /finance/manual-payments                       (multipart: reference + receipt file)
GET    /finance/manual-payments/{transactionId}/receipt
POST   /finance/transactions/{transactionId}/reject-manual
GET    /finance/transactions                          (new params: status, sortBy, direction)
```

Notes:
- The school callback page (`/{slug}/subscription/callback`) is a browser redirect target and does
  not need a mobile screen; the mobile app can show the result by polling `/subscription/payments`
  and calling the verify fallback when a payment is `PENDING`.
- `/finance/transactions/initialize` already exists on mobile; its backend now sends the school's
  currency to Paystack, so mobile display must read the school currency from
  `/finance/school-currency` or `/organizations/me` branding config.

---

## 6. Structural issues to address before adding features

1. **iOS DI/session is likely broken.** `initKoin(...)` is called only from Android `MainActivity`.
   There is no iOS `SessionStore` implementation and no iOS `initKoin` call; the first
   `koinInject`/`koinViewModel` on iOS would fail. (Confirmed: no `initKoin`/`SessionStore` in `iosMain`.)
2. **Hardcoded API base.** `SchoolApiConfig.BASE_URL = "https://empuci.duckdns.org"` with a
   dev-only comment. Needs build configuration and production HTTPS, like the web env variable.
3. **Boolean navigation.** `DashboardRoute` uses `if/else` flags with a single `BackHandler` for
   Students. Adding subscription, payment settings, forms, timetables, and parent screens will make
   this fragile. Move to a typed NavGraph/router with proper back-stack and deep links.
4. **Contract drift.** Web regenerates its client from OpenAPI; mobile hand-writes DTOs and keeps a
   hand-maintained `EndpointAccess.kt`. There is no visible parity check against the backend.
5. **Platform gaps on iOS.** Bulk student import/export and bulk-grade Excel file picking are
   Android-only; `AppNightMode.ios.kt` is a no-op; iOS launch screen follows system light/dark.
6. **Test coverage.** Logic-only tests; no UI tests, no live/contract tests; platform host tests are placeholders.
7. **Repo noise.** `.bak` files, `backups/`, orphan screens, developer-only `ApiConnectionCheck`.

---

## 7. Implementation plan

### Phase 0 — Foundation (do first)

Goal: make both platforms start reliably and make the project safe to extend.

- Implement an iOS `SessionStore` and call `initKoin` from the iOS host.
- Move `SchoolApiConfig.BASE_URL` into build configuration (per-flavor/env), keep HTTPS for production.
- Decide and introduce a typed navigation graph; migrate the 18 existing modules before adding new ones.
- Add an endpoint-contract parity check: generate/validate `EndpointAccess.kt` from backend OpenAPI
  and add Ktor-mock tests for the new API classes.
- Remove/relocate orphan screens, `.bak` files, and `backups/` from compiled source sets.

Acceptance: app launches and logs in on Android and iOS; API host configurable; all 18 existing modules reachable with correct back navigation; contract test task passes.

### Phase 1 — Subscription + payment settings (highest value; start here after Phase 0)

Goal: close the newest gap and match the web app's Stage-5/finance behavior.

1. Create `feature/subscription/` with:
   - `SubscriptionApi` for the 7 `/subscription/*` endpoints above.
   - `SubscriptionRepository` + impl, `SubscriptionViewModel`, `SubscriptionRoute` screen showing
     current plan, status, plans, resources/limits, payment history, and a checkout flow.
   - Poll payments when `PENDING`; call the verify fallback once per load.
2. Add `SubscriptionGate` to the shared UI: read `/subscription/current`, deny gated modules when
   the subscription is not active, mirroring the backend's active-subscription-only rule.
   Keep it subscription-status-only (no per-feature flag filtering while active).
3. Extend `feature/finance/data/FinanceApi.kt` with the 9 payment-settings/currency/manual-payment endpoints:
   - multipart upload using Ktor `submitFormWithBinaryData` for `POST /finance/manual-payments`;
   - bytes response for proof viewer (`GET /finance/manual-payments/{id}/receipt`);
   - `status`, `sortBy`, `direction` params on `transactions(...)`.
4. Add `PaymentSettingsRoute` (bank/routing details free text, provider + Paystack keys, base currency)
   and wire it only for users with `SCHOOL_SETTINGS_UPDATE`; add parent-facing transfer instructions
   and "Pay by transfer" + receipt upload to the finance/bills screen.
5. Add approve/reject actions to the finance payments screen (approve already exists as verify-manual).
6. Tests: Ktor-mock tests for each new API call (including multipart and query params), gate tests
   for active/inactive subscription, and UI tests for the new routes.

Acceptance: a school owner can view/change currency and payment settings on mobile, start a
subscription checkout, see settlement via polling/fallback; an accountant can upload/view proof and
approve/reject a transfer; inactive subscriptions cannot access these screens.

### Phase 2 — Parent mobile experience

Goal: make the phone useful for parents, not only staff.

- Wire `/me/timetable`, `/me/assessments`, `/me/invigilation`, `/children/{id}/timetable`,
  `/children/{id}/assessments`, `/parents/me/assignments` + detail.
- Add child selector, timetable/assessment views, and public-schedule settings where permitted.
- Add `LegalGate` startup enforcement from `/legal/requirements`.

### Phase 3 — Teacher authoring on mobile

- Assignments module (CRUD, publish/archive, roster/stats/tracking, reports overview).
- Timetable authoring: `/timetables`, `/timetable-periods`, `/venues`.
- Assessment authoring: versions, sessions, candidates, invigilators, changes.
- Forms: form list/fill/submit, submissions, custom fields.

### Phase 4 — Security & admin completeness

- 2FA setup/confirm/disable/recovery codes and 2FA login challenge.
- Tenant export/deletion, recaptcha settings, `/notifications/unread-count`.
- Full role-presets/effective-roles parity.

### Phase 5 — Quality & parity

- Generate mobile DTOs/API clients from the backend OpenAPI instead of hand-maintaining them.
- UI tests, live contract tests, iOS parity for file pickers, remove dev-only leftovers.

---

## 8. Where to take off from here

1. Confirm the two Phase-0 blockers (iOS Koin/session and configurable API host) — they are small but
   prevent trusting any new feature on iOS.
2. Then implement Phase 1 with the exact endpoint list in section 5. This is the most valuable work
   because it is the newest and completely missing on mobile.
3. Reuse the web app as the behavioral reference (`school-os-frontend/src/lib/api/subscription.ts`,
   `payment-settings.ts`, `features/subscription/*`, `features/settings/payment-settings-page.tsx`,
   `features/finance/*`) and the backend OpenAPI spec as the contract source.

Key reference files:
- Mobile: `shared/src/commonMain/kotlin/com/empuci/schoolmgt/App.kt`, `di/AppModule.kt`,
  `core/network/AuthenticatedSchoolApiClient.kt`, `core/security/EndpointAccess.kt`,
  `feature/finance/data/FinanceApi.kt`, `feature/dashboard/presentation/DashboardScreen.kt`.
- Web: `src/app/navigation.ts`, `src/app/router.tsx`, `src/lib/api/generated/endpoints/*`,
  `src/lib/api/subscription.ts`, `src/lib/api/payment-settings.ts`.
- Backend: `modules/subscriptionbilling/controller/TenantSubscriptionController.java`,
  `modules/finance/controller/SchoolPaymentSettingsController.java`,
  `modules/finance/controller/FinanceController.java`, `openapi/openapi.yaml`.

---

## 9. Structural remediation status (completed before feature work)

All seven structural issues from section 6 were addressed before starting Phase 1:

1. **iOS DI/session** — added `IosSessionStore` (multiplatform-settings backed) and moved
   API configuration + `initKoin` into the iOS host (`MainViewController.kt`). A Keychain-backed
   session store is still recommended before production, but the app now starts and restores
   sessions on iOS.
2. **API base configuration** — `SchoolApiConfig` is now configured at startup by each host:
   Android `BuildConfig.API_BASE_URL` from `-PschoolApiBaseUrl` (gradle.properties default),
   iOS `API_BASE_URL` from Info.plist. HTTPS-only validation was added.
3. **Typed navigation** — introduced `core/navigation/AppRoute.kt` (sealed route set with stable
   keys and module-id mapping). `DashboardRoute` now holds one saved route key instead of 20
   booleans, with a single generic `BackHandler`.
4. **Contract drift** — added `scripts/check_endpoint_contract.py` and wired it into
   `:shared:check` as `checkEndpointContract`. It verifies all 195 `EndpointAccess` rules
   against the web app's generated OpenAPI contract. Added Ktor-mock `AuthApiContractTest`.
5. **iOS platform gaps** — added `IosDocumentPicker` (UIDocumentPicker + security-scoped file
   read) and wired it into bulk student and bulk grade iOS screens, so **file import** now works
   on iOS. File export/template saving remains Android-only (documented in the UI) because the
   `NSData`/`NSOutputStream` Kotlin/Native APIs no longer expose the previous constructors.
   `AppNightMode.ios.kt` now applies the chosen mode to app windows after launch; the launch
   screen itself remains OS-controlled on iOS.
6. **Tests** — host tests now assert real shared logic instead of `3 == 1 + 2`; added
   `SchoolApiConfigTest`, `AppRouteTest`, and the Ktor-mock `AuthApiContractTest`.
   Android host suite: **88 tests, 0 failures, 0 errors**.
7. **Repo noise** — `.gitignore` now excludes `*.bak`; Gradle source sets explicitly exclude
   `.bak` files and the three orphan screens (`TeacherScoreScreen`, `BulkScoreScreen`,
   `ApiConnectionCheck`) from compilation. `backups/` was already ignored.

Verification after remediation:
`:shared:check`, `:androidApp:assembleDebug`, and `:shared:compileKotlinIosSimulatorArm64` all pass.

---

## 10. Phase 1 implementation status (completed)

The subscription/payment-settings gap is now implemented on mobile:

- `feature/subscription/` — models, API (all 7 `/subscription/*` endpoints), repository, ViewModel,
  `SubscriptionRoute` (current plan, plans, resources, payment history, in-app checkout), and
  `SubscriptionGate`. The gate is applied around `DashboardRoute` in `App.kt`, so the whole
  school workspace is closed while the organization has no usable subscription.
  PENDING payments are polled every five seconds (up to five minutes) with the backend
  verify fallback, and the checkout is hosted inside the app (Android WebView; iOS stays
  in-app with a status check) instead of redirecting to an external browser.
- `feature/finance/` — `FinanceApi`/`FinanceRepository` now cover
  `GET|PUT /finance/payment-settings`, `GET|PUT /finance/school-currency`,
  `GET /finance/payment-instructions`, `POST /finance/manual-payments` (multipart receipt built
  manually for KMP), `GET /finance/manual-payments/{id}/receipt`, and
  `POST /finance/transactions/{id}/reject-manual`. `GET /finance/transactions` now sends
  `status`, `sortBy`, and `direction`.
- Finance UI — status filter and sort controls on Payments, "Pay by bank transfer" with receipt
  picker on Bills, reject action and uploaded-proof viewer on payment details, a Payment settings
  tab with free-form bank/routing details and base currency, and money formatting driven by the
  school's configured currency.
- Navigation — new typed routes `PaymentSettings` and `Subscription`, exposed as dashboard modules
  with RBAC probes.
- Tests — Ktor-mock coverage for subscription endpoints and payment-settings/currency/filter/
  multipart calls. Contract check now validates 210 endpoint rules; Android host suite is
  **93 tests, 0 failures, 0 errors**.

Verification: `:shared:check :androidApp:assembleDebug :shared:compileKotlinIosSimulatorArm64`
→ **BUILD SUCCESSFUL**.

Note: the backend contract is newer than `school-os-frontend/openapi/derived.json`. The contract
checker keeps an explicit allowlist of the 15 new endpoints until the OpenAPI export is refreshed.

Next: install the debug APK on a connected Android device via `adb` and exercise the flows.

---

## 11. Additional gap discoveries (web -> mobile parity audit, 2026-12-04)

This section extends sections 5-8 after Phase 1 and Phase 2 were implemented on mobile (see sections 9-10 and local commits up to `e85e6d6`). It is based on a fresh comparison of `school-os-frontend/src/app/navigation.ts` + `router.tsx` + feature folders against current mobile routes/features.

### Status snapshot (already closed / partially closed)

- **Closed on mobile:** subscription/current plan/payments/resources/checkout/verify + `SubscriptionGate` (Phase 1); payment settings/currency/manual transfer proof/reject/transaction filters (Phase 1); parent schedule/assessments/assignments + public schedule settings + `LegalGate` (Phase 2).
- **Partially present:** communication exists as one combined screen (`Announcements/Messages/Alerts/History`) but does not match web split surfaces/behavior; assets/files exist inside Settings (`AssetLibrary`) but not as a dedicated Files module; report cards exist (review/PDF) but report-card designer is missing; profile exists as a basic screen but not web "My profile" + "Security".

### Newly discovered / under-specified gaps

| Domain | Web surface (reference) | Mobile status | Gap / notes |
|---|---|---|---|
| Gate & student safety (staff) | `/gate` (`features/gate/gate-page.tsx`, `lib/api/gate.ts`): dashboard/campus roster/late/early/activity/reports/scanner/settings; arrival/departure recording; pickup credential verify/release/exceptional release; pickup/reconciliation reports + CSV export; student ID card scan/photo flows (`lib/api/student-id-cards.ts`) | **Missing** | Entire module absent (no routes/API/permission wiring for gate ops). Needs `/gate/*` + `/gate/student-cards/*`, camera/barcode scan UX, pickup verification/release, reports, branch-scoped settings. High value but mobile-specific (camera/scanner/QR). |
| Child safety & pickup (parent portal) | `/child-safety` (`features/parents/child-safety-page.tsx`) using parent gate summary/timeline/authorizations/photo endpoints | **Missing** | Parent portal has children/schedule/assignments/finance but no movement timeline, pickup authorizations, or gate photo/status. Depends on gate contracts + parent-portal scope rules. |
| Organization overview | `/organization-overview` (`features/dashboard/organization-dashboard-page.tsx`, `ORGANIZATION_DASHBOARD_VIEW`) cross-campus stats/setup/attention slices | **Missing as screen** | `EndpointAccess` already has `GET /dashboard/organization-overview` and `PermissionCatalog` has `ORGANIZATION_DASHBOARD_VIEW`, but no mobile API/screen/route/module. Low-risk, high-value owner view. |
| Account profile & security | `/account/profile`, `/account/security` (`features/settings/profile-page.tsx`, `security-page.tsx`, `lib/api/two-factor.ts`, `lib/api/school-recaptcha.ts`): identity/roles/permissions view, 2FA setup/confirm/disable/recovery codes, 2FA login challenge, change-password/security UX, recaptcha settings | **Missing / partial** | Mobile has basic profile screen only. Missing 2FA (`/auth/2fa/*` + login challenge), recovery-code UX, change-password flow, and recaptcha settings (`/organizations/recaptcha`). |
| Communication parity | Web splits News (`/communication/news`), Announcements/Broadcasts (`/communication/broadcasts`), Messages (`/communication/messages`), Notifications (`/notifications`) with distinct permissions/entitlements/workflows | **Partial** | Mobile combines announcements/messages/alerts/history in `CommunicationScreen`; broadcast is separate. Gaps: no dedicated News surface; no unread-count badge (`GET /notifications/unread-count`); message thread/detail and announcement publish/archive/detail parity need verification; notification preferences/manage parity incomplete. |
| Files / asset management | `/files` (`features/files/files-page.tsx`) dedicated list/filter/upload/usage/delete/preview module | **Partial** | Mobile `AssetLibraryScreen` is settings-only, not a first-class module/nav entry; verify search/filter/category/quota/delete-constraint parity. |
| Report card designer | `/report-card-designer` (`features/report-cards/designer/*`, ~49 files): template selection/customization/assignment, signatories, fee policy, assessment/skill/remark/trait config | **Missing** | Mobile can review/generate/finalize/download report cards but cannot design/assign templates. Large admin feature. |
| Forms & custom fields | `/forms` + builder/fill/submissions (`features/forms/*`), `/admin/custom-fields` (`custom-fields-settings-page.tsx`) | **Missing** | No mobile routes/APIs/screens. Needs form list/builder (admin), fill/submit (user), submissions review, custom-field config for user-registration/student-onboarding. |
| Student ID cards / scan artifacts | `lib/api/student-id-cards.ts` (issue/view/revoke/status/settings, scan, profile photo upload/remove) used by gate/student flows | **Missing** | No mobile API/UI. Natural companion to gate module; also useful from student profile. |
| Tenant lifecycle / data rights | Tenant export/deletion (`lib/api/tenant-lifecycle.ts`) plus legal/privacy flows | **Partial** | Legal data-request exists on mobile; tenant export/deletion request/cancel/download handling missing. |
| Parent portal depth | Web has child-safety, child schedule, child assignments, parent-specific navigation | **Partial** | Mobile now has schedule/assignments; still missing child safety/pickup and parent-specific notification/message refinements. |
| Public web-only surfaces | Public timetable/assessments/policies/privacy-request/register/impersonate pages | **N/A (mostly)** | Not primary mobile-app targets except deep links; public policy/privacy links may still be useful from login/legal screens. |

### Suggested phase adjustments (next)

- **Phase 3 - Comeback:** CLOSED/SEALED (2026-12-04, local commits `8b1fb4a`..`d16638c` + seal commit). See section 12.
- **Phase 4 (security/admin completeness, expand):** CLOSED/SEALED (2026-12-04, local commits on `main`). See section 13.
- **Phase 5 (operations/safety, new):** Gate & student safety staff module + child-safety parent module + student ID card issuance/scan/pickup credentials (mobile camera/scanner + secure QR/token handling). Separate phase due to distinct operational domain.
- **Phase 6 (admin/design parity, new):** Report card designer, custom-fields admin, richer form builder/submission management, deeper communication/news parity, remaining web-only admin surfaces.

---

## 13. Phase 4 closure (2026-12-04, sealed)

Phase 4 (security/admin completeness) is closed for mobile MVP parity.

### Delivered
- **Auth 2FA login challenge:** mobile login now handles `requiresTwoFactor` challenge responses and completes login via `/auth/2fa/login` (code/recovery-code step in login screen).
- **Account security screen:** change password (`/auth/change-password`) + 2FA status/setup/confirm/disable/recovery-code regeneration (`/auth/2fa/*`) from Profile > Security.
- **Data & privacy screen:** school data export request/list (`/organizations/me/exports`), school deletion request/cancel (`/organizations/me/deletion-request|deletion-cancel`), and reCAPTCHA settings (`/organizations/recaptcha`) from Profile > Data & privacy.
- **Files module parity:** existing asset library exposed as first-class `Files` module/route (`/assets`).
- **Organization overview:** read-only org-wide overview screen (`/dashboard/organization-overview`).
- **Access/contract wiring:** routes/dashboard wiring/DI updated; EndpointAccess/PermissionCatalog updated (incl. `SCHOOL_EXPORT`, `SCHOOL_DELETE`); contract allowlist updated.

### Seal validation (local)
- `python scripts/check_endpoint_contract.py` ✅ (311 rules match OpenAPI contract)
- `./gradlew :shared:compileAndroidMain` ✅
- `./gradlew :shared:check :androidApp:assembleDebug` ✅ (BUILD SUCCESSFUL)
- Local debug install + device smoke (`http://192.168.1.5:8080`, ADB device `adb-1404945547016880-ONow6z._adb-tls-connect._tcp`): Profile shows Security/Data & privacy entries; Security screen loaded and displayed live 2FA status.

### Known residuals (post-Phase-4 backlog)
- Notification unread-count badge (`/notifications/unread-count`) not added (no backend endpoint found in current API source).
- Profile parity is still MVP (no full identity/roles/permissions detail redesign beyond existing profile + new security/data screens).
- Tenant export download is not implemented as in-app file download/share flow (list/request only).
- No in-app QR rendering for otpauth URI (secret/URI shown for manual entry).
- Full owner+parent regression pass and production APK smoke still recommended before release.

### Release/build note
- Production-URL debug APK rebuilt by `:androidApp:assembleDebug` (no `-PschoolApiBaseUrl` override). Device currently has a local-test APK installed (`-PschoolApiBaseUrl=http://192.168.1.5:8080`) from smoke testing. No push performed.

---

## 12. Phase 3 closure (2026-12-04, sealed)

Phase 3 (teacher authoring comeback) is closed for mobile MVP parity.

### Delivered
- **Assignments authoring MVP + hardening** (`a1bbff7`, `ff53119`, `8f4d4ff`): list/search/status/load-more, detail/create/edit/publish/archive, multi-section target selection, attachment upload/remove in draft, staff attachment preview, roster search/status/load-more, completion/score/feedback.
- **Timetable authoring MVP** (`8b7387e` + seal hardening): venues/periods/timetables (`/venues`, `/timetable-periods`, `/timetables`) with version/entry create-delete/publish flows; teacher selection uses staff picker (no raw UUID entry).
- **Forms/custom-fields MVP** (`0a742ac`): forms list/available/fill/submit, submissions view, publish/close actions, custom-fields read view for user-registration/student-onboarding.
- **Assessment scheduling MVP** (`d16638c` + seal hardening): list/create assessment, versions create/validate/publish, sessions create/delete, candidates add/remove, invigilators add/remove, change history view; session/term/subject selection uses dropdowns from loaded refs.
- **Access/contract wiring:** typed routes + dashboard module entries + Koin DI; `EndpointAccess`/`PermissionCatalog`/`AccessRules` updated; OpenAPI contract allowlist kept in sync (`python scripts/check_endpoint_contract.py` => 304 rules match).

### Seal validation (local)
- `python scripts/check_endpoint_contract.py` ✅ (304 rules match OpenAPI contract)
- `./gradlew :shared:check :androidApp:assembleDebug` ✅ (BUILD SUCCESSFUL; Android host tests passed after adding missing FORM_* permission catalog entries)
- `./gradlew :shared:compileKotlinIosSimulatorArm64` ✅
- Local debug install + device smoke (`http://192.168.1.5:8080`, ADB device `adb-1404945547016880-ONow6z._adb-tls-connect._tcp`): Assignments, Timetable authoring, Forms, Assessment scheduling screens opened and loaded.

### Known residuals (post-Phase-3 backlog, not blocking closure)
- Assessment authoring: edit/delete assessment, session edit/bulk UI, venue picker, candidate/invigilator people pickers (currently ID entry), candidate auto-population UX.
- Timetable: entry edit/bulk UI, venue/period edit forms, richer section/class constraints UX.
- Forms: full builder/field CRUD/reorder/options, rich field validation/types, submission export/detail UX, custom-field editing.
- Assignments: student-specific target picker, richer date/marks pickers.
- Full owner+parent regression pass on local backend and post-seal production APK smoke are still recommended before release.

### Release/build note
- Production-URL debug APK rebuilt by `./gradlew :androidApp:assembleDebug` (no `-PschoolApiBaseUrl` override). Do not push unless explicitly asked.


### Evidence (primary references)

- Web nav/routes: `school-os-frontend/src/app/navigation.ts`, `school-os-frontend/src/app/router.tsx`
- Gate: `school-os-frontend/src/features/gate/gate-page.tsx`, `school-os-frontend/src/lib/api/gate.ts`, `school-os-frontend/src/lib/api/student-id-cards.ts`
- Child safety: `school-os-frontend/src/features/parents/child-safety-page.tsx`
- Org overview: `school-os-frontend/src/features/dashboard/organization-dashboard-page.tsx`
- Account/security: `school-os-frontend/src/features/settings/profile-page.tsx`, `school-os-frontend/src/features/settings/security-page.tsx`, `school-os-frontend/src/lib/api/two-factor.ts`, `school-os-frontend/src/lib/api/school-recaptcha.ts`, `school-os-frontend/src/lib/api/tenant-lifecycle.ts`
- Communication/forms/files: `school-os-frontend/src/features/communication/*`, `school-os-frontend/src/features/forms/*`, `school-os-frontend/src/features/files/*`
- Report card designer: `school-os-frontend/src/features/report-cards/designer/*`
- Mobile current surface: `school-os-mobile-app/shared/src/commonMain/kotlin/com/empuci/schoolmgt/core/navigation/AppRoute.kt`, `school-os-mobile-app/shared/src/commonMain/kotlin/com/empuci/schoolmgt/feature/dashboard/presentation/DashboardScreen.kt`, `school-os-mobile-app/shared/src/commonMain/kotlin/com/empuci/schoolmgt/feature/communication/*`, `school-os-mobile-app/shared/src/commonMain/kotlin/com/empuci/schoolmgt/feature/settings/AssetLibraryScreen.kt`, `school-os-mobile-app/shared/src/commonMain/kotlin/com/empuci/schoolmgt/feature/reportcards/*`

---

## 14. Phase 5 closure (2026-12-05, sealed)

Phase 5 (operations/safety) is closed for mobile MVP parity. It covers the gate staff workspace,
the parent child-safety workspace, and student ID card workflows.

### Delivered
- **Gate staff module** (`feature/gate/`): API + screen + ViewModel for the dashboard/counters,
  on-campus roster (search + paging), manual arrival/departure recording, activity history,
  late arrivals, pickup and reconciliation reports, per-branch gate settings, pickup credential
  verify/release/exceptional release, and student ID card scan/issue/reprint/revoke/design.
  Every operation is branch-scoped via `X-Active-Branch` and gated by the real backend permission
  (`GATE_*`, `PICKUP_*`, `SCHOOL_SETTINGS_*`, `STUDENT_*`); the UI hides tabs the user cannot call.
  Pickup codes/secrets are never persisted; the secret must be re-entered for release.
- **Parent child-safety module** (`feature/childsafety/`): cross-branch child picker
  (`/parents/me/children/summary`), today's presence, movement timeline, pickup authorizations
  (SELF/DELEGATED, 1–30 days) with one-time code + QR (`PICKUP:<code>:<secret>`) shown once, and
  cancellation. Uses `SchoolRequestScope.ORGANIZATION` so a parent's children on other campuses
  remain visible.
- **Access/contract wiring**: typed routes `Gate` / `ChildSafety`, dashboard modules and drawer
  entries, Koin registrations, ten new `GATE`/`PICKUP` permission codes, 28 endpoint rules, and
  allowlist entries for the stale OpenAPI export (`python scripts/check_endpoint_contract.py`
  now validates **339** rules).
- **Tests**: six Ktor-mock/logic tests covering gate query filters, mutation paths, pickup/card
  endpoints, parent paths/authorization QR, QR payload helpers and request body field names.

### Seal validation (local)
- `python scripts/check_endpoint_contract.py` ✅ (339 rules)
- `./gradlew :shared:check` ✅ (all host tests pass)
- `./gradlew :shared:compileAndroidMain` ✅
- `./gradlew :androidApp:assembleDebug` ✅ and `./gradlew :shared:compileKotlinIosSimulatorArm64` ✅

### Known residuals (post-Phase-5 backlog, not blocking closure)
- **Camera/barcode scanning is not implemented.** The scanner tab accepts a pasted QR value
  (`SCHOOL-OS-ID:<token>`, legacy `GATE:<student id>`, `PICKUP:<code>:<secret>`); adding CameraX /
  ML Kit (Android) and AVFoundation (iOS) with camera permissions is a follow-up.
- Gate photos (`/gate/campus/{id}/photo`, `/parents/me/gate/children/{id}/photo`) and card
  signatory assets are not rendered; list rows show names/admission numbers instead.
- CSV export for gate activity/pickup reports is web-only in this MVP.
- "Exceptional release policy" is read-only (`STAFF_ONLY` is sent on save); the gate settings
  screen exposes the other documented fields.
- Parent authorization cancel reason is sent as `null`; no dedicated UI field in this MVP.
- A real-device smoke against a running backend is still recommended before release (no ADB
  device was attached during this seal). Production-URL debug APK rebuilt by `:androidApp:assembleDebug`;
  no push performed.


## 15. Phase 6 started (2026-12-05, in progress)

Phase 6 target (per section 11): admin/design parity (report card designer, custom-fields admin, richer form builder/submission management, deeper communication/news parity, remaining web-only admin surfaces).

### Delivered so far (Phase 6A slice)
- **Forms admin parity** (`feature/forms/`): create/update/delete forms, add/toggle fields, submission detail view, and submission CSV export (text preview) wired to existing backend endpoints.
- Added endpoint rules/allowlist for form delete/field/export endpoints; contract check passes (346 rules).

### Next Phase 6 slices
- Richer form builder (field reorder/options/edit, form settings), form-submission UX polish.
- Custom-fields admin (backend currently exposes read-only custom-field endpoints; confirm CRUD contract before UI).
- Report card designer / deeper communication-news parity / remaining admin-only web surfaces (large; split into sub-phases).
