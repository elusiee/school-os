# School OS documentation audit

## Purpose

Records what was verified while building the School OS handbook and what was not.

## Sources inspected

- `DOCUMENTATION-TASK.txt` — task specification and acceptance criteria.
- `.kilo/plans/1795176959775-school-os-doc-portal.md` — approved implementation plan.
- `school-os-frontend/src/app/navigation.ts` — sidebar labels, paths, visibility.
- `school-os-frontend/src/app/router.tsx` — routes and BUILT map.
- `school-os-frontend/src/lib/permissions/codes.ts` — 180 permission codes, modules, labels; includes the eight `ASSIGNMENT_*` codes.
- `school-os-api/src/main/resources/db/migration/V22__dynamic_rbac.sql` — roles, grants, scopes.
- `school-os-api/src/main/resources/db/migration/V1__init_schema.sql` — core entities and FKs.
- `school-os-frontend/src/features/onboarding/onboarding-model.ts` — 21-step setup sequence in seven groups, bundles, exact button labels.
- `school-os-frontend/src/features/auth/login-page.tsx` — `EMAIL_NOT_VERIFIED` handling, confirmation banners and resend action.
- `school-os-api/src/main/java/.../identity/service/AuthService.java` — owner email gate, 24-hour links, 60-second resend cooldown.
- `school-os-api/src/main/java/.../common/notification/AnnouncementWorker.java` and the `common/notification` package — claim, deliver, retry and recover broadcasts.
- `school-os-api/src/main/java/.../common/BootstrapDiagnostics.java` — structured one-shot bootstrap logging.
- `school-os-api/src/main/java/.../modules/docs/publicapi/DocsPublicController.java` — public published-content endpoint and response headers.
- `school-os-api/src/main/resources/db/migration/V34__*.sql` through `V61__*.sql` — later grants and lifecycle rules, including `V40` (worker), `V57` (email verification), `V60` (assignments) and `V61` (derived/manual teacher scopes).
- `school-os-api-openapi_V18.json` / `.yaml` — current API contract.
- `school-os-doc/assets/js/docs-remote.js` — remote published-content fetch with bundled offline fallback.
- `school-os-doc/screenshot-automation/src/scenarios.ts` — screen states mapped to handbook slots.
- `school-os-doc/screenshot-automation/src/config.ts` — capture output path and viewport settings.

## Verified behaviour included

- Term state machine: `ACTIVE -> SOFT_LOCKED -> ARCHIVED`.
- Session "Make current" behaviour.
- Section immutability after creation.
- Enrollment prerequisites and optional section.
- Assessment score prerequisites and lock behaviour.
- Weight totals and grade scale coverage.
- Fee billing snapshot and no double billing.
- Payment record, verify, reverse, refund and receipt.
- Attendance statuses and module tabs.
- Forms states and publish prerequisite.
- Broadcast channels, stored status codes and their UI labels, and retry safety via the per-recipient delivery ledger.
- Announcement worker lifecycle: atomic claim, delivery, back-off, recovery of expired claims, and a separate scheduler (`AnnouncementWorker`, `V40`).
- Owner email confirmation gate: `EMAIL_NOT_VERIFIED` (403), 24-hour single-use links, 60-second resend cooldown, and no gate on staff accounts (`AuthService`, login page, `V57`).
- Assignments: draft/publish/archive, audience targets, recipient snapshot at publication, teacher-owned completion, optional score and feedback, and the parent read-only view (`V60`, assignment pages).
- Structured bootstrap diagnostics: stages, sanitised failure messages and log flushing before exit.
- Role resource scopes marked `MANUAL` (admin-granted) or `DERIVED` (teacher backfill from `V61`).
- Public handbook loading: `GET /api/v1/public/docs/articles` with 200/404, ETag, 60-second cache, HTML sanitising and bundled fallback.
- Support ticket statuses.
- Two-factor authentication and recovery codes, kept distinct from owner email confirmation.
- Organization settings tabs, which are permission-dependent.
- Later default grants through `V61`, including the eight `ASSIGNMENT_*` codes from `V60`.

## Known discrepancies

- The permission catalogue in the frontend contains 180 codes. Database migration
  `V48` adds `NOTIFICATION_ADMIN_MANAGE`, which is still absent from the static
  catalogue. It is documented as a discrepancy and is not added to the 180-row
  handbook table, but it remains part of the owner's effective set.
- The setup guide has 21 steps. The handbook checklist, the dependency diagram and
  the summary all use 21; the earlier checklist wording was removed. The product's group
  list also includes a "Make it yours" heading with no steps of its own, so the
  handbook describes the seven groups that carry steps.
- The announcement list has no month/list switcher and no page-level branch
  selector. Calendar events are grouped by month, and branch scope is set per
  event. The setup guide's calendar step names view controls that are not present
  on the current page; the handbook documents the page as built.

## Screenshot capture

- 30 genuine PNG captures were taken from the running application in the
  `greenfield-academy` demo workspace: 28 through the Playwright runner with the
  school owner account, and 2 from a verified parent smoke session.
- Captions were checked against the DOM state visible at capture time. Where demo
  data differed from the original placeholder wording, the caption was corrected.
- 11 scenario definitions are pending across the runner and the handbook: the
  original 9 map to 8 module slots because child schedule shares the My children
  slot; assignments and subscription are newly documented pending slots. No image
  was staged or fabricated for those states.

## Known limits

- Ten module slots remain pending: parents, calendar closures, generated report
  cards, news, notifications, files, legal agreements, support tickets,
  assignments and subscription. The demo tenant has no suitable data, and
  parent-only schedule data was unavailable.
- Interactive states outside the captured scenarios were verified from source,
  not by clicking through every path in a browser. This includes the owner email
  gate, the announcement worker, assignment tracking and bootstrap diagnostics.
- Worker runtime settings (enabled flag, poll interval, recovery interval and
  batch size) are deployment configuration. Defaults are visible in source, but
  no production values are claimed.
- Published remote content can replace the bundled articles at runtime. The
  handbook's claims describe the bundled build; a published payload may differ.

## Validation performed

- Internal link check page at `#/__link-check`.
- Search index and deep-link query handling.
- Checklist persistence.
- Permission table filters and CSV export logic.
- TOC, scroll spy, reading progress, theme and print.
- Screenshot runner TypeScript build and PNG validation: 30 files, no failures.
- Documentation figure check: 30 `<figure>` images, all paths resolve, no assets
  outside `assets/screenshots/`.

## Open items

- Capture the ten pending module slots when suitable demo data exists, including
  assignments and subscription.
- Recapture parent-only schedule state if parent credentials with linked data
  become available.
- Reconcile the calendar step's "view controls" wording with the current page
  when the onboarding model is next reviewed.
- Re-check `codes.ts` after the next regeneration: if `NOTIFICATION_ADMIN_MANAGE`
  is added, the discrepancy note and role counts should be updated together.
