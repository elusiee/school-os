# Mobile Gap Analysis (`school-os-api` -> `school-os-frontend` -> `school-os-mobile-app`)

**Last Updated:** 2026-12-19 (previous baseline: 2026-12-07)  
**Scope:** `school-os-mobile-app` (KMP shared/Android/iOS) compared against `school-os-api` (112 controllers, 748 endpoints, Flyway tenant V1–V99 / admin V1–V27) and `school-os-frontend` (React 19 / TanStack Router / TanStack Query).  
**Purpose:** Approved implementation direction & dependency-aware roadmap for mobile parity work.  
**Status:** **Phases 1–5 DONE (core, wired UI & optional UI polish); Phase 6 automated checks DONE (Android compile, host unit tests & endpoint contract all green).** Remaining: manual/live-backend QA matrix and macOS iOS Xcode/Keychain build check. No backend/frontend edits, commits, pushes, or deploys performed.

---

## 0. Confirmed Decisions & Scope Guardrails (2026-12-19)

- **Workflow-driven parity only:** Do **not** integrate endpoints merely to boost coverage. Every integration must support a meaningful mobile workflow and respect backend authorization and scoping rules.
- **Preserve previously completed work:** Items completed in the 2026-12-07 baseline remain marked **Completed** and are **not** reintroduced as open tasks (only concrete verified regressions/bugs or genuinely missing residual workflows are tracked).
- **Careers scope:** Integrate **school-side Recruitment & Onboarding ONLY** (Vacancies, Applications, Interviews, Evaluations, Offers, Onboarding), respecting `X-Recruitment-Scope` (`CURRENT_BRANCH` \| `ALL_CAMPUSES`), Careers pagination (`{ items, page, size, totalItems, totalPages }`), and RBAC permissions. **Keep the separate Candidate Portal (`/api/v1/careers/**`) web-only** — do not add candidate authentication or candidate-facing UI to this app.
- **Report Cards scope:** Integrate **Fee Clearance policy & student access checks**, **Signatories management**, **Signature & stamp support**, **Structured report rendering**, and **Report-card preview** first. **Defer the full Template Designer**; keep existing Lite functionality where appropriate.
- **Read-only outside mobile:** Do not modify `school-os-api` or `school-os-frontend`.

---

## 1. Status of Previous 2026-12-07 Gaps (Preserved — Completed vs. Open Residuals)

| Old Gap | Area | Status | Notes (2026-12-19 Verification) |
|---|---|---|---|
| **Gap 1** | Report Card Designer (Lite) | **Completed (Lite)** — *Full designer deferred* | Lite template list/activate/deactivate/assignments already delivered in `ReportCardsRoute.kt`. Full visual designer is **deferred** by decision. New V66/V70–V71/render work is tracked in **Phase 4**. |
| **Gap 2** | Custom Fields admin parity | **DONE** | Dedicated Custom Fields menu/route (`FormsRoute(initialTab = 2)`), User-create dynamic fields (`AccessAdminScreen`), Student create/edit (`StudentEditorScreen` -> `student-onboarding`), and Staff create (`StaffScreen` -> `user-registration`) are all wired. |
| **Gap 3** | Access Admin split | **Completed** | `AccessAdminRoute(initialTab)` covers Users (tab 0), Create (tab 1), Assign (tab 2), Roles (tab 3) with `AppRoute.AccessAdmin` and `AppRoute.Roles`. No further split scheduled unless requested. |
| **Gap 4** | Finance workflow parity | **DONE** | Fees, Bills, Payments, Reports (with status drilldown buttons into Payments matching `FinancialReportResponse`), Settings tabs, `PaymentSettings` initial tab, server `receipt/print` call, dynamic `s.currency.code`, and `POST /finance/transactions/verify/{reference}` (`"Verify online payment"`) are all wired. |
| **Gap 5** | Communication IA parity | **DONE** | `Broadcast`, `Communication`, `NotifyAdmin`, and `SchoolOSDashboardHome.kt` `destinations` (`NEWS_MODULE`, `MESSAGES_MODULE`, `NOTIFICATIONS_MODULE`) are all wired. |
| **Gap 6** | Parent workspace / My children | **DONE** | `MyChildrenScreen.kt`, `ChildScheduleAndAssignmentsScreens.kt`, `ParentPortalScreen.kt`, `ChildSafetyScreen.kt`, `AppRoute.fromModuleId`, and UTF-8 `·` encoding fixes are all done. |
| **Gap 7** | Student detail depth | **DONE** | Profile photo, ID card, enrollment history, edit, archive/restore, lazy Finance/Bills, lazy **Attendance**, lazy **Gate & safety**, and lazy **Report card preview** (fee-clearance check + `StructuredReportPreviewCard`) are wired. *(Linked parents/guardians & student documents skipped — no backend student→parents or student documents endpoints exist.)* |
| **Gap 8** | Assignments detail | **DONE** | List/filter/search/detail/create-edit/publish/archive/roster/stats/completion delivered, and attachment preview dialog moved out of `AssignmentDraftCard` so it opens from `AssignmentDetailCard`. |
| **Gap 9** | Timetable / assessment detail | **DONE** | Timetable teacher dropdown populated (`staffInCampus`), stale MVP copy removed, **Validate** button wired, rename timetable + edit entry dialogs wired (fixed `UpdateTimetableRequest`); Assessment scheduling venue/candidate/invigilator raw IDs replaced with live pickers, **Delete** button, and edit assessment + edit session dialogs wired (fixed `UpdateAssessmentRequest`). |
| **Gap 10** | Public schedule access incl. Forms | **DONE** | `PublicScheduleSettingsRoute` already covers Timetable, Forms (`PUT /schedule-public-settings/forms`), and Assessments. |

---

## 2. Architecture Summary (API vs Web vs Mobile)

| Layer | `school-os-api` | `school-os-frontend` | `school-os-mobile-app` |
|---|---|---|---|
| Stack | Java 25, Spring Boot 4.1.1, Dual PostgreSQL (`school_db` V1–V99, `school_admin_db` V1–V27), 3 `SecurityFilterChain`s (tenant, platform admin, careers candidate) | React 19, Vite 8, TS 7, TanStack Router/Query, Axios, Zustand, Orval (partial) + hand-written wrappers | KMP (Android OkHttp + iOS Darwin), Ktor, Koin, Compose Multiplatform, `kotlinx.serialization` |
| Multi-tenancy & headers | `/{schoolSlug}/api/v1/**`, `X-Active-Branch`, `X-Idempotency-Key` (`POST`/`PUT`/`PATCH`), `X-Recruitment-Scope` (`CURRENT_BRANCH` \| `ALL_CAMPUSES` on `/careers/recruitment/**`), `Origin` filter | Dynamic `baseURL` per path, attaches Bearer + `X-Active-Branch` + `X-Idempotency-Key` + `X-Recruitment-Scope`; destroys entire `QueryClient` on school/user/branch change | `SchoolApiConfig.schoolApiUrl`, `AuthenticatedSchoolApiClient` attaches Bearer + `X-Active-Branch` + UUIDv4 `X-Idempotency-Key` + `Origin: http://localhost:5173` + **`X-Recruitment-Scope` (omits `X-Active-Branch` on `ALL_CAMPUSES`)**. |
| Auth & 2FA | Tenant JWT, 2FA TOTP, pre-auth email-first school discovery (`X-Discovery-Token`), separate candidate JWT (`/api/v1/careers/**`) | Memory-only access token, `localStorage` refresh (impersonation in `sessionStorage`), single-flight 401 refresh, 2FA opt-out from 401 logout | `SessionManager` coalesced 401 refresh + stale-context guards. **Android:** AES-256-GCM `AndroidKeyStore`. **iOS:** **`IosKeychainStore` (Keychain, migrates legacy `NSUserDefaults`)**. **`SecurityApi.kt` migrated onto `AuthenticatedSchoolApiClient` with 2FA 401 opt-out.** |
| RBAC & Entitlements | `@authorizationEvaluator.*` + `@RequiresEntitlement` (46 codes) + `@RequiresActiveSubscription` (note: `careers` has no `@RequiresEntitlement` yet) | 180 permission codes (`codes.ts`), `RouteGuard` checks audience + RBAC + active subscription, `useWorkspace` supports UI-only **Role Focus** (`activeAssignmentId`) | `PermissionCatalog.kt` (`CAREER_*`), `EndpointAccess.kt` (354 rules), `ModuleAccess` (`CAREERS_MODULE`), **Role Focus (`activeAssignmentId`) + Parent focus mode, `SchoolApiHttpException.isSubscriptionError`, and non-owner-safe `SubscriptionGate`**. |
| Offline | `POST /attendance/sync` (idempotent batch sync, `operationId` + `expectedRevision`) | Intentionally not wired (mobile-only capability) | Implemented via `AttendanceSyncCoordinator` + `OfflineAttendanceQueue` (**Android encrypted + iOS Keychain**). |
| Pagination | Standard Spring `Page<T>`; Careers uses `{ items, page, size, totalItems, totalPages }` | Handles both shapes | Handles **both** Spring `Page<T>` and `CareersPage<T>` (`items`, `page`, `size`, `totalItems`, `totalPages`). |

---

## 3. New Major Feature Gaps (Not in 2026-12-07 Baseline)

### New Gap 1 — Careers / Recruitment & Onboarding Suite (School-Side) — **Missing, High**
Added across tenant migrations **V73–V94** (13 backend controllers; 7 school-side controllers fully wired in `school-os-frontend` under `/$schoolSlug/careers/recruitment/*`). Mobile already has `CAREER_*` permissions in `PermissionCatalog.kt`, but **zero APIs, routes, or screens** (`/careers` has 0 hits outside `PermissionCatalog.kt`).

- **Backend & Web scope to wire (tenant-authenticated, `X-Recruitment-Scope: CURRENT_BRANCH | ALL_CAMPUSES` on `/careers/recruitment/**`):**
  1. **Vacancies** (`SchoolCareerVacancyController` — `/{schoolSlug}/api/v1/careers/recruitment/vacancies`):
     - `GET /`, `GET /{vacancyId}`, `POST /`, `PUT /{vacancyId}`, `POST /{vacancyId}/publish`, `POST /{vacancyId}/close`, `POST /{vacancyId}/archive`
  2. **Applications** (`SchoolRecruitmentApplicationController` — `/{schoolSlug}/api/v1/careers/recruitment/applications`):
     - `GET /`, `GET /{applicationId}`, `POST /{applicationId}/status`
     - `GET / POST /{applicationId}/notes`
     - `GET / POST /{applicationId}/reviews`
     - `GET /{applicationId}/documents/{documentId}/download` (authenticated blob)
  3. **Interviews** (`SchoolCareerInterviewController` — `/{schoolSlug}/api/v1/careers/recruitment/...`):
     - `GET /interviews`, `GET /applications/{applicationId}/interviews`, `GET /interviews/{interviewId}`
     - `POST /applications/{applicationId}/interviews`
     - `POST /interviews/{interviewId}/{send-invitation,reschedule,cancel,complete}`
  4. **Interview Evaluations & Templates** (`CareerEvaluationController` — `/{schoolSlug}/api/v1/careers/recruitment/...`):
     - `GET / POST /evaluation-templates`, `POST /evaluation-templates/{templateId}/versions`
     - `POST /interviews/{interviewId}/evaluation-assignment`
     - `GET /interviews/{interviewId}/evaluations`
     - `PUT /interviews/{interviewId}/evaluations/me`, `POST /interviews/{interviewId}/evaluations/me/submit`
  5. **Offers** (`SchoolCareerOfferController`, `SchoolCareerOfferActionController`):
     - `GET / POST /careers/recruitment/applications/{applicationId}/offers`
     - `PUT /careers/recruitment/offers/{offerId}`, `POST .../send`, `POST .../revoke`, `GET .../history`
  6. **Onboarding Handoffs & Templates** (`SchoolCareerOnboardingController` — `/{schoolSlug}/api/v1/careers/onboarding`):
     - Handoffs: `GET /`, `GET /{handoffId}`, `GET /{handoffId}/history`, `POST /{handoffId}/items/{itemId}/{status,waive}`, `POST /{handoffId}/{cancel,approve}`
     - Evidence: `GET / POST /{handoffId}/evidence`, `GET /{handoffId}/evidence/{evidenceId}/download`, `POST .../{verify,replace}`, `DELETE .../{evidenceId}`
     - Templates: `GET / POST /templates`, `GET / PUT /templates/{templateId}`, `GET /templates/{templateId}/versions[/{versionId}]`, `POST /templates/{templateId}/{draft,publish}`, categories CRUD + reorder, items CRUD + reorder.
- **Note on Candidate Portal (`/api/v1/careers/**`, tenantless candidate JWT):** **OUT OF SCOPE (web-only by decision).** Do not introduce candidate authentication or candidate-facing UI into this mobile app.
- **Network requirement:** Add `RecruitmentScope` (`CURRENT_BRANCH` \| `ALL_CAMPUSES`) support to `AuthenticatedSchoolApiClient` (omitting `X-Active-Branch` when `ALL_CAMPUSES` is active, matching `WebConfig` `RecruitmentScopeInterceptor`).

---

### New Gap 2 — Report Card Fee Clearance, Signatories/Stamp & Full Designer/Render — **Missing, High**
Added across **V66, V69–V71** and fully wired in `school-os-frontend`. Mobile only has Lite template activation/assignment and basic result generation/finalization.

1. **Fee Clearance Policy & Guard (V70–V71):**
   - `GET / PUT /report-card/access-policy` (`ReportCardFeePolicyController`) — school-owner/admin settings UI.
   - `GET /report-card/results/student/{studentId}/term/{termId}/access` (`ReportCardController`) — check clearance before showing/opening a report card to parents, and handle `REPORT_CARD_FEE_RESTRICTED` error code cleanly (note: `MyChildrenScreen.kt:182` and `ParentDashboardHome.kt:193` already have UI labels for `"Fee clearance required"`, but the mobile API layer never calls `/access-policy` or `.../access`).
2. **Signatories & School Stamp (V66):**
   - `GET /report-card/signatories/me`, `PUT /me/teacher-signature`, `POST /me/teacher-signature/upload`
   - `GET / PUT /report-card/signatories/branch/{branchId}`, `PUT .../signature`, `POST .../signature/upload`, `POST .../{lock,unlock}`
   - `PUT /report-card/signatories/stamp`, `POST /report-card/signatories/stamp/upload`
   - `GET /report-card/signatories/students/{studentId}/terms/{termId}/assets/{assetId}` (authorized asset blob)
3. **Structured Render Data (PDF / Preview):**
   - `GET /report-card/render/students/{studentId}/terms/{termId}` (`ReportCardRenderController`) — currently unused in mobile.
4. **Full Template Designer, Traits & Custom Sections (V69 — DEFERRED by decision):**
   - Keep existing Lite template activation/assignment in `ReportCardsRoute.kt`. Do **not** build the full visual designer, categories/traits/scales editor, or custom sections editor on mobile unless explicitly requested later.
   - *(Reference endpoints, deferred: `/report-card/templates/{id}/config`, `/report-card/assessments/*`, `/report-card/custom-sections/*`.)*

---

### New Gap 3A — Assessment Question Bank — **Missing, Scope Decision Required**

The backend and web Question Bank implementation exists for staff workflows, but the mobile app has no Question Bank API client, data model, route or screen.

- **Backend available:** `/{schoolSlug}/api/v1/question-bank/**` search/detail/version/share/review/archive/import/topic/difficulty/media operations.
- **Web available:** `/academics/question-bank` currently provides permission-gated browse/search/list only. Authoring and governance UI are not complete.
- **Mobile status:** MISSING. No `QUESTION_BANK_*` permission references or Question Bank routes/models/API calls are present.
- **Scope decision:** Keep Question Bank authoring in the existing staff web workflow unless mobile parity is explicitly approved. If approved, begin with read-only search/detail parity and then authoring/sharing/import only after the web contract is complete.
- **Do not implement now:** this audit does not authorize Question Bank mobile work, and no mobile source was changed.
- **Related gap evidence:** backend support is substantial, but real database-backed visibility/import/archive/snapshot verification is incomplete.

---

### New Gap 3B — Assessment Builder and CBT Publication — **Deferred**

The web assessment builder and publication workflow are the Phase 3 mobile-scope boundary. The mobile app has assessment scheduling APIs/screens but no paper-builder or publication UI.

- **Deferred:** mobile Question Bank authoring, paper composition, blueprint selection, immutable snapshot review and CBT publication.
- **Reason:** the approved initial scope prioritizes the authenticated web builder and publication workflow; mobile parity may be considered only after Phase 3 is verified and approved.
- **Backend dependencies for future mobile work:** existing paper save/validate/preview/snapshot APIs, Question Bank approved-version search and assessment publish permissions.

---

### New Gap 3C — Assessment Sittings, Candidate and Device Operations — **Deferred**

The web assessment detail and device operations workflow is the Phase 4 scope boundary. The mobile app does not need candidate, invigilator, device, kiosk or check-in operations until a separate mobile workflow is approved.

- **Deferred:** mobile sitting/candidate roster management, invigilator assignment, examination device inventory, kiosk assignment/recovery and visual check-in UI.
- **Reason:** initial CBT operations are web/invigilator-supervised and must preserve tenant, branch and device-security boundaries.
- **Backend contracts available for later integration:** assessment sessions/candidates/invigilators, check-in, computer status/lease, credential issuance/recovery and secure release.

---

### New Gap 3D — Assessment Marking and Result Moderation — **Deferred**

Phase 6 now defines separate marking, moderation, approval, publication and correction permissions and web operations. Mobile marking is not implemented.

- **Deferred:** marker work queue, subjective marking, moderation return/approval, publication and correction.
- **Reason:** marking is currently a staff web workflow with resource scope and audit requirements; mobile implementation would require a separate approved UX and offline-sync decision.
- **Backend contracts available for later integration:** marking workspace, mark submission, moderation submission/return, approval, publication and correction endpoints.

---

### New Gap 3E — CBT Gradebook Transfer and Reconciliation — **Deferred**

Phase 7 uses the existing StudentScore/gradebook workflow. Mobile gradebook transfer UI is not implemented.

- **Deferred:** transfer status, retry/reconcile controls and transfer audit visibility.
- **Reason:** gradebook entry/submission remains a school web workflow with resource scope and lock protection; mobile parity should reuse the existing score register.
- **Backend contracts available for later integration:** transfer status, eligible transfer, and authorized corrected-result reconciliation endpoints.

---

### New Gap 3 — Missing Endpoints in Already-Built Modules (Backend + Web Wired, Mobile Missing)

| Module | Endpoint(s) Missing in Mobile | Web Usage | Priority |
|---|---|---|---|
| **Students** | `POST /students/{studentId}/archive`, `POST /students/{studentId}/restore` | Archive/restore student lifecycle actions | Medium |
| **Users / Access Admin** | `POST /users/{userId}/archive`, `POST /users/{userId}/restore`, `GET /users/{userId}/branch` *(check fallback)* | Archive/restore staff/users in `staff-page.tsx` / `users` | Medium |
| **Branches** | `POST /branches/{branchId}/set-default`, `DELETE /branches/{branchId}`, `POST /branches/{branchId}/restore` | Set main campus, delete/restore branch | Medium |
| **Academic Sessions & Terms** | `PATCH /academic-sessions/{sessionId}`, `PATCH /academic-sessions/terms/{termId}`, `POST /academic-sessions/terms/{termId}/activate`, `POST /academic-sessions/terms/{termId}/restore` | Edit session/term, activate/restore term | Medium |
| **Classroom Structure** | `DELETE /academics/class-sections/{sectionId}/subjects/{subjectId}` | Remove subject-teacher mapping (`AcademicSetupApi.kt:135` falsely notes no DELETE exists!) | Medium |
| **Attendance** | `GET /attendance/subject-allocations` | Teacher/subject attendance allocation lookup (V98–V99 rewrite support!) | High |
| **Forms (V95–V97)** | `GET /forms/audience-roles` | Per-form audience/role targeting in form builder | Medium |
| **Custom Fields** | Wire `GET /custom-fields/student-onboarding` into Student create/edit & `GET /custom-fields/user-registration` into Staff create/edit | Dynamic fields collected when adding/enrolling students & staff | High |
| **Notifications** | `GET /notifications/unread-count` | Lightweight polling for bell badge (currently uses full list count?) | Low/Medium |
| **Finance** | `POST /finance/transactions/verify/{reference}` (plus actually calling wired `GET /finance/transactions/{txId}/receipt/print`) | Verify Paystack checkout redirect/return; server-checked receipt print | High |
| **Gate & Child Safety** | `GET /gate/campus/{studentId}/photo`, `GET /parents/me/gate/children/{studentId}/photo`, `POST /gate/pickups/authorize`, `POST /gate/pickups/authorizations/{id}/cancel` | Staff/parent student photo blobs on safety/campus views; staff-side pickup authorize if needed | Low/Medium |
| **Organization & Tenant Data** | `PATCH /organizations/me`, `GET /organizations/me/exports/{exportId}/download` | Edit org details/name/profile; download ready tenant data export archives | Medium |
| **Auth / Parent Onboarding** | `POST /auth/self-assign-parent` | Let authenticated user add parent role to their account | Low |
| **Timetables** | `PATCH /timetables/{id}`, `POST /timetables/{id}/versions/{vId}/validate`, `POST /timetables/{id}/entries/bulk`, `PUT /timetables/{id}/entries/{entryId}` | Edit timetable, pre-publish validation, bulk entry, edit entry in place | Medium |
| **Assessments (Scheduling)** | `PATCH /assessments/{id}`, `DELETE /assessments/{id}`, `POST /assessments/{id}/sessions/bulk`, `PUT /assessments/{id}/sessions/{sessionId}` | Edit/delete assessment, bulk & edit sessions | Medium |

*(Already wired in mobile but NOT needed/used on web: `POST /attendance/sync`, `GET /auth/has-permission`, `GET /users/{id}/branch`, `PUT /users/{id}/organization`, `PUT /users/{id}/branch`, `GET /roles/{id}`, `GET /grade-scales/{id}`, `GET /organizations/settings`, `GET /branches/{id}`, `GET /communication/announcements/{id}`, `DELETE /library/books/{id}`.)*

---

### New Gap 4 — Cross-Cutting Platform & UX Parity Gaps

1. **Role Focus switcher (`activeAssignmentId`) & Parent Portal mode switching:** Web lets multi-role users focus a single role assignment (e.g., switching between Admin/Teacher view and Parent Portal view, locking campus picker to `"All campuses"` in parent focus). Mobile has no `activeAssignmentId` concept yet.
2. **Global `PENDING_DELETION` banner:** Web displays a banner when `organization.lifecycleStatus === 'PENDING_DELETION'` with links to download ready export / cancel deletion. Mobile has zero handling for `PENDING_DELETION`.
3. **Notification unread polling & job polling:** Web polls `/notifications/unread-count` every 60s and polls broadcast deliveries / report jobs every 5s while `PENDING`/`PROCESSING`/`QUEUED`.
4. **Teacher / Class Teacher Authorization Rewrite (V98–V99) verification:** Backend & frontend updated attendance, timetable, assessment, assignment, and student scoping heavily in commits `37f7c31`, `f0803b7`, and `539e29b` (incl. `GET /attendance/subject-allocations`). Verify mobile attendance, timetable, grading, and student lists against normalized teacher permissions and neutralized legacy `class_teacher` role.
5. **`SubscriptionGate` over-blocking non-owners:** Mobile `SubscriptionGate` fails closed for **all** signed-in users (including parents) if `GET /subscription/current` fails or returns 403, even though `EndpointAccess.kt` lists `SCHOOL_SETTINGS_UPDATE | SCHOOL_VIEW` for that endpoint. Align with backend/web behavior so parents/teachers aren't locked out by a client-side check mismatch.
6. **Client-side subscription / entitlement error UX:** Differentiate backend codes `SUBSCRIPTION_INACTIVE`, `FEATURE_NOT_ENTITLED`, `PLAN_LIMIT_REACHED` from generic RBAC 403s (matching web `src/lib/api/errors.ts`).
7. **2FA wrong-code handling + `SecurityApi.kt` client bypass:** `SecurityApi.kt` calls raw `HttpClient` directly instead of `AuthenticatedSchoolApiClient` (missing 401 refresh retry, idempotency key, stale-context checks). Also ensure wrong TOTP on `/auth/2fa/{confirm,disable,recovery-codes}` never logs the user out (matching web `SECOND_FACTOR_PATHS`).
8. **Paystack checkout return / verification flow:** Mobile initializes checkout (`POST /finance/transactions/initialize` and `POST /subscription/checkout`), ensure return/recheck calls `POST /finance/transactions/verify/{reference}` (already wired for subscription verify).
9. **iOS Secure Storage gap:** `IosSessionStore.kt` and `AttendanceQueueStore.ios.kt` store session tokens and offline attendance data in plaintext `NSUserDefaults` instead of iOS Keychain (unlike Android's AES-256-GCM `AndroidKeyStore`).
10. **Platform Impersonation (optional/low):** Web supports `/impersonate#token=...&slug=...` with banner & countdown; typically web-only for support teams unless explicitly needed on mobile.

---

## 4. Verified Bugs & Hygiene Issues in Existing Mobile Code

1. **`AppRoute.fromModuleId()` missing 5 IDs** (`AppRoute.kt:260-302`): `MY_CHILDREN_MODULE`, `CHILD_SCHEDULE_MODULE`, `CHILD_ASSIGNMENTS_MODULE`, `CUSTOM_FIELDS_MODULE`, `PARENT_PORTAL_VIEW` all fall back to `AppRoute.Home` when selected from the drawer/menu.
2. **`AppRoute.all` missing `CustomFields`** (`AppRoute.kt:304-309`): Process recreation restores `CUSTOM_FIELDS` back to `Home`.
3. **`AppRoute.PaymentSettings` ignores tab** (`DashboardScreen.kt`): Routes to `FinanceRoute(onBack = ::navigateHome)` with no `initialTab` argument, opening the first allowed Finance tab instead of Settings.
4. **`SchoolOSDashboardHome.kt` missing 3 `destinations` entries**: `NEWS_MODULE`, `MESSAGES_MODULE`, and `NOTIFICATIONS_MODULE` are absent from the `destinations` map (render `"Coming soon"` on the staff dashboard home).
5. **`AssignmentsScreen.kt:224` attachment preview dialog bug**: `state.attachment?.let` is nested inside `AssignmentDraftCard`, so tapping an attachment from `AssignmentDetailCard` sets state without showing the dialog.
6. **`FinanceViewModel.printReceipt()` ignores server endpoint + hardcoded currency**: `FinanceApi.printReceipt()` (`GET /finance/transactions/{txId}/receipt/print`) is never called (`printedReceipt` state is unused); `CheckoutForm` and `AdjustmentForm` hardcode `"NGN"` instead of `state.currency.code`.
7. **`TimetableAuthoringScreen.kt:140` & `AssessmentSchedulingScreen.kt:30`**: Stale `"MVP: teacher is entered by ID."` text in timetable screen; raw ID inputs for venue/candidate/invigilator and dead `showSession` state in assessment scheduling.
8. **`AcademicSetupApi.kt:135` stale comment**: Claims no DELETE mapping route exists for section-subject mappings even though `DELETE /academics/class-sections/{sectionId}/subjects/{subjectId}` exists in backend & web.
9. **Text encoding glitches**: Stray characters instead of `·` in `MyChildrenScreen.kt` (`197, 219`) and `ChildScheduleAndAssignmentsScreens.kt` (`49, 107, 144`).
10. **Leftover backup & dead files**: `AccessAdminScreen.kt.*.bak`, `AttendanceScreen.kt.bak`, `ReportCardsRoute.kt.*.bak`, `SubjectExcelPlatformFiles.ios.kt.*.bak`, unused `ApiConnectionCheck.kt`, unused `AttendanceApi.submitSubject` / `submitDaily`.

---

## 5. Backend & Frontend Quirks Found (Do Not Replicate on Mobile)

1. **`CareerInterviewCandidateController` path/filter bug (`school-os-api`)**: Missing `/api/v1` and not excluded in `WebConfig.isCareersController()`, so it mounts at `/{schoolSlug}/api/v1/careers/me/interviews` under the tenant filter chain even though handlers expect `CareerCandidatePrincipal`. Needs backend fix before candidate portal mobile work.
2. **`SchoolCareerOnboardingController` auth placement (`school-os-api`)**: Uses `@PreAuthorize("isAuthenticated()")` on controller methods and enforces `CAREER_ONBOARDING_*` permissions in `CareerOnboardingService`.
3. **`careers` has no `@RequiresEntitlement` (`school-os-api`)**: Unlike core modules, recruitment endpoints currently rely purely on RBAC permissions.
4. **`candidateOfferApi` client bug (`school-os-frontend`)**: Uses tenant-scoped `api` client instead of candidate auth client for `/api/v1/careers/me/offers`, swallowing errors. Don't copy this pattern.
5. **`RobotsController` prefix quirk (`school-os-api`)**: Mounted at `/{schoolSlug}/api/v1/robots.txt`.

---

## 6. Platform-Different / Out of Scope for School Mobile App

- **Platform Admin Control Plane (`/api/v1/admin/**`, 32 controllers):** Separate `school-os-admin-frontend` app (plans, entitlements, CMS, credits, tenant purge/restore, platform support, system health, feature flags).
- **Public Marketing Site CMS (`/api/v1/public/website/**`):** Separate public marketing website.
- **Public unauthenticated web routes:** `/$schoolSlug/public/{timetable,assessments,forms/$formId}`, `/policies`, `/privacy-request` (use share links / open-in-browser / deep links only where helpful).
- **Server-to-server payment webhooks:** `POST /finance/webhooks/paystack`, `POST /api/v1/public/billing/webhooks/{providerCode}`.
- **Careers Candidate Portal (`/api/v1/careers/**`):** **Confirmed web-only** — do not add candidate auth or candidate-facing screens to this mobile app.

---

## 7. Approved Dependency-Aware Implementation Roadmap

> **Execution Note (2026-12-19):** Completed items are marked `[x]`. Verified with `python scripts/check_endpoint_contract.py` (354 rules OK) and `.\gradlew.bat :shared:compileAndroidMain :shared:testAndroidHostTest` (`BUILD SUCCESSFUL`). No backend/frontend files modified; nothing committed, pushed, or deployed.

```mermaid
flowchart TD
    P1["Phase 1: Bug Fixes, Nav & Module Registration"] --> P2["Phase 2: Auth, Role Focus, Secure Storage & Entitlements"]
    P2 --> P3["Phase 3: Existing Module Gaps (Workflow-Driven)"]
    P3 --> P4["Phase 4: V66-V99 Parity (Report Cards, Forms, Teacher Scope)"]
    P2 --> P5["Phase 5: School-Side Careers / Recruitment & Onboarding"]
    P4 --> P6["Phase 6: Integration & Regression Testing"]
    P5 --> P6
```

### Phase 1 — Fix Verified Mobile Bugs, Navigation & Module Registration — **DONE**
- [x] **`AppRoute.kt`:** Added missing `fromModuleId` mappings (`MY_CHILDREN_MODULE`, `CHILD_SCHEDULE_MODULE`, `CHILD_ASSIGNMENTS_MODULE`, `CUSTOM_FIELDS_MODULE`, `PARENT_PORTAL_VIEW`, plus new `CAREERS_MODULE`) and added `CustomFields` + `Careers` to `AppRoute.all`.
- [x] **`DashboardScreen.kt`:** `AppRoute.PaymentSettings` now routes to `FinanceRoute(onBack = ::navigateHome, initialTab = "Settings")`.
- [x] **`SchoolOSDashboardHome.kt`:** Added `NEWS_MODULE`, `MESSAGES_MODULE`, `NOTIFICATIONS_MODULE` (and `CAREERS_MODULE`) to `destinations`.
- [x] **`AssignmentsScreen.kt`:** Moved attachment preview dialog (`state.attachment?.let`) out of `AssignmentDraftCard` to top-level `AssignmentsScreen` so attachments open from `AssignmentDetailCard`.
- [x] **`FinanceScreen.kt` / `FinanceViewModel.kt`:** `printReceipt()` now calls `repository.printReceipt(tx.id)` (`GET /finance/transactions/{txId}/receipt/print`) before loading receipt PDF; replaced hardcoded `"NGN"` in `CheckoutForm` and `AdjustmentForm` with `s.currency.code`.
- [x] **Copy & cleanup:** Fixed UTF-8 `·` encoding glitches in `MyChildrenScreen.kt` and `ChildScheduleAndAssignmentsScreens.kt`; removed stale `"MVP: teacher is entered by ID."` in `TimetableAuthoringScreen.kt`; removed dead `showSession` in `AssessmentSchedulingScreen.kt`; corrected stale DELETE comment in `AcademicSetupApi.kt`; removed 4 `.bak` files and dead `ApiConnectionCheck.kt`. *(Kept `submitSubject`/`submitDaily` in `AttendanceApi.kt` since `AttendanceRepository` still references `submitDaily`.)*

### Phase 2 — Harden Auth, Authorization, Role Focus, Secure Storage & Subscription/Entitlement Handling — **DONE**
- [x] **Migrated `SecurityApi.kt` to `AuthenticatedSchoolApiClient`:** Added `signOutOnUnauthorized` parameter to `AuthenticatedSchoolApiClient.request()`; set `signOutOnUnauthorized = false` on `/auth/2fa/{confirm,disable,recovery-codes}` and `/auth/change-password` so wrong TOTP/password 401s never sign the user out. Updated Koin binding in `AppModule.kt`.
- [x] **Role Focus (`activeAssignmentId`):** Added `activeAssignmentId` + `selectRoleFocus()` in `SessionManager`, optional `activeAssignmentId` filtering in `PermissionEvaluator`, Role Focus selector in `SchoolOSCampusShell` (hides branch switcher when focusing a parent role), and `key(activeBranchId, activeAssignmentId)` state reset in `DashboardScreen`.
- [x] **Subscription & entitlement handling:** Added `isSubscriptionError` and friendly messages for `SUBSCRIPTION_INACTIVE`, `FEATURE_NOT_ENTITLED`, `PLAN_LIMIT_REACHED` in `SchoolApiHttpException`. Added `errorStatus`, `errorCode`, and `explicitlyInactive` to `SubscriptionState` and updated `SubscriptionGate` so non-owner 403s / transient errors no longer lock out teachers/parents.
- [x] **iOS secure storage:** Added `IosKeychainStore.kt` (Generic Password, `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`) and migrated `IosSessionStore.kt` and `AttendanceQueueStore.ios.kt` with one-time legacy `NSUserDefaults` migration & cleanup. *(Runtime/Xcode build check pending on macOS.)*
- [x] **Lifecycle & polling safeguards:** Added global `PENDING_DELETION` banner in `SchoolOSCampusShell` reading `organization.lifecycleStatus`. Wired `GET /notifications/unread-count` in `CommunicationData.kt` / `NotificationCenter.kt` and added 60s polling loop in `DashboardScreen`.

### Phase 3 — Complete Outstanding Gaps in Existing Mobile Modules — **DONE**
- [x] **Student detail depth (Gap 7 residual):** Added lazy **Attendance** (`AttendanceInsightsApi.studentHistory`), lazy **Gate & safety** (`GateApi.activity`), lazy **Report card preview** (`ReportCardExtensionsApi.checkStudentAccess` + `renderData` + `StructuredReportPreviewCard`), and **Archive** / **Restore** actions in `StudentDetailScreen.kt` (alongside photo, ID card, enrollment history, edit, and lazy Finance/Bills). *(Linked parents/guardians & student documents skipped — no backend student→parents or student documents endpoints exist.)*
- [x] **Custom fields in onboarding workflows (Gap 2 residual):** Wired `GET /custom-fields/student-onboarding` + `customFields` payload into `StudentEditorScreen.kt` (`StudentCreateRequest` & `StudentUpdateRequest`), and `GET /custom-fields/user-registration` + `customFields` payload into `StaffScreen.kt` (`StaffCreateRequest`).
- [x] **Finance residuals (Gap 4 residual):** Wired `POST /finance/transactions/verify/{reference}` in `FinanceApi`, `FinanceRepository`, `FinanceViewModel`, and `"Verify online payment"` row in `FinanceScreen.kt` payment sheet. Added status drilldown actions (`Paid`, `Verified`, `Waiting`, `Refunded`) on the `Reports` tab jumping to `Payments` with filter applied (matching `FinancialReportResponse`).
- [x] **Timetable & Assessment scheduling depth (Gap 9 residual):**
  - Timetable: wired `updateTimetable` (fixed to use `UpdateTimetableRequest`), `validateVersion`, `createEntriesBulk`, `updateEntry` in `TimetableApi.kt`; added **Validate**, **Rename** timetable, and **Edit** entry dialogs in `TimetableAuthoringScreen.kt`; fixed `TimetableAuthoringViewModel.ensureRefsNow()` to populate `staff` for the teacher picker.
  - Assessment scheduling: wired `update` (fixed to use `UpdateAssessmentRequest`), `delete`, `createSessionsBulk`, `updateSession` in `AssessmentSchedulingApi.kt`; replaced raw venue/candidate/invigilator ID text fields with live dropdown pickers and added **Delete**, **Edit** assessment, and **Edit** session dialogs in `AssessmentSchedulingScreen.kt`.
- [x] **Targeted lifecycle workflows wired (+ UI):**
  - Students: `archive` / `restore` wired end-to-end (`StudentApi` -> `StudentRepository` -> `StudentsViewModel` -> `StudentDetailScreen`).
  - Users: `archiveUser` / `restoreUser` wired end-to-end (`AccessApi` -> `AccessRepository` -> `AccessAdminViewModel` -> `AccessAdminScreen`).
  - Branches: `setDefault`, `delete`, `restore` wired end-to-end (`BranchRepository` -> `BranchViewModel` -> `BranchScreen`).
  - Academic sessions & terms: `updateSession`, `updateTerm`, `activateTerm`, `restoreTerm` wired in `AcademicApi` & `AcademicRepository`; `activateTerm` / `restoreTerm` buttons and edit-session / edit-term dialogs wired in `AcademicViewModel` & `AcademicScreen`.
  - Academic setup: `removeSectionSubject` (`DELETE /academics/class-sections/{sectionId}/subjects/{subjectId}`) wired end-to-end (`AcademicSetupApi` -> `AcademicSetupRepository` -> `AcademicSetupViewModel` -> `AcademicSetupScreen`).
  - Organization & Tenant Data: `updateOrganization` (`PATCH /organizations/me`) wired in `SettingsRepository`; `downloadExport` wired end-to-end (`TenantDataApi` -> `TenantDataViewModel` -> `TenantDataScreen` via `ReportFileActions`). *(Optional follow-up: edit org name/profile UI hookup.)*
  - Gate / Child safety: `campusStudentPhoto` and `childPhoto` blob loaders wired in `GateApi` & `ChildSafetyApi`, and rendered as circular avatars in `GateScreen.kt` (`ActivityDetailSheet`) and `ChildSafetyScreen.kt` (`Today's presence` card) with fallback states.

### Phase 4 — Bring Existing Modules Up to Date with Newer Backend Capabilities (V66–V99) — **DONE**
- [x] **Report Cards — Fee Clearance Policy & Access Checks (V70–V71):** Created `ReportCardExtensions.kt` with `ReportCardFeePolicyCard` (`GET / PUT /report-card/access-policy` for school owner / org settings viewer), `checkStudentAccess` (`GET /report-card/results/student/{studentId}/term/{termId}/access`), and `REPORT_CARD_FEE_RESTRICTED` handling in `ReportCardsRoute.kt`.
- [x] **Report Cards — Signatories, Signatures & Stamp (V66):** Created `ReportCardSignatoriesCard` with teacher signature upload, branch head-teacher signature upload + lock/unlock, school stamp upload, and `signatoryAsset()` blob helper. *(Optional follow-up: `PUT` text/mode endpoints if needed beyond image uploads.)*
- [x] **Report Cards — Structured Render & Preview (Lite preserved, full designer deferred):** Wired `GET /report-card/render/students/{studentId}/terms/{termId}` and `StructuredReportPreviewCard` in `ReportCardsRoute.kt`. Existing Lite template list/activate/deactivate/assignments preserved; full visual designer deferred as instructed.
- [x] **Forms — Per-Form Access & Audience Roles (V95–V97):** Wired `GET /forms/audience-roles` (`FormRoleSummaryDto`, `FormApi.audienceRoleSummaries()`), added `accessMode` / `audienceMode` / `targetRoleIds` to `FormDetailDto`, `CreateFormRequest`, and `UpdateFormRequest`, and added Access & Audience role checkboxes in `FormDetailsSheet` / `FormsScreen.kt`.
- [x] **Teacher & Class Teacher Authorization Rewrite (V98–V99):** Wired `AttendanceInsightsApi.subjectAllocations()` (`GET /attendance/subject-allocations`) and added it as fallback subject source in `AttendanceInsightsScreen.kt`. *(Live backend verification with normalized V98/V99 teacher accounts tracked in Phase 6.)*

### Phase 5 — Integrate School-Side Careers / Recruitment & Onboarding (V73–V94) — **DONE (School-Side Only)**
*Hard boundary enforced: ZERO candidate-portal routes, candidate auth, or candidate UI.*
- [x] **5.0 Shared Foundation:** Added `RecruitmentScope` (`CURRENT_BRANCH` \| `ALL_CAMPUSES`) to `AuthenticatedSchoolApiClient` (omitting `X-Active-Branch` when `ALL_CAMPUSES`), `CareersPage<T>` (`items`, `page`, `size`, `totalItems`, `totalPages`), `AppRoute.Careers`, `CAREERS_MODULE` in `AccessRules.kt` / `DashboardScreen.kt` / `SchoolOSDashboardHome.kt`, Koin wiring in `AppModule.kt`, and scope toggle chips in `CareersScreen.kt`.
- [x] **5.1–5.6 All 6 School-Side Domains:** Created `CareersModels.kt`, `CareersApi.kt`, `CareersViewModel.kt`, and `CareersScreen.kt` covering:
  - **Vacancies:** list/search/pagination, detail, create/edit, publish/close/archive.
  - **Applications:** list/search/pagination, detail, status transitions, internal notes, reviews, authenticated document preview.
  - **Interviews:** list, application interviews, schedule, send invitation, cancel, complete (+ API for reschedule).
  - **Evaluations:** templates list/create, assign template, view summary, submit evaluation (+ API for template versions & draft save).
  - **Offers:** list/create draft, send, revoke (+ API for edit draft & offer history).
  - **Onboarding:** handoff list/detail, item status update, waive, approve/cancel, evidence upload/verify/preview/delete (+ API for evidence replace & template versions/categories/items).

### Phase 6 — Comprehensive Integration & Regression Testing — **Automated Checks DONE / Manual QA Pending**
- [x] **Contract & Android host unit tests (DONE):**
  - `python scripts/check_endpoint_contract.py` -> `EndpointAccess OK: 354 rules match the OpenAPI contract`.
  - `.\gradlew.bat :shared:compileAndroidMain :shared:testAndroidHostTest` -> `BUILD SUCCESSFUL`.
  - Updated `AppRouteTest.kt` (new routes + `fromModuleId` coverage), `AccessRulesTest.kt` (`CAREERS_MODULE` + Role Focus narrowing), and added `Phase6ParityTest.kt` (`CareersPage` wrapper, subscription error code classification, `SubscriptionGate` non-owner 403 safety).
- [ ] **Manual / runtime matrix verification (still needed on device/staging):**
  - Test against live backend as School Owner, Branch Admin, Normalized Teacher (V98), Class Teacher (V99), Parent (multi-child + Role Focus), Gate Officer, and Recruiter/Interviewer (`CURRENT_BRANCH` vs `ALL_CAMPUSES`).
  - Verify Android APK install/smoke test and iOS Xcode build + Keychain runtime test on macOS.
