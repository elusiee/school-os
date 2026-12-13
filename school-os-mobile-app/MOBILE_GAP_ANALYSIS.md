# Mobile Gap Analysis (Web -> Mobile)

**Date:** 2026-12-07  
**Scope:** `school-os-mobile-app` (KMP shared/Android/iOS) compared with `school-os-frontend`  
**Purpose:** Track web features/workflows that are missing or only partially covered in mobile, so mobile parity work can be planned and implemented incrementally.

## Status update (2026-12-07)

- **Covered:** Gap 2 (Custom fields admin parity - functional parity existed in Forms custom-fields tab; dedicated “Custom fields” menu entry/route added), Gap 3 (Access admin split/parity), Gap 5 (Communication IA parity), Gap 6 (Parent workspace parity / My children overview), Gap 10 (Public schedule access includes Forms).
- **Partially covered (agreed scope):** Gap 1 (Report Card Designer) — mobile **Lite** delivered (list templates, activate/deactivate, list/create/remove assignments). Full designer remains web-only unless requested.
- **Mostly addressed / residual verification:** Gap 4 (Finance workflow parity) — category/labels/decimal-safe net + UI parity pass done; still verify receipt view/share/print/download parity, reverse/refund E2E where supported, report drilldowns, and mutation uncertain-state handling.
- **Audited, likely no core workflow gap:** Gap 8 (Assignments detail/management) — mobile already has list/filter/search/detail/create-edit/publish/archive/roster/stats/record completion; recheck only if a concrete gap is reported.
- **Remaining gaps to do later:**
  - **Gap 7 — Student detail depth parity (Partial, Medium):** profile photo + ID card + lazy Finance/Bills done; still audit/add academics, attendance, documents/files (and any other web student-detail sections) with lazy loading and existing API reuse.
  - **Gap 9 — Timetable/assessment detail parity (Partial, Low/Medium):** timetable authoring/assessment scheduling exist but are thinner than web; add drill-in/detail depth where web has detail routes/workflows.
  - **Gap 4 residuals (if closing fully):** receipt/reverse-refund/report-drilldown/mutation-confirmation verification.
  - **Gap 1 full designer (only if requested):** template customization/design/preview parity beyond Lite.

## Audit method (static)

Compared:
- Web navigation/routes: `school-os-frontend/src/app/navigation.ts`, `school-os-frontend/src/app/router.tsx`
- Mobile routes/modules: `school-os-mobile-app/shared/src/commonMain/kotlin/com/empuci/schoolmgt/core/navigation/AppRoute.kt`
- Mobile module registry: `school-os-mobile-app/shared/src/commonMain/kotlin/com/empuci/schoolmgt/feature/dashboard/presentation/DashboardScreen.kt` (`knownModules`)
- Feature packages: `school-os-mobile-app/shared/src/commonMain/kotlin/com/empuci/schoolmgt/feature/*`

This is a static codebase comparison (not a full runtime QA pass). “Partial” items should be verified against web behavior before implementation.

## Already broadly covered (mobile module exists)

Dashboard/org overview, students, parents/guardians, staff, academics (sessions/classes/subjects), timetable authoring, assessment scheduling, attendance, gate, student safety, child safety, assignments, report cards (view/generate flow), finance, communication/broadcast, forms, library, reports, audit, files, calendar, settings/branches/grade scales/payment settings/subscription/legal/support/profile/security/access.

## Gaps

### 1) Report Card Designer / template management (Missing, High)

- **Web:** `/report-card-designer` (`ReportCardDesignerPage`), nav label “Report card designer”.
- **Web capability:** choose/customise/assign report-card templates; assessment/remark/custom-data configuration (permission-gated).
- **Mobile:** `feature/reportcards/ReportCardsRoute.kt` provides report-card selection/generation/finalization/review/download, but no template designer/customization/assignment screen.
- **Needed:** mobile designer module/screen (template list/detail/customize/assign/preview as supported by existing APIs), linked from Report Cards.

### 2) Custom Fields admin parity (Missing/Partial, High)

- **Web:** `/admin/custom-fields` (`CustomFieldsSettingsPage`), “Extra information collected when adding people and enrolling students”.
- **Mobile:** Forms includes a “Custom fields” tab (`feature/forms/presentation/FormsScreen.kt`) but there is no dedicated admin route/module matching web IA; parity for field targets/scopes and where fields apply (student/staff/parent/enrollment flows) needs verification.
- **Needed:** dedicated Custom Fields admin entry or full parity inside Forms, including same backend-backed field configuration outcomes as web.

### 3) Users / User detail / Roles & permissions split (Partial, High)

- **Web:** `/admin/users`, `/admin/users/$userId`, `/admin/roles` (separate pages).
- **Mobile:** single `AccessAdmin` module (`feature/access/presentation/AccessAdminScreen.kt`).
- **Needed:** clearer split/parity for user list, user detail, role CRUD, permission assignment, and scope-aware actions.

### 4) Finance workflow parity (Partial, Medium)

- **Web:** separate pages for Fees (`/finance/fees`), Bills (`/finance/bills`), Payments & receipts (`/finance/payments`), Financial reports (`/finance/reports`).
- **Mobile:** one Finance screen with tabs (`feature/finance/presentation/FinanceScreen.kt`).
- **Needed (verify then implement):** payment search/filter/detail, reverse/refund where supported, receipt view/share/print/download parity, report drilldowns, and consistent mutation confirmations/uncertain-state handling.

### 5) Communication IA parity (Partial, Medium)

- **Web:** separate News, Announcements (broadcasts), Messages, Notifications pages.
- **Mobile:** `Broadcast` module plus `Communication` module (`CommunicationScreen.kt`) with tabbed flows (Announcements labeled “News”, History/Messages/Notifications-related behavior).
- **Needed:** clearer mobile entry points/labels matching web concepts, while preserving existing backend permission rules and delivery behavior.

### 6) Parent workspace parity (Partial, Medium)

- **Web:** separate My children, Child safety & pickup, Child schedule, Child assignments pages.
- **Mobile:** Child Safety is separate (good); Parent Portal (`ParentPortalScreen.kt`) contains timetable/assessments/assignments tabs. No dedicated “My children” overview module equivalent to web.
- **Needed:** lightweight “My children” overview (linked children across campuses) with links to schedule/assignments/safety.

### 7) Student detail depth parity (Partial, Medium)

- **Web:** dedicated student detail route (`/students/$studentId`) with richer detail/workflows.
- **Mobile:** `StudentDetailScreen` includes profile photo and ID card issue/view/download/print, but tab/section parity (academics, attendance, finance, documents/files, etc.) should be audited and expanded.
- **Needed:** add missing student-detail sections/tabs with lazy loading and existing API reuse.

### 8) Assignments detail/management parity (Partial, Medium)

- **Web:** assignments list + assignment detail (`/assignments/$assignmentId`) + child assignments.
- **Mobile:** assignments module exists; detail/marking/feedback/submission workflow parity needs verification.
- **Needed:** ensure assignment detail and role-specific actions match web outcomes.

### 9) Timetable/assessment detail parity (Partial, Low/Medium)

- **Web:** timetable detail and assessment detail routes.
- **Mobile:** timetable authoring and assessment scheduling modules exist.
- **Needed:** verify detail/edit/review depth and add missing drill-in screens where needed.

### 10) Public schedule access settings do not clearly cover Forms (Partial, Medium)

- **Web:** `/academics/schedule-public-settings` (“Public schedule access”) covers timetable + assessment + form public access (entitlements/rules include Timetables, Assessments, Forms and `FORM_MANAGE_PUBLIC_ACCESS`).
- **Mobile:** `AppRoute.PublicScheduleSettings` / `PUBLIC_SCHEDULE_SETTINGS_MODULE` is labeled “Public schedule access” with description “Publish timetables and assessments” (`DashboardScreen.kt` module entry).
- **Needed:** extend mobile Public Schedule Access settings to include Forms public-access controls (same API/permission model as web), and update UI copy to reflect timetables + assessments + forms.

## Platform-different (not a direct mobile gap)

### Public unauthenticated web pages

- **Web:** public timetable/assessments/form fill pages and public policy/privacy routes.
- **Mobile:** native public-browser pages are not the same requirement; consider deep links/share/open-in-browser only where useful.

## Suggested priority order

1. Report Card Designer (missing, high value)
2. Custom Fields admin parity (missing/partial, high value)
3. Access admin split/parity (users/user detail/roles)
4. Public schedule access settings include Forms (quick parity fix)
5. Finance parity pass (receipts/reverse/refund/report drilldowns)
6. Communication + parent IA cleanup
7. Student detail + assignment/timetable/assessment detail depth pass

## Notes

- Keep Gate, Student Safety, and Child Safety as separate modules.
- Reuse existing backend endpoints and mobile permission/request-scope patterns.
- Re-test Android after each phase; run iOS compile/runtime checks on macOS for iOS-specific parity.
