# School OS — Hostel Management Implementation Plan

**Status:** Planning baseline only; not implementation approval  
**Depends on:** School-OS-Hostel-and-Transportation-Integration-Architecture.md

## 1. Summary

The repository assessment found no existing Hostel/boarding domain. This plan proposes a branch-aware module for full-time and temporary boarding, residential presence, leave/exeat, feeding, welfare and facilities. Reuse School OS tenant/branch context, permission-code RBAC, student/linked-parent records, notifications, audit, files, reports and existing Finance. Do not repurpose academic attendance or Gate events as Hostel records.

## 2. Confirmed decisions

- Hostel and Transportation are independently configurable at organisation and branch levels.
- Hostel supports full-time and temporary boarding.
- Temporary categories may include short, extended and emergency boarding, with configurable effective dates.
- Feeding, meal plans and meal attendance are included.
- No student login accounts.
- Parents see only linked children.
- Gate remains authoritative for physical boundary movement and pickup/dismissal.

## 3. Goals and exclusions

Goals: model facilities and bed capacity; manage effective-dated allocations/transfers/exits; account for residential presence; manage leave and actual movement separately; manage meal entitlements and consumption; record restricted welfare and maintenance; provide reports/alerts/parent information; integrate charges with existing Finance.

Initial exclusions: replacing academic attendance, Gate, pickup or student identity; treating approval as proof of departure/return; creating a separate financial ledger; broad parent access to welfare notes; caching sensitive welfare records offline by default; automated safeguarding decisions.

## 4. Roles and permission families

Use permission codes and scoped assignments, not role-name checks. Proposed families (names illustrative pending catalogue review):
- Hostel configuration: settings, buildings, blocks, floors, rooms, beds and capacity.
- Boarding allocation: view, create, approve, transfer, end and correct.
- Residential roll call: open sessions, record presence/absence and resolve exceptions.
- Leave/exeat: submit, review, authorise, approve, record actual return and override.
- Meals: configure plans/schedules, record meal attendance and kitchen operations.
- Welfare: view/create/update restricted incidents and safeguarding cases.
- Facilities: inspections, maintenance requests and work completion.
- Reports: view/export within scope.
- Parent self-service: linked-child views and permitted requests.

Personas: Hostel manager, warden/house parent, roll-call operator, meal/kitchen operator, facilities operator, safeguarding officer, leadership/auditor, parent/guardian and Finance staff for permitted charge/reconciliation tasks.

Welfare access must not be granted automatically to all Hostel staff. Separate configuration, allocation, roll-call, meals, welfare, finance and reporting permissions.

## 5. Functional requirements

### 5.1 Facilities

Support multiple buildings per organisation/branch; blocks/wings; floors; rooms; individual beds; configurable hostel categories (e.g. boys/girls, junior/senior); age/class eligibility; capacity; operational status; supervisor assignments; accessibility attributes; effective dates and history.

Bed status should distinguish available, occupied, reserved, maintenance and out of service. Capacity derives from usable beds. A bed under maintenance cannot be allocated.

### 5.2 Boarding categories and allocations

Support full-time, temporary, extended temporary and emergency boarding as configurable categories.

Allocation records include student, tenant/branch, category, building/room/bed, effective start/planned end/actual end, requester, reason, guardian authorisation when required, approver, status and history, and optional session/term reference.

Proposed lifecycle: Draft/requested → guardian authorisation if required → pending Hostel approval → approved/scheduled → active → transfer or end; rejected/cancelled are terminal outcomes.

Rules:
- No overlapping active allocation for the same bed.
- No overlapping active student allocation unless a deliberately approved exception is designed.
- Capacity checks are transactional and database-backed where possible.
- Transfers release old bed and assign new bed atomically, preserving both histories.
- Extension and early termination require reason and audit.
- Historical allocations are retained; planned end is not actual end.

### 5.3 Residential presence and roll call

Provide configurable sessions such as morning, afternoon, evening, night and weekends. Record expected boarders and actual outcomes separately: present/accounted for, absent/unaccounted, approved leave, other configured authorised status, excused/not expected, pending verification.

Rules:
- Approved leave must prevent an incorrect unexplained-absence classification for the relevant period, but approval does not prove departure.
- Roll call is not academic attendance.
- Do not infer hostel presence from Gate arrival or classroom attendance.
- Corrections require permission, reason and audit.
- Unaccounted students follow configured escalation; never silently mark present.
- Support session closure and unresolved exceptions.

QR may be an optional identity aid only after Hostel-specific authorization is designed. Existing Gate QR scans must not automatically create Hostel roll-call events.

### 5.4 Leave and exeat

Record request type, reason, destination/contact where appropriate, requested departure/return, requester, guardian authorisation, approver, status and actual movement references.

Proposed lifecycle: Requested → guardian authorisation if required → pending approval → approved/rejected → actual departure pending → departed → return pending → returned; overdue, exception and cancellation states are explicit.

Critical rules:
- Approval permits leave; it is not evidence the student left.
- Departure and return are separate actual events.
- Link to Gate events only after validating semantics and permission. If current Gate event semantics are insufficient, create an explicit integration contract.
- Gate pickup/dismissal policy remains authoritative for release and collection.
- Approved leave with no departure event remains approved, not departed.
- Overdue return uses actual return evidence, not a manually edited status.
- Emergency exceptions require dedicated permission, reason, actor and audit.

### 5.5 Meals and feeding

Include meal types, serving schedules/locations, plans and entitlements by category or student, effective dates/exceptions, restricted dietary requirements/allergies, meal attendance, kitchen planning, quantities, consumption, wastage and supplier/inventory references as phased scope.

Separate entitlement from consumption: entitlement to dinner does not mean dinner was consumed. Dietary information is limited to staff who need it.

### 5.6 Welfare and safeguarding

Restricted incident/case records include type, time, location, people involved, narrative, action, follow-up, attachments and status. Apply permission/resource scope, access audit and change history. Parent communications require explicit approval and redaction. Do not expose sensitive narrative in general notifications. Safeguarding and emergency policy require school review.

### 5.7 Facilities and maintenance

Support inspections, maintenance requests, priority, assignment, work status, costs/reference and completion. Unsafe/out-of-service beds and rooms are excluded from capacity until cleared by an authorised person.

### 5.8 Dashboards and reports

Dashboard: beds/usable capacity/occupancy/availability; full-time and temporary boarders; upcoming starts/ends and approvals; roll-call completion and unresolved absences; approved leave, actual departures, expected returns and overdue returns; meal demand/attendance; maintenance and restricted welfare counts.

Reports: occupancy by branch/building/room/category; allocation history and utilisation; roll-call history; approvals versus actual leave movement; meal entitlement versus consumption; maintenance; authorised audit/access history. Exports obey the same scope as screen views.

## 6. Parent portal

Only linked-child information: current allocation summary where permitted, boarding dates/status, leave request submission/history, guardian authorisation actions, and approved notifications for leave/departure/return. Meal/dietary communication only when explicitly approved.

Never expose room-mates, other students, internal notes, sensitive welfare records or unrestricted facility/security details. Parent request is not approval.

## 7. Logical data model

Proposed entities:
- HostelModuleSettings (organisation and branch).
- HostelBuilding, HostelBlock, HostelFloor, HostelRoom, HostelBed.
- HostelStaffAssignment.
- BoardingCategory, BoardingAllocation, BoardingAllocationHistory, BoardingTransfer.
- HostelRollCallSession, HostelRollCallEntry.
- HostelLeaveRequest, GuardianAuthorisation, LeaveApproval, LeaveMovementReference.
- MealType, MealSchedule, MealPlan, StudentMealEntitlement, MealAttendanceEvent.
- Restricted DietaryRequirement.
- KitchenStockItem, Supplier, MealProduction/Consumption and Wastage (phased).
- HostelIncident/WelfareCase and restricted attachments.
- HostelMaintenanceRequest, Inspection and WorkRecord.
- Domain event/outbox and idempotency records as appropriate.

Use composite organisation/branch ownership constraints, tenant-scoped indexes and effective-dated history. Do not make a mutable current-bed field the only allocation truth.

## 8. Backend and API plan

Create a dedicated Hostel domain package following existing Spring module conventions. Controllers cover facility configuration, allocations, roll call, leave, meals, welfare, maintenance and reports. Application services own transactions/state transitions; repositories enforce tenant/branch scope; authorization checks permission and resource; events publish after commit; idempotency protects repeated submissions and later mobile sync.

Illustrative API families:
- /hostel/settings
- /hostel/buildings, /hostel/rooms, /hostel/beds
- /hostel/allocations
- /hostel/roll-calls
- /hostel/leave-requests
- /hostel/meals, /hostel/meal-attendance
- /hostel/welfare
- /hostel/maintenance
- /hostel/reports
- Parent-scoped routes following existing parent API conventions.

Final routes and DTOs require OpenAPI review and must follow the existing school-slug tenant path and branch context.

## 9. Web application

Show Hostel navigation only when subscription entitlement, organisation/branch effective settings and permissions allow it.

Screens: overview; buildings/blocks/floors; rooms/beds; allocations and approval queue; transfers/history; roll-call and exceptions; leave/exeat and actual movement reconciliation; meal plans/schedules/attendance; restricted welfare; maintenance/inspections; reports/configuration.

Backend enforcement is mandatory; hidden buttons are not security.

## 10. Mobile application

Add a Hostel feature using existing Kotlin Multiplatform data/domain/presentation patterns:
- Warden dashboard and assigned hostel.
- Roll-call capture.
- Leave status and authorised actions.
- Meal attendance.
- Maintenance capture.
- QR scanning only after server-side Hostel-specific validation.

Initial mobile delivery should be online-first. Offline roll-call/meal capture needs separate reconciliation design. Do not cache sensitive welfare records by default. Show pending/rejected sync outcomes if offline is later approved.

## 11. Finance, notifications and files

Reuse existing Finance fee catalogue, bills, transactions, receipts and adjustments. Define charge source/idempotency reference, billing cadence (term/month/week/day), proration for mid-period starts/ends, temporary/emergency charges, discounts/waivers, refunds/cancellations and whether unpaid bills affect eligibility. Do not assume service suspension.

Potential notifications: allocation approved/changed/ended; leave requested/approved/rejected; actual departure/return; overdue return; roll-call escalation; meal or safety notice. Define recipients and privacy. Welfare narrative must not appear in notifications.

Reuse file storage only with domain-specific ACLs; welfare attachments require stricter access than generic school assets.

## 12. Validation and security

- Reject cross-tenant/branch references.
- Reject inactive/out-of-service bed allocation.
- Enforce non-overlap and capacity transactionally.
- Make transfers atomic and auditable.
- Validate effective dates and status transitions.
- Leave approval cannot set departed/returned.
- Return cannot precede valid departure without explicit audited correction.
- Validate meal event against service/session policy.
- Restrict welfare and attachment access.
- Enforce linked-child access on every parent endpoint.
- Make state-changing requests idempotent.
- Audit corrections, overrides, approvals and exports.

## 13. Migration and deployment

Migrations are additive. Before production:
1. Finalise entity relationships, permission catalogue, composite FKs and indexes.
2. Test fresh schema and upgrade from current supported schema on disposable PostgreSQL matching deployed major version.
3. Test concurrency and tenant/branch isolation.
4. Review forward-repair strategy; do not assume destructive rollback is safe.
5. Run backend, web and mobile contract tests.
6. Deploy with module disabled by default.
7. Enable one pilot branch only after acceptance and explicit operational approval.

No live DB change is authorised.

## 14. Test strategy

Unit tests for allocation, leave, roll-call and meal state machines; repository tenant/branch tests; capacity race tests; permission/scope tests; parent linked/unlinked child tests; Gate integration tests proving approval is not movement and pickup rules remain intact; Finance idempotency/proration/reversal tests; notification privacy and recipient tests; audit tests; web route/permission/error-state tests; mobile online/QR tests; offline reconciliation only after approval; disposable-database migration tests.

## 15. Phased implementation proposal

- **H0 — Decisions/contracts:** enablement precedence, permissions, privacy, allocation lifecycle, Gate contract, billing, meal scope and offline policy.
- **H1 — Facility foundation:** settings, buildings, rooms, beds, capacity and configuration.
- **H2 — Boarding lifecycle:** categories, allocations, approvals, transfers, termination and history.
- **H3 — Residential operations:** roll call, presence, exceptions and leave/exeat with Gate references.
- **H4 — Meals:** plans, schedules, entitlements, attendance and prioritised kitchen operations.
- **H5 — Welfare/facilities:** restricted case management, maintenance and inspections.
- **H6 — Parent/Finance/notifications/reports:** after authoritative workflows stabilize.
- **H7 — Mobile/offline:** online first; offline after security and reconciliation approval.

## 16. Acceptance criteria

- Independent branch enablement subject to organisation setting and entitlement.
- Accurate facility and bed capacity.
- No concurrent overbooking or prohibited overlapping allocation.
- Full-time and temporary lifecycle history preserved.
- Atomic, auditable transfers.
- Roll call distinguishes presence, absence, leave and unresolved.
- Leave approval never implies actual departure/return.
- Gate remains authoritative for physical release.
- Meal entitlement and consumption remain separate.
- Welfare and files are restricted and audited.
- Parent sees only approved linked-child information.
- Finance uses existing records and idempotent references.
- Backend tenant/branch/permission/resource checks pass.
- No sensitive notification/report leakage.

## 17. Open decisions

1. Enablement precedence and wind-down on disablement.
2. Exact permission codes/default grants.
3. Boarding categories and eligibility policy.
4. Guardian authorisation requirements by category.
5. Hostel QR for roll call/meals: required, optional or deferred.
6. Roll-call defaults and escalation policy.
7. Kitchen inventory/procurement scope for first release.
8. Billing cadence, proration and unpaid-service policy.
9. Parent-visible fields and notifications.
10. Welfare retention, legal basis, safeguarding access and emergency policy.
11. Offline capture and reconciliation.
12. Exact Gate event contract for actual departure/return.

## 18. Boundary

Plan only. No code, migrations, runtime data, builds, commits to main, pushes to main or deployments are authorised.
