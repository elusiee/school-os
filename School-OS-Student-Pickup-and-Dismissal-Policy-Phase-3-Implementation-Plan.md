# School OS - Student Pickup and Dismissal Policy Phase 3 Implementation Plan

**Document type:** Product and technical implementation plan  
**Status:** Planning complete; implementation not started  
**Scope:** Backend, school web, parent web/mobile, school mobile and Gate  
**Canonical source:** `School-OS-Student-Pickup-and-Dismissal-Policy-Remediation-Plan.md`

---

## 1. Objective

Deliver complete, tenant-safe Student Pickup and Dismissal Policy functionality across:

1. `school-os-api`
2. `school-os-frontend`
3. `school-os-mobile-app`
4. School web
5. Parent web and mobile
6. Staff Gate web and mobile
7. Student ID-card and pickup-credential scanning

This plan implements the existing approved business rules and architecture. It does not redesign the policy model or contradict the remediation and architecture decisions already approved.

No database change, source change, test change, migration execution or deployment is authorized by this document itself. Implementation may proceed only in subsequently approved implementation phases.

---

## 2. Approved policy decisions

The implementation must preserve these semantics:

- Independent departure is the default when no school restriction or active pickup requirement matches.
- A student may leave independently only after valid student-ID/Gate scan and explicit staff confirmation.
- Parent consent is not required for ordinary independent departure.
- Parent pickup preferences and school pickup requirements are separate concepts.
- A parent preference may require pickup for selected linked children.
- A school pickup requirement always takes precedence over a parent preference.
- A matching school dismissal restriction blocks independent departure and ordinary verified pickup.
- Only an authorized exceptional-release workflow may release a student when a restriction blocks ordinary release.
- Multiple matching pickup rules combine with OR.
- Multiple matching dismissal restrictions combine with OR.
- Conditions inside a rule use explicit AND/OR grouping.
- Branch timezone is authoritative. Browser and device timezone are not authoritative.
- Scheduled wall-clock dates and times use branch-local calendar semantics.
- Time ranges use inclusive start and exclusive end.
- Overnight ranges cross the next branch-local date.
- Date ranges use inclusive start and end dates.
- Backend policy evaluation is authoritative for every preview and release mutation.
- Legacy clients or routes must not bypass the shared evaluator.
- Verification alone does not release or consume a pickup credential.
- Release consumes a credential only as part of the confirmed transaction.
- Policy retrieval or expression failure blocks ordinary release.
- Audit/evaluation persistence failure blocks exceptional release and returns a service-unavailable/audit-failure outcome.

The rule target model supports whole-school, branch, class, section, student, guardian-linked children and age targets. Conditions support weekday, specific date, date range and time range.

---

## 3. Remediation prerequisite

R0-R7 of `School-OS-Student-Pickup-and-Dismissal-Policy-Remediation-Plan.md` are prerequisites for Phase 3 rollout.

The implementation audit identified the following unresolved correctness work:

1. R1: relationship reconciliation and independent-departure handling.
2. R2: whole-school versus branch scope and tenant-safe targets.
3. R3: schema-v2 nested AND/OR expressions.
4. R4: bulk-operation replay fingerprinting and atomicity.
5. R5: fail-safe retrieval and exceptional-release audit behavior.
6. R6: tenant/composite/database/concurrency integrity.
7. R7: server-side bypass and compatibility regression coverage.

Phase 3 must not be reported complete while R0-R7 remains unaccepted. The implementation also must not assume V126/V127 are authoritative. Live and staging application of V126/V127 requires separate approval.

---

## 4. Current implementation inventory

### 4.1 Backend

Existing reusable foundations:

- `GatePolicyEvaluator`
- `GatePolicyExpressionValidator`
- `GatePolicyManagementService`
- `GatePickupService`
- `StudentDismissalService`
- `GateService`
- `GateController`
- `ParentGateController`
- Pickup authorization, credential, release and notification structures
- Student dismissal authorization, decision, window, history and suspension structures
- Gate event snapshots and release audit structures
- V126/V127 additive policy and evaluation migration sources

Remaining or unsafe behavior:

- Normal and exceptional pickup paths do not consistently evaluate the shared school restriction/policy evaluator.
- Existing evaluator logic requires grants for independent departure instead of implementing the approved default.
- Legacy branch and dismissal branch-policy controls remain enforceable in parts of the backend.
- `pickupVerificationRequired` remains an active branch setting and can select legacy workflows.
- Expression support is not the approved schema-v2 target/condition model.
- Relationship reconciliation and bulk replay still have unresolved R1/R4 requirements.
- Whole-school and branch scope is not represented safely enough in every rule/target path.
- R5 fail-safe, audit persistence and R6 concurrency integrity require completion.
- R7 bypass and alternate-route regression coverage is incomplete.

### 4.2 School web

Existing relevant surfaces:

- `/gate`
- `/student-safety`
- Student detail and ID-card tools
- Gate settings
- Branch dismissal-policy editor
- Scanner and pickup operations
- Activity and pickup reports

Remaining gaps:

- Gate settings expose legacy branch `pickupVerificationRequired`.
- `DismissalPolicySettings` exposes branch self-dismissal, parent consent and school approval controls.
- Student Safety exposes legacy individual dismissal decisions.
- Student detail has no complete student pickup-requirement control.
- There is no approved departure-rule management experience with nested AND/OR expressions.
- Parent/whole-school/branch targeting is not represented in a complete rule editor.
- 24-hour native policy time controls do not consistently provide the approved 12-hour AM/PM interface.
- Navigation copy still describes legacy independent-dismissal behavior.

### 4.3 Parent web

Existing relevant surfaces:

- `/child-safety`
- Parent child summaries
- Pickup credential creation/view/cancel
- Gate timeline and presence
- Legacy self-dismissal consent controls

Remaining gaps:

- Parent UI presents independent-dismissal consent as an authorization decision.
- It does not expose complete pickup preferences for one, multiple or all currently linked children.
- It does not clearly distinguish school pickup requirements from parent preferences.
- It does not expose atomic bulk-operation receipts or reconciliation failures.
- Raw `HH:mm` or instant-format display can contradict branch-local AM/PM policy wording.

### 4.4 School mobile

Existing relevant surfaces:

- Gate dashboard, scanner and admin tabs
- Legacy Gate settings
- Student Safety
- Student detail/card tools
- Child Safety

Remaining gaps:

- Mobile Gate settings can still submit legacy branch pickup fields.
- Mobile Gate and Child Safety mirror legacy dismissal concepts.
- Mobile has no complete student-level pickup-requirement operation.
- Complex rule authoring is not implemented and is to remain web-first.
- Mobile policy times need consistent AM/PM formatting and safe branch-local round trips.
- Mobile endpoint access and permission catalogs need new rule/reconciliation operations.

### 4.5 Gate and scanners

Existing foundations:

- Camera QR scanning
- USB/Bluetooth HID coordination
- Shared scan coordinator
- Separate student-card and pickup-credential token workflows
- Student-card preview and explicit dismissal confirmation
- Pickup credential verification and release
- Exceptional release
- One-time credential consumption

Remaining gaps:

- Protected departures can split legacy preview/pickup paths without a single policy outcome.
- Some picker flows expose multiple release actions even when a restriction or requirement is active.
- The UI must show a clear restriction/pickup/fail-safe outcome before release.
- The verified student photo must be visible or a specific missing-photo explanation must be shown.
- Credential entry must avoid browser password-manager/autofill behavior.
- The final release transaction must consume credentials and write policy/audit outcomes atomically.

### 4.6 API contracts and permissions

Existing contract surfaces include:

- Branch dismissal-policy GET/PUT
- Student dismissal authorization GET/PUT/suspend/reinstate
- Parent dismissal authorization GET/PUT
- Gate dismissal preview/confirm
- Pickup verify/release/exceptional-release
- Legacy settings DTO fields

Remaining work:

- Remove obsolete branch and independent-dismissal fields from active DTOs/contracts after compatibility staging.
- Add school departure-rule and student pickup-requirement APIs.
- Add parent bulk pickup-preference APIs and reconciliation APIs.
- Add operation receipts, payload fingerprints and replay/conflict semantics.
- Regenerate and reconcile OpenAPI YAML/JSON operation IDs and generated client models.
- Make rule, reconciliation, bulk preference and exceptional-release permissions explicit.
- Preserve tenant and resource scope for ordinary staff and cross-branch school-owner access.

---

## 5. Target application changes

## 5.1 Backend

### Policy model and evaluator

Implement one shared server-side evaluator that produces typed outcomes:

- `ALLOW_INDEPENDENT`
- `REQUIRE_PICKUP`
- `BLOCK_RESTRICTION_OR_FAIL_CLOSED`

The evaluator must use:

- Active student and branch
- Current enrollment/class/section
- Student age
- One resolved guardian/parent mapping
- Relationship reconciliation state
- Active school rules
- School pickup requirements
- Parent pickup preferences
- Branch timezone
- A consistent transaction snapshot

Use schema-v2 nested expressions with deterministic AND/OR evaluation. Unknown versions, invalid expressions, stale snapshots and repository failures fail closed for ordinary release.

### Rule management

Add or complete APIs for:

- Departure restriction create/list/update/activate/disable
- Whole-school and branch rule scope
- Class, section, student, guardian and age targets
- Weekday, specific-date, date-range and time-range conditions
- School pickup requirements
- Student-effective-policy preview
- Rule history and effective explanation

Preserve rule version and effective-date checks. Rule edits must not race policy evaluation to inconsistent snapshots.

### Parent preferences

Implement parent pickup-preference reads and updates with:

- Exactly one active, tenant-owned mapping
- Explicit reconciliation status
- One, multiple or all-currently-linked child selection
- Atomic bulk validation and mutation
- Operation receipt, payload fingerprint and replay behavior
- FAILED receipt with child and validation reason
- Parent snapshot and append-only history

A parent preference cannot gain age/class/section/guardian targeting or override a school requirement/restriction.

### Relationship reconciliation

Add explicit administrator reconciliation for:

- Zero parent mappings
- Multiple parent mappings

Zero-link resolution requires explicit selection of an existing tenant-owned parent and explicit creation of the mapping. Multiple-link resolution requires explicit selection of the authoritative parent for preference management without deleting or merging other mappings.

### Release and movement enforcement

Route every server-side release and movement mutation through the shared evaluator:

- Gate departure
- Dismissal preview
- Dismissal confirm
- Pickup verify
- Normal pickup release
- Exceptional pickup release
- Legacy/internal departure/pickup entry points

Verify and release must remain separate operations. Credential consumption occurs only after the confirmed release transaction succeeds.

### Database and concurrency

Complete V128/V129 or approved replacement migrations only after existing V125 history and remediation compatibility are confirmed in disposable PostgreSQL.

Required guarantees:

- Tenant-composite foreign keys and target validation
- Explicit rule scope
- JSONB expression constraints
- Append-only relationship/history and evaluation records
- Operation fingerprint and status constraints
- Student movement locks
- Credential/authorization row locks
- Rule/version row locks
- Duplicate-release prevention
- Same-transaction policy snapshot and event/release/audit persistence

Do not modify V126 or V127. Legacy structures remain historical and compatibility-only.

### API contracts

Regenerate all generated and static API artifacts from authoritative source contracts. Remove obsolete active fields only after compatibility behavior is established.

---

## 5.2 School web

### Gate settings

Remove from active Gate settings:

- Branch `pickupVerificationRequired`
- Legacy branch dismissal-policy controls
- Legacy parent-consent/self-dismissal copy

Keep unrelated arrival, school-day, location and reporting settings.

### Departure-rule management

Add an authenticated design-system page for:

- Whole-school or branch scope
- Restriction and pickup requirement categories
- Nested AND/OR expression builder
- Whole-school, branch, class, section, student, guardian and age targets
- Weekday, date and time conditions
- Effective dates, status and version
- Plain-language rule summary
- Preview against selected student
- Create, update, activate, disable and history operations

Rules must explain when they block independent departure, require pickup or fail closed.

### Student-level pickup requirements

Add pickup-requirement controls to the individual student detail or Student Safety area:

- Effective school requirement
- Effective source and rule identifiers
- Effective dates
- Preview outcome
- History
- Clear permission and tenant/branch scope

Do not expose legacy independent-dismissal grants as replacements.

### Gate workflow

For each departure scan:

1. Show student identity and photo or an explicit missing-photo state.
2. Run server policy preview.
3. Show independent-departure, pickup-required or restriction/fail-closed outcome.
4. For pickup-required outcomes, open protected credential entry and collector review.
5. For restriction or fail-closed outcomes, offer exceptional release only to staff with permission.
6. Require explicit confirmation and mandatory exception reason where applicable.
7. Show server-side success or actionable failure.

Credential fields must prevent browser password-manager/autofill behavior.

### Navigation and copy

Update navigation descriptions and labels:

- Gate: current movement/policy operations
- Student Safety: effective pickup/dismissal status and reconciliation
- Remove copy promising that individual consent permits a student to go home alone

### Time controls

Use explicit 12-hour hour, minute and AM/PM controls. API wire values remain unambiguous and test round trips against branch-local wall-clock semantics.

---

## 5.3 Parent web

Replace the legacy independent-dismissal tab/section with:

- One-child pickup preference
- Multi-child bulk pickup preference
- All-currently-linked-children snapshot
- Weekday/date/time schedule editor
- Enabled/disabled state
- School-imposed requirement status
- Reconciliation/error state
- Operation receipt and retry guidance

Clearly state that:

- Parent preferences cannot override school requirements.
- A school restriction blocks both independent departure and ordinary pickup.
- A credential or authorization is a separate pickup workflow.
- Selecting all children captures only the currently linked set.

Preserve existing pickup authorization, credential creation, QR, expiry and cancellation workflows.

Use existing `PageHeader`, `Card`, `Field`, `Input`, `Textarea`, `Button`, design-system primitives and app tokens.

---

## 5.4 Parent mobile

Replace legacy Child Safety dismissal consent with complete pickup-preference management:

- One, multiple or all-linked-child selection
- Schedules and time ranges
- Atomic bulk feedback
- School requirement visibility
- Reconciliation status
- Clear school precedence
- Existing credential authorization and timeline behavior

Use existing Compose design-system components and AM/PM formatters. Unlinking must immediately stop a preference's applicability. Future child links must not silently join a saved all-linked snapshot.

---

## 5.5 School mobile

Remove legacy branch Gate and dismissal controls as backend compatibility permits.

Retain essential mobile operations:

- Student effective pickup/policy status
- Student-level pickup requirement view/update
- Gate preview and confirmed independent departure
- Protected pickup verification/release
- Exceptional release
- Reconciliation status
- Camera and HID scanning

Advanced nested-rule authoring remains web-first. Mobile must consume the same backend validation and policy semantics.

Update mobile:

- Gate models
- Child Safety models
- Endpoint access rules
- Permission catalog
- Navigation copy
- AM/PM time presentation

---

## 6. Permissions and navigation

Preserve existing permissions where appropriate:

- `GATE_DASHBOARD_VIEW`
- `GATE_DEPARTURE_RECORD`
- `GATE_SETTINGS_MANAGE`
- `GATE_STUDENT_DISMISSAL_MANAGE`
- `PICKUP_VERIFY`
- `PICKUP_RELEASE`
- `PICKUP_EXCEPTIONAL_RELEASE`

Add explicit rule/reconciliation permissions or resource operations only after a focused authorization review. Do not create separate school-owner bypasses that weaken tenant checks.

Required authorization behavior:

- `SCHOOL_OWNER`: full policy and reconciliation authority within its own tenant and permitted cross-branch scope.
- Ordinary staff: exact organization, branch and resource permissions.
- Parent: only authenticated parent/guardian and active tenant-owned child mappings.
- Exceptional release: active staff, matching organization, exact permission and mandatory reason.

Update web and mobile navigation gates to remove obsolete independent-dismissal labels and expose only permission-backed operations.

---

## 7. Scanner and Gate integration

Keep student ID cards and pickup credentials distinct:

- Student ID card: identifies an active student and initiates departure preview.
- Pickup credential: authenticates/authorizes a verified collector and is consumed only on release.
- Legacy `GATE:<studentId>`: compatibility lookup only where tenant-safe; never a credential or pickup authentication.

Preserve:

- Camera QR
- HID framing and recovery
- Shared scan coordination
- Duplicate scan suppression
- Tenant and branch validation
- On-campus and duplicate-departure checks

The UI must handle:

- Valid independent departure
- Pickup credential required
- Restriction blocked
- Policy unavailable/fail closed
- Missing photo
- Invalid or consumed credential
- Duplicate departure
- Concurrent release
- Exceptional-release permission denied
- Audit persistence failure

---

## 8. API contract work

Update:

- Backend controller DTOs
- OpenAPI YAML
- Generated TypeScript models and hooks
- OpenAPI operation IDs
- Mobile KMP API models
- Web and mobile endpoint access mappings
- Permission catalogs
- Static contract snapshots
- API documentation

Compatibility:

- Preserve old APIs only where they remain safe.
- Backend must reject obsolete writes that would bypass new evaluator behavior.
- If a legacy client cannot complete a safe workflow, return actionable update-required responses.
- Do not silently accept an obsolete branch setting or legacy dismissal grant as a replacement for policy evaluation.
- Coordinate backend and client rollout; do not report frontend completion while legacy enforcement remains active.

---

## 9. Implementation stages

### Stage P3-1 - Backend remediation acceptance

Complete and verify R0-R7 findings:

- R1 relationship reconciliation
- R2 scope/targets
- R3 expression-v2
- R4 bulk replay/atomicity
- R5 fail-safe and audit behavior
- R6 tenant/concurrency integrity
- R7 bypass compatibility

Acceptance:

- Focused server tests pass.
- No known bypass route.
- Fail-safe and audit behavior meet the approved outcomes.
- Migration rehearsal plan is separate and approved.

### Stage P3-2 - Database rehearsal

Prepare the approved forward-only migration split:

- V125 baseline
- V126
- V127
- approved V128/V129 or equivalent

Acceptance:

- Disposable PostgreSQL rehearsal succeeds.
- Append-only and privilege behavior works.
- Tenant composite constraints reject cross-tenant writes.
- Legacy data remains present and untouched.
- Live school/admin databases are not modified.

### Stage P3-3 - Backend API and contract completion

Deliver rule, preference, reconciliation, preview and enforcement APIs.

Acceptance:

- OpenAPI/source contracts agree.
- All release entry points call the shared evaluator.
- Credential and event transitions are atomic.
- Legacy routes are safe or return update-required responses.

### Stage P3-4 - School web

Remove legacy controls and add rule/student/policy/Gate workflow UI.

Acceptance:

- No active branch pickup or self-dismissal control remains.
- Rule editor and preview work for the required target/condition model.
- Gate flow shows all four safe outcomes.
- Permission and tenant scope are enforced visibly and on the server.

### Stage P3-5 - Parent web/mobile

Replace independent-dismissal UI with pickup preference management.

Acceptance:

- One/multiple/all-linked child operations work.
- School requirements cannot be overridden.
- Bulk replay and failed-child outcomes are understandable.
- Link/unlink/reconciliation behavior is correct.
- Existing credential workflows remain usable.

### Stage P3-6 - School mobile

Add essential student-level, policy and Gate operations.

Acceptance:

- Legacy branch dismissal controls are removed or compatibility-only.
- Camera/HID workflows use the common policy preview/release flow.
- Parent mobile preference operations match web semantics.
- Advanced authoring remains web-only.

### Stage P3-7 - Cross-platform verification

Run backend, web and mobile focused suites plus contract/diff checks.

Acceptance:

- No known contract mismatch.
- No policy bypass.
- All exit outcomes are auditable.
- Real PostgreSQL and real-browser checks are recorded separately if unavailable.

### Stage P3-8 - Coordinated rollout

Roll out in this order:

1. Backend remediation and contract compatibility
2. Database migration rehearsal and approved production approval
3. School web
4. Parent web and mobile
5. School mobile
6. Gate
7. Legacy control cleanup

Legacy controls may remain only as read-only compatibility/audit records, not authoritative configuration.

---

## 10. Test plan

### PostgreSQL integration

- V125 to V126 to V127 to approved remediation migration succeeds.
- Append-only update/delete restrictions.
- Cross-tenant parent, student, branch, class, section, guardian and reconciliation writes fail.
- Parent snapshots reject out-of-tenant child/parent references.
- Bulk operation replay and changed-payload conflict.
- Failed bulk receipt and rollback.
- Concurrent duplicate release.
- Concurrent rule edit/policy release.
- Credential consume once and no consume on verify.
- Exceptional release and audit persistence rollback.
- Legacy overlap constraints remain isolated from new overnight expressions.

### Service/evaluator

- Zero, one and multiple parent mappings.
- Zero-link independent departure remains allowed but preferences remain blocked.
- Explicit reconciliation restores preference applicability only to the selected parent.
- Whole-school rule applies across every tenant branch.
- Branch rule applies only to its branch.
- Class, section, student, guardian and age targets.
- Nested `AGE AND (CLASS OR CLASS)`.
- Parent OR composition.
- Restriction plus pickup requirement.
- Ordinary pickup blocked by restriction.
- Fail-safe parser/repository error blocks ordinary release.
- Authorized exceptional release succeeds with reason and audit.
- Audit unavailable blocks exceptional release.
- 12-hour/24-hour round-trip and branch-local 02:00/14:00 behavior.

### Gate regression

- Every server-side release entry point enforces policy.
- Legacy route cannot bypass an active restriction.
- Student ID QR cannot serve as pickup credential.
- Verify-only does not consume.
- Confirmed release consumes once.
- Concurrent departure is rejected.
- Concurrent normal and exceptional release is prevented.
- Missing photo is descriptive rather than silently accepted.
- Autofill-resistant credential fields.
- HID and camera scans produce the same preview/release outcomes.

### Web/mobile

- Existing web and mobile Gate tests updated for policy outcomes.
- Rule editor validation and preview.
- Parent one/multiple/all-linked preference updates.
- Bulk receipt, changed payload and failed child UI.
- 12-hour AM/PM round trips.
- Permission-hidden controls and backend-forbidden operations.
- Navigation/copy no longer presents independent dismissal as a grant.
- Mobile host, shared and platform tests pass where available.
- Real-browser verification is required before rollout acceptance.

---

## 11. Acceptance criteria

Phase 3 is complete only when:

1. R0-R7 remediation is accepted.
2. No branch or legacy flag can authorize or bypass current policy.
3. Independent departure is allowed by default when no restriction or pickup requirement matches.
4. School restrictions block ordinary independent and verified-pickup release.
5. School pickup requirements override parent preferences.
6. Parent preferences support one, multiple and all-currently-linked children.
7. Relationship reconciliation is explicit and auditable.
8. Every preview/release mutation uses the shared evaluator.
9. Exception release requires permission, reason, identity and durable audit.
10. Policy/audit failure fails closed.
11. Credential verification and consumption are distinct.
12. School web supports rule management and student requirement operations.
13. Parent web/mobile manage pickup preferences, not independent-dismissal consent.
14. School mobile supports essential policy and Gate operations.
15. Legacy UI controls are removed or compatibility-only.
16. API contracts, mobile models and permissions are synchronized.
17. Focused tests pass and known infrastructure blockers are reported plainly.
18. PostgreSQL and real-browser acceptance are completed or explicitly blocked.

---

## 12. Explicitly excluded

- Automatic parent-student relationship inference or merging
- Silent conversion of legacy policy data into new rules
- Silencing historical Gate or dismissal records
- Direct historical migration rewrites
- Parent ability to override school policy
- Student ID QR as pickup authentication
- Client-side policy authority
- Complex mobile rule authoring in the initial Phase 3 delivery
- Main database or protected environment migration execution
- Commit, push, deployment or production configuration changes

---

## 13. Rollout gate

Rollout is blocked until the following evidence exists:

- Approved remediation implementation
- Rehearsal migration success
- Backend bypass tests
- PostgreSQL integration evidence
- Web/mobile focused tests
- Contract synchronization
- Security and permission review
- Real-browser Gate/policy verification
- Explicit operator reconciliation procedures
- Approved rollback and compatibility procedure

If dedicated PostgreSQL or real-browser environments remain unavailable, mark those items explicitly unverified rather than overstating acceptance.
