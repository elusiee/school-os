# School OS — Hostel and Transportation Integration Architecture

**Status:** Planning baseline only; not implementation approval  
**Repository baseline:** `main` at `827faea65735e0940c8fa0ec9b10eeb2febbcf14` (read-only assessment)  
**Product reference:** School OS User Guide, Edition 1.1, 27 November 2026

## 1. Purpose and principles

The repository assessment found no existing Hostel or Transportation domain implementation. These are new domains. Reuse School OS foundations rather than duplicating them.

- Keep the existing multi-tenant application and tenant database model unless later evidence justifies a change.
- Enforce tenant, organisation, branch, permission and resource-assignment checks in the backend.
- Keep subscription entitlement separate from organisation and branch operational enablement.
- Reuse existing RBAC, parent-child authorization, Finance, notifications, audit, files, reports and mobile foundations.
- Keep academic attendance, residential presence, transport passenger events and physical Gate movement distinct.
- Preserve operational history; corrections must be explicit and audited.
- No student login accounts. Student ID/QR identifies a student but is not an authentication credential.
- GPS location is never proof of passenger boarding or drop-off.
- Deliver incrementally, with migrations and production rollout separately approved.

## 2. Existing foundations and domain boundaries

Read-only assessment identified reusable foundations: tenant/branch request context; dynamic permission-code RBAC; student and guardian records; linked-child authorization; student ID-card QR identity; Gate arrival/movement/dismissal/pickup; Finance fee structures, bills, transactions, receipts and adjustments; notifications; audit; organisation-scoped files; reports; Kotlin Multiplatform mobile, authenticated branch-aware API client, camera QR scanning and offline attendance patterns.

These are not existing Hostel or Transportation functionality. Existing QR scanning resolves identity and Gate context; it does not authorize a transport allocation, route, stop, direction or trip. Existing offline attendance is not a transport event ledger.

| Domain | Meaning | Authority |
|---|---|---|
| Academic attendance | Presence in a class register | Existing academic attendance |
| Hostel presence | Whether an allocated boarder is accounted for residentially | New Hostel roll call |
| Transport passenger state | Whether a student boarded or was dropped on a trip | New Transport manifest/events |
| Gate movement | Actual school-boundary movement and release/pickup | Existing Gate and dismissal/pickup |
| GPS telemetry | Vehicle location reported by a tracking source | New Transport telemetry |

Do not infer one domain's status from another.

## 3. Module entitlement and enablement

Keep three controls separate:
1. Subscription entitlement: whether the commercial plan permits the module.
2. Organisation operational setting: whether the organisation enables it.
3. Branch operational setting: whether a specific branch enables/configures it.

Both modules are independently configurable at organisation and branch levels. A branch may run both, Hostel only, Transportation only, or neither, subject to entitlement and organisation policy.

**Proposed effective rule, requiring product sign-off:** subscription entitlement is required; organisation disablement blocks branch activation; with organisation enabled, branches choose independently; an unset branch defaults to disabled until configured. Disabling blocks new operations but never deletes history. Active beds, allocations, trips and unresolved events require a controlled wind-down decision before disablement. Every relevant API read/write enforces effective state.

## 4. Common authorization model

School OS authorizes by permission code, not role name. The User Guide distinguishes permission, role, assignment and scope. Add domain-specific permission codes and narrowly scoped default grants.

Every operation checks:
- authenticated user and tenant context;
- organisation and active branch;
- entitlement and effective module enablement;
- permission code;
- resource scope (provider, vehicle, trip, hostel, building, room or other resource);
- current assignment where applicable;
- record state and effective dates;
- linked-child relationship for parent access;
- audit and idempotency requirements.

### Drivers and attendants

Confirmed: every school-employed or contracted driver and attendant has an individual School OS account using existing role-based permissions.

- No shared bus accounts.
- Transport-specific least-privilege permissions only; no broad administration by default.
- Scope access to organisation, branch, provider and active vehicle/trip assignments.
- Require both permission and current assignment for operational actions.
- Ended contracts/assignments and disabled accounts revoke operational access.
- Temporary replacements are time-bounded and audited.
- Attribute scans, exceptions, trip actions and safety reports to the individual account.

## 5. Student QR and parent access

Reuse existing student ID-card QR identity where appropriate. Identity resolution is not authorization. Transport server checks must include active card/student, tenant/branch, active allocation, current trip/manifest, route, stop, direction, vehicle/operator assignment, event ordering and duplicate/replay protection.

Manual exceptions require dedicated permission, reason, actor, timestamp and audit. For Hostel, QR may assist roll call or meal attendance only after a separate Hostel authorization flow is designed. A Gate scan must not automatically become a Hostel event.

Reuse linked-parent authorization. Parent access is restricted to linked children. Parent-facing APIs must not expose other students, room-mates, welfare records, dietary details or unrestricted journey history. A parent request is not approval.

## 6. Cross-module integration contracts

Use explicit application services and domain events, not direct writes into another module's tables.

Hostel event candidates: allocation created/changed/transferred/ended; roll-call result; leave requested/authorised/approved/departed/returned; meal entitlement/attendance; welfare or maintenance event.

Transport event candidates: allocation activated/changed/ended; trip planned/assigned/started/paused/closed; passenger boarded/not-boarded/dropped/exception; telemetry received/stale/recovered/conflicted; inspection passed/failed; breakdown or incident.

Events should carry stable IDs, tenant/branch, aggregate identity, actor/source, event and recorded times, correlation/idempotency key and schema version. Avoid sensitive welfare details in broadly distributed payloads.

### Gate

Gate remains authoritative for physical school-boundary movement, dismissal and pickup. Hostel leave approval is not proof of departure. Actual Hostel departure/return may reference Gate events only after verifying their semantics and permissions; if inadequate, define an explicit integration contract. Bus arrival or trip closure does not prove each passenger crossed Gate. Never bypass pickup/dismissal controls.

### Finance

Reuse existing Finance bills, transactions, receipts, adjustments and refunds. No parallel ledger. Define charge source references, cadence, proration, discounts/waivers, refunds and idempotency before implementation. An operational allocation is not automatically payment eligibility. Financial reversal does not erase service history.

### Notifications

Reuse existing notifications and templates. Add domain event types, recipient rules and privacy filters. Publish after successful domain transactions. Delivery failure must not roll back a valid event. Never expose sensitive welfare narratives in push/email previews.

## 7. Mobile and offline architecture

Add separate Hostel and Transportation mobile features following existing Kotlin Multiplatform data/domain/presentation conventions and authenticated branch-aware API client.

Server remains authoritative for allocations, permissions, trip state and final event acceptance. Offline capture is not automatically trusted:
- persist unique client event ID, device, actor, capture time and relevant trip/manifest context;
- revalidate eligibility, event ordering, duplicate keys, trip status and actor assignment on sync;
- return accepted, duplicate, rejected or requires-review outcomes;
- show pending/rejected events clearly;
- do not trust device clock alone;
- do not assume generic request idempotency is a durable passenger event ledger.

Start online-first. Hostel roll-call/meal offline scope also needs explicit design. Sensitive welfare notes should not be cached offline by default.

## 8. Data, tenant isolation, audit and privacy

Keep domain data in the tenant database unless a specific shared-control-plane need is established. Follow composite organisation/branch foreign-key and uniqueness patterns; do not blindly copy older Gate schema patterns where stronger constraints exist. Use effective-dated records, transactional capacity/duplicate-event constraints and scoped external provider/device identifiers.

Audit sensitive create/update/approve/revoke/override/exception actions with actor, scope, reason, timestamp and correlation ID. Consider append-only event records for critical operational history; generic audit logging alone does not establish tamper resistance.

Restrict Hostel welfare and attachments to authorised safeguarding roles. Restrict GPS history to authorised transport operations. Define location and child-data retention, access logging, guardian consent/legal basis and data-subject handling with legal/product review before production. Minimise personal data in telemetry and notifications.

## 9. Proposed navigation

Hostel: Overview; Buildings/blocks; Rooms/beds; Boarding allocations; Roll call; Leave/exeat; Meals/feeding; Welfare/incidents (restricted); Facilities/maintenance; Reports.

Transportation: Overview; Fleet/vehicles; Providers; Drivers/attendants; Routes/stops; Student allocations; Trips/manifests; Boarding/drop-off; Live tracking/history; Maintenance/safety; Reports.

Parent portal: linked-child hostel summary, leave requests/history, transport summary, approved notifications and school-configured change requests only.

## 10. Delivery order

1. Confirm enablement, permissions, privacy, offline and Finance rules.
2. Define shared event envelope, audit, idempotency and tenant/branch schema standards.
3. Build each domain behind disabled module settings.
4. Implement authoritative backend lifecycle/invariants before UI.
5. Add parent, notifications and Finance after core workflows stabilize.
6. Add mobile online workflows; offline only after threat modelling.
7. Pilot one branch at a time; review audit and reports.
8. Expand only after explicit operational approval.

Parallel domain development is possible after shared contracts are agreed. Do not merge the domains' event tables or statuses.

## 11. Shared acceptance criteria

- Cross-tenant and cross-branch access fails at API/service level.
- Subscription entitlement and operational enablement are enforced.
- Branch disablement blocks new operations without erasing history.
- Driver/attendant actions require permission and active assignment.
- Parent APIs return linked children only.
- QR identity alone cannot authorize Hostel/Transport events.
- Academic, residential, passenger and Gate statuses remain distinct.
- Duplicate/replayed requests are safe and audited.
- Finance uses existing records without a parallel ledger.
- Notifications cannot leak restricted records.
- Offline events have explicit accepted/rejected/review outcomes.
- Migrations are tested on disposable databases before any live application.
- No production rollout without separate approval.

## 12. Open decisions

- Final enablement precedence, subscription downgrade and active-service wind-down.
- Exact permission codes and default role grants.
- Hostel/Transport offline scope and trust model.
- Finance cadence, proration, refunds and unpaid-service policy.
- Data retention and legal/privacy review.
- Parent-visible GPS/journey detail.
- GPS provider/device protocol, ingestion authentication, default interval, adaptive thresholds and retention.
- GPS conflict resolution and device provisioning/replacement.
- Exact Gate references for Hostel actual departure/return.
- Telemetry capacity and storage after pilot sizing.

## 13. Explicit boundary

Planning only. No final SQL, REST payloads, GPS vendor, legal conclusion, procurement, production migration or rollout is authorised by this document.
