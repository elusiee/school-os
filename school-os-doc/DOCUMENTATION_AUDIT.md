# School OS documentation audit

## Purpose

Records what was verified while building the School OS handbook and what was not.

## Sources inspected

- `DOCUMENTATION-TASK.txt` — task specification and acceptance criteria.
- `.kilo/plans/1795176959775-school-os-doc-portal.md` — approved implementation plan.
- `school-os-frontend/src/app/navigation.ts` — sidebar labels, paths, visibility.
- `school-os-frontend/src/app/router.tsx` — routes and BUILT map.
- `school-os-frontend/src/lib/permissions/codes.ts` — 171 permission codes, modules, labels.
- `school-mgt-system/src/main/resources/db/migration/V22__dynamic_rbac.sql` — roles, grants, scopes.
- `school-mgt-system/src/main/resources/db/migration/V1__init_schema.sql` — core entities and FKs.
- `school-os-frontend/src/features/onboarding/onboarding-model.ts` — setup sequence, bundles, labels.
- `school-mgt-system/src/main/resources/db/migration/V34__*.sql` through `V56__*.sql` — later grants and lifecycle rules.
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
- Broadcast channels, statuses, retries.
- Support ticket statuses.
- Two-factor authentication and recovery codes.
- Organization settings tabs.
- Later default grants (V34, V35, V38, V42, V45, V46, V48, V50, V52, V53, V56).

## Known discrepancies

- The permission catalogue in the frontend contains 171 codes. Database migration
  `V48` adds `NOTIFICATION_ADMIN_MANAGE`, which is absent from the static catalogue.
  It is documented as a discrepancy and is not added to the handbook table.

## Screenshot capture

- 30 genuine PNG captures were taken from the running application in the
  `greenfield-academy` demo workspace: 28 through the Playwright runner with the
  school owner account, and 2 from a verified parent smoke session.
- Captions were checked against the DOM state visible at capture time. Where demo
  data differed from the original placeholder wording, the caption was corrected.
- 9 scenario definitions are marked `pending` in the runner. They map to 8 module
  slots because child schedule shares the My children slot. No image was staged
  or fabricated for those states.

## Known limits

- Eight module slots remain pending: parents, calendar closures, generated report
  cards, news, notifications, files, legal agreements and support tickets. The
  demo tenant has no suitable data, and parent-only schedule data was unavailable.
- Interactive states outside the captured scenarios were verified from source,
  not by clicking through every path in a browser.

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

- Capture the eight pending module slots when suitable demo data exists.
- Recapture parent-only schedule state if parent credentials with linked data
  become available.
