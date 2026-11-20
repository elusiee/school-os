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

## Known limits

- Screenshots: no genuine captures exist. Placeholder slots and a capture protocol
  are committed instead.
- Shell/browser tooling was unavailable in the build environment, so runtime
  behaviour of the generated site was validated by static checks only.

## Validation performed

- Internal link check page at `#/__link-check`.
- Search index and deep-link query handling.
- Checklist persistence.
- Permission table filters and CSV export logic.
- TOC, scroll spy, reading progress, theme and print.

## Open items

- Capture genuine screenshots per module.
- Run the hosted or local site through a real browser for interaction checks.
