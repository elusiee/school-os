# School OS - Student Pickup and Dismissal Policy Remediation Plan

## Status and scope

**Implementation has NOT yet been authorized.** This document is a remediation plan under refinement. It records approved policy requirements and proposed remediation work, but no implementation activity is authorized until this plan is explicitly approved and implementation is separately authorized.

Work must preserve existing changes and proceed only in subsequently approved phases. This document does not itself authorize source, migration, test, database or deployment changes.

The initial audit and the latest reinspection both identify branch `main` at `26e2cb698c1f6085f7bf9ed54e244b7f80f34c07`. The latest complete worktree inventory has 155 tracked unstaged changes and 112 untracked files, with no staged or deleted paths. It includes substantial pre-existing Gate, Parent Portal, OpenAPI, mobile, test, and migration work; the remediation plan itself is untracked. Preserve all of it. In particular, do not overwrite or revert parent-facing copy, Gate flows, migration files, or other work already present in the worktree.

The current school migration directory contains sequential source files V1-V127. The live `school_db` verified baseline remains V125; V126 and V127 exist as repository migrations but are not confirmed applied to `school_db`. Several remediation Gate migrations and related implementation files are untracked in the current worktree. Live local read-only inspection has now verified:

- `school_db` is PostgreSQL 18.6, has 125 successful Flyway rows, no failed rows, and source/history script names match V1-V125 exactly.
- `school_admin_db` is PostgreSQL 18.6, has 27 successful Flyway rows, no failed rows, and source/history script names match V1-V27 exactly.
- No staging or production database was accessed.
- `school_db` contains 34 students, 11 parent-student mappings, 2 Gate configurations, 5 legacy dismissal-policy windows, 6 legacy dismissal-policy classes, 1 student dismissal authorization, 1 legacy dismissal decision, 6 legacy dismissal history rows, 14 pickup authorizations, 14 pickup credentials, 6 pickup release records and 28 Gate events.
- 23 students currently have zero linked parent accounts; 11 have exactly one. No student in the live local data currently has multiple links.
- Both live branch Gate configurations have `pickup_verification_required = TRUE`. One live branch has self-dismissal enabled and one has it disabled.
- Live branches use `Africa/Lagos`; branch timezone is stored in `branches.timezone`.
- Live policy/relation tables retain V65/V122-V125 structures, including `TIME` wall-clock columns, `TIMESTAMPTZ` event/authorization timestamps, JSONB Gate snapshots and `btree_gist` overlap constraints.

These findings are read-only evidence. They do not authorize data backfill, relationship reconciliation, migration execution or data cleanup.

### Phase 1 implementation status

- **V126 is implemented as the additive foundation migration** and V127 is the additive evaluation-audit migration.
- V126 and V127 were executed only against disposable PostgreSQL rehearsal databases; they were not executed against `school_db`, `school_admin_db`, staging or production.
- The migration creates policy-rule headers, relational scope/target rows, parent/child snapshot membership, relationship reconciliation and history, rule append-only history and bulk-operation receipt structures.
- V127 creates append-only policy evaluation snapshots for independent departure, pickup-required, restriction-blocked and fail-closed outcomes.
- Tenant-aware composite foreign keys, branch/class/section/student/guardian target validation, strict JSONB expression validation, append-only triggers and history revoke statements are implemented.
- Spring application context and repository initialization were verified against disposable tenant/admin databases.
- The JSONB expression contract uses schema version 1 with `AND`/`OR` groups and `WEEKDAY`, `SPECIFIC_DATE`, `DATE_RANGE`, and `TIME_RANGE` leaves. It allows branch-local overnight time ranges and limits expression depth to 6, children to 32 and nodes to 128.
- The migration preserves legacy Gate, pickup, dismissal and relationship tables. It contains no insert/update of legacy branch settings, no legacy grant conversion and no parent-student relationship resolution.
- JPA entities, repositories, enums and a server-side expression validator are present.

### Phase 2 backend implementation status

- A shared `GatePolicyEvaluator` evaluates active V126 rules using branch-local date/time, nested AND/OR expressions, relationship resolution, school/parent rule precedence and tenant-scoped targets.
- Independent student dismissal preview/confirmation and normal/exceptional pickup release now call or recheck the shared evaluator.
- Exceptional release is restricted to matching school restriction or fail-closed policy states.
- Student-level school pickup requirements, school dismissal restrictions and parent bulk pickup preferences are exposed through the existing Gate/Parent Gate controller APIs.
- Parent bulk preferences use an operation receipt and payload fingerprint. Atomicity and relationship validation are implemented transactionally in the management service.
- Web/mobile UI and legacy API cleanup are deferred beyond the Phase 2 backend scope.

### Audit status and remediation gate

The completed implementation phase is **not ready for production rollout**. Read-only implementation audit found:

- Independent departure is incorrectly fail-closed for students with zero or unresolved parent mappings.
- Whole-school and branch rule scope is not represented safely enough in the current rule header/target combination.
- The JSONB expression engine supports time/date/weekday leaves but not the approved grouped target leaves needed for AGE AND (CLASS OR CLASS) combinations.
- Completed bulk-operation replay does not compare a changed payload fingerprint before returning the previous result.
- Parent bulk failures do not consistently leave an explicit FAILED receipt and affected-child/audit outcome.
- Parent, reconciliation, snapshot and target references need stronger tenant/composite checks.
- Repository/DB failures in policy evaluation are not converted into a single explicit fail-safe exceptional-release path.
- The evaluator is not covered by behavioural tests for restrictions, nested targeting, parent OR composition or concurrent release.
- Existing legacy branch and dismissal endpoints remain present and require compatibility handling, but must not be allowed to bypass the shared evaluator.

The remediation plan below is mandatory before any further rollout or production migration. It is additive and preserves V126/V127; it does not edit or repair historical migrations.

## Remediation findings and implementation sequence

### R0 - Freeze the current unsafe behavior

1. Keep V126/V127 non-authoritative until remediation migration(s) are rehearsed.
2. Do not apply V126/V127 or dependent policy enforcement changes to `school_db` or `school_admin_db`.
3. Keep legacy Gate release behavior as backward-compatible fallback only; the remediation work must make every preview/release mutation call the shared evaluator.
4. Preserve V126/V127 rows, trigger and append-only structures as historical implementation evidence; no historical migration may be altered.

**Affected state**
- `GatePolicyEvaluator`
- `StudentDismissalService`
- `GatePickupService`
- `GatePolicyManagementService`
- V126 and V127

### R1 - Relationship reconciliation and independent-departure correction

The evaluator must separate parent-link reconciliation from ordinary independent-departure eligibility.

1. Count active mappings by organization and student.
2. A zero mapping or multiple mappings creates reconciliation state but does **not** by itself prohibit independent departure.
3. Zero/multiple reconciliation states disable only parent-preference applicability and require explicit school reconciliation.
4. A one-mapping student with no reconciliation row is ordinarily eligible for independent departure unless a school restriction or pickup requirement matches.
5. A multiple mapping can become authoritative only after an administrator explicitly resolves the case. Resolution must name the resolved parent and preserve all other mapping history; it must not silently merge or delete another mapping.
6. **Zero-link resolution:** an authorised administrator explicitly selects an existing tenant-owned parent account and explicitly creates the missing parent-student mapping. The new mapping and reconciliation resolution are committed atomically and recorded in append-only relationship history. The school does not infer or guess a parent.
7. **Multiple-link resolution:** an authorised administrator explicitly selects the parent account that becomes authoritative for pickup-preference management. The reconciliation record stores the selected parent, resolving administrator, reason and timestamp. No other mapping is silently deleted or merged. Any extra existing mappings remain visible in preserved relationship history and become non-authoritative for preference management until separately and explicitly changed through the existing relationship workflow.
8. Parent preference APIs must require exactly one active, tenant-owned mapping to the authenticated parent and a resolved reconciliation state when unresolved.
9. `GatePolicyEvaluator` must ignore parent preference rules until this relationship test passes.
10. Normal independent-departure evaluation must continue to require active student, arrival state, branch timezone, no restriction and no pickup requirement.

**Affected components**
- `GatePolicyEvaluator`
- `ParentStudentMappingRepository`
- `GateParentRelationshipReconciliation`
- `GateParentRelationshipReconciliationRepository`
- `GateParentRelationshipHistory`
- `GatePolicyManagementService.flagParentRelationship`
- `GatePolicyManagementService.resolveParentRelationship`
- `GateController` reconciliation endpoints
- `ParentGateController` preference endpoint

**Forward-only migration implications**
- Add an organization ownership column and relationship history/link lifecycle only through a new migration such as V128.
- Introduce tenant-composite mapping constraints only after an explicit read-only inventory identifies cross-tenant anomalies.
- Do not silently rewrite `parent_student_maps` or existing relationship history.
- If cross-tenant mappings are discovered, retain them for reconciliation and block parent preference/evaluation use until explicitly resolved.

### R2 - Whole-school and branch target correction

The rule header must represent scope separately from target rows.

1. Add rule scope only as `WHOLE_SCHOOL` or `BRANCH`.
2. **Scope semantics:** `WHOLE_SCHOOL` means the rule applies across all branches within exactly one organization/tenant. It must set `branch_id = NULL` and must be returned for every branch in that tenant.
   - Do not use or introduce an ambiguous `ORGANIZATION` scope label for a rule; if a term is needed in API/UI text, say "whole school" or "tenant".
   - `BRANCH` means exactly one tenant-owned branch. It must set `branch_id` to that branch and must not be returned for sibling branches.
3. `BRANCH` rules must set `branch_id` to exactly the target branch and must not be returned for other branches.
4. `CLASS` and `SECTION` rules must carry tenant and branch context and validate the referenced class/section against the organization and, for sections, the branch.
5. `STUDENT` targets must use `(organization_id, branch_id, student_profile_id)` where the branch is known.
6. `GUARDIAN` targets must use `(organization_id, guardian_user_id)` and the resolved mapping, not an arbitrary parent ID.
7. `AGE_RANGE` targets must remain valid and tenant-safe.
8. Target matching must evaluate target leaves with explicit AND/OR grouping rather than a flat first-match-returns-true loop.

**Affected components**
- `GatePolicyRule`
- `GatePolicyRuleTarget`
- `GatePolicyRuleTargetRepository`
- `GatePolicyRuleRepository.findActiveForScope`
- `GatePolicyManagementService.createDismissalRestriction`
- `GatePolicyManagementService.updateDismissalRestriction`
- `GatePolicyEvaluator.targetMatches`
- V128 migration constraints and rule-scope columns

### R3 - Expression engine v2

Replace the current flat target-or expression model with one schema-v2 expression tree that can mix target and condition leaves in nested AND/OR groups.

Required expression nodes:
- Group: `{"op":"AND|OR","children":[...]}`
- Branch: `BRANCH`
- Whole school: `WHOLE_SCHOOL`
- Class: `CLASS`
- Section: `SECTION`
- Student: `STUDENT`
- Guardian: `GUARDIAN`
- Age range: `AGE_RANGE`
- Weekday: `WEEKDAY`
- Specific date: `SPECIFIC_DATE`
- Date range: `DATE_RANGE`
- Time range: `TIME_RANGE`

Required examples:
- `AGE_RANGE 10-12 AND (CLASS JSS1 OR CLASS JSS2)`
- `JSS1A AND (WEEKDAY Monday OR WEEKDAY Wednesday)`
- `GUARDIAN X AND (WEEKDAY Monday OR WEDNESDAY) AND TIME_RANGE`
- `STUDENT X AND DATE_RANGE`

Validation:
- Schema version is explicit and unknown versions fail closed.
- Preserve strict integer weekday values and reject duplicates.
- Reject unknown fields, unknown operators, unknown node types, empty groups, cyclic/cyclic-like structures, invalid dates, invalid times and contradictory ranges.
- Limit depth, child count and total nodes consistently in Java and SQL.
- Overnight time ranges remain valid: start may be later than end and evaluation crosses the next local date.
- Date ranges use inclusive start/end dates.
- Time ranges use inclusive start/exclusive end.
- Branch timezone remains the authority; browser/device timezone is ignored.

Evaluation:
- Evaluator returns a deterministic typed result for AND/OR nodes.
- A school rule expression and all targets are evaluated in one transaction snapshot.
- Parent preference expressions must not gain age/class/section/guardian targeting.
- Rule version and effective date/status are checked atomically with expression evaluation.

**Affected components**
- `GatePolicyExpressionValidator`
- `GatePolicyEvaluator.evaluateExpression`
- `GatePolicyRule.expression`
- V126 expression constraints
- V128 forward-only expression migration/compatibility
- Future API DTO mappings

### R4 - Bulk replay and atomicity

Use the existing `gate_policy_bulk_operations` and attendance operation receipt patterns.

1. Acquiring the operation begins with:
   - organization, operation ID, parent ID and payload fingerprint;
   - transaction advisory lock or row lock;
   - organization-scoped receipt lookup.
2. On COMPLETED receipt, fingerprint the canonical submitted payload and return the original result only if identical.
3. On COMPLETED receipt with changed payload, reject with conflict and do not mutate.
4. On PROCESSING receipt, prevent concurrent duplicate mutation or safely return conflict/retry guidance.
5. Failed prevalidation must create/update a FAILED receipt with failed child ID and validation reason.
6. Validation of every child, relationship, reconciliation, expression and policy occurs before preference mutations.
7. All selected child snapshots or removals are committed in one transaction.
8. An exception rolls back rule, snapshot, history and receipt changes consistently.
9. Only after transaction commit may the operation be marked COMPLETED.
10. For a disable operation, remove only matching child snapshots and disable the rule only when no snapshots remain.
11. Bulk operation outcome and actor identity remain auditable.

**Affected components**
- `GatePolicyBulkOperation`
- `GatePolicyBulkOperationRepository`
- `GatePolicyManagementService.updateParentPreferences`
- `GatePolicyRuleStudentRepository`
- `GatePolicyRuleHistory`
- V128 operation constraints/indices

### R5 - Fail-safe policy retrieval and exceptional release

Ordinary release paths must distinguish three outcomes:
- `ALLOW_INDEPENDENT`
- `REQUIRE_PICKUP`
- `BLOCK_RESTRICTION_OR_FAIL_CLOSED`

Separate policy retrieval/evaluation failure from audit/persistence failure:

- **Policy retrieval/evaluation failure:** repository read, rule parse, expression parse/evaluation or policy snapshot failure is converted into an explicit fail-closed evaluation result. Ordinary independent and ordinary verified-pickup release are blocked.
- **Exceptional release remains eligible for a policy failure:** exceptional release may proceed only if the policy failure is represented as a `FAIL_CLOSED` result, the acting staff is authorised and active, `PICKUP_EXCEPTIONAL_RELEASE` permission is present, collector identity is valid, a mandatory reason is supplied, and the exceptional release event plus audit outcome can be durably committed.
- **Audit/persistence failure:** if the append-only evaluation/audit repository or event transaction cannot durably persist the required release and audit records, exceptional release is blocked and a service-unavailable/audit-failure response is returned. It must never become an unaudited bypass.
- The failure itself should be represented in server logs and, where the audit repository is available, in `gate_policy_evaluations` or the existing audit ledger.

Exceptional release may proceed only when:
- the result is `BLOCK_RESTRICTION` or `FAIL_CLOSED`;
- the staff account is active and in the same organization;
- `PICKUP_EXCEPTIONAL_RELEASE` permission is present;
- collector identity is valid;
- mandatory reason is present;
- the exceptional release event and audit/outcome are committed in the same transaction.

If the audit repository or append-only evaluation repository is unavailable, exceptional release must fail and return service unavailable rather than become an unaudited bypass. The transaction must not write an exceptional event or consume any pickup credential if audit/evaluation persistence fails.

**Affected components**
- `GatePolicyEvaluator`
- `GatePolicyEvaluationRepository`
- `GatePickupService.release`
- `GatePickupService.exceptionalRelease`
- `StudentDismissalService.preview`
- `StudentDismissalService.confirmDeparture`
- `GateService.recordDeparture`
- `GateController` and `ParentGateController`
- `AuditService`

### R6 - Tenant, database and concurrency integrity

V128 must establish tenant-consistent composite relationships for:
- parent and guardian users;
- students and student snapshots;
- branches and branch-scoped rules;
- class, section and age/target records;
- reconciliation records and history;
- bulk operations and failed student IDs;
- policy evaluation actors/events.

The migration must:
- add composite unique indexes where references require `(organization_id, id)`;
- add composite foreign keys rather than direct user/student/branch IDs where scope is tenant-sensitive;
- add target triggers or CHECK constraints that validate polymorphic target resources;
- add reconciliation linkage without automatically merging mappings;
- preserve and append relationship history;
- revoke mutation privileges on append-only tables;
- keep V126/V127 as historical migrations.

**Affected components**
- V128/V129 as required
- `gate_policy_rules`
- `gate_policy_rule_targets`
- `gate_policy_rule_students`
- `gate_parent_relationship_reconciliation`
- `gate_parent_relationship_history`
- `gate_policy_bulk_operations`
- `gate_policy_evaluations`
- `parent_student_maps`
- all Gate policy repositories
-
- **Concurrency requirement:** use existing student movement locks and pickup credential/authorization row locks. Add rule/version checks or pessimistic locks for rule edits.
- Evaluate policy and write independent departure/pickup/exceptional events atomically.
- Recheck arrival state after policy evaluation.
- Prevent a second departure in concurrent transactions.
- Consume pickup credentials only in the confirmed release transaction.
- Prevent exceptional release if concurrent ordinary release already commits.
- Prevent rule disable/edit from racing an evaluation to an inconsistent snapshot.
- Preserve immutable evaluation snapshots on existing Gate event/release records.

### R7 - Regression and compatibility

1. Re-run the existing Gate unit, migration-contract and PostgreSQL integration suites.
2. Add behavioural tests for every server-side release entry point.
3. Verify legacy API paths and internal services route through the shared evaluator.
4. Preserve old API compatibility only where safe; return actionable update-required responses for clients that cannot satisfy the remediated workflow.
5. Add an explicit bypass regression proving an active restriction cannot be released through an alternate endpoint or older client.

**Affected components**
- `GateController`
- `ParentGateController`
- `GateService.recordMovement/recordDeparture`
- `StudentDismissalService.preview/confirmDeparture`
- `GatePickupService.verify/release/exceptionalRelease`
- `GatePolicyEvaluator`
- Existing frontend/mobile API callers during compatibility rollout

## Remediation test matrix

Mandatory SQL/PostgreSQL integration tests:
- Complete V125→V126→V127→proposed V128→proposed V129 migration success on a disposable tenant baseline.
- V127/V128 append-only update/delete rejection and privilege restrictions.
- Cross-tenant parent, student, branch, class, section, guardian and reconciliation inserts rejected.
- Parent snapshot cannot reference an outside-tenant student or parent.
- Bulk operation operation ID/fingerprint replay and changed payload rejection.
- Failed bulk receipt and rollback.
- Concurrent duplicate release and duplicate operation receipts.

Mandatory service/evaluator tests:
- zero mapping: independent departure remains allowed, parent preference blocked.
- one mapping: parent preference allowed only for linked child.
- multiple mappings: unresolved block preference; resolved explicit parent link restores only that account.
- whole-school restriction across every branch.
- branch-only restriction in only the target branch.
- class, section, student, guardian and age target matching.
- nested `AGE AND (CLASS OR CLASS)` expressions.
- parent pickup rules combining OR.
- restriction plus pickup requirement.
- ordinary pickup blocked by restriction.
- exceptional release by authorized permission, reason and audit.
- repository/evaluator exception fail closed.
- audit unavailable blocks exceptional release.
- credential verify alone no consume.
- release consumes once.
- concurrent movement and policy edit/release races.
- school owner cross-branch access within tenant; ordinary staff cross-tenant/branch denial.
- every server-side release entry point enforces the shared evaluator, including `/gate/departures`, `/dismissals/preview`, `/dismissals/confirm`, `/pickups/release`, `/pickups/exceptional-release`, legacy routes and internal departure/pickup services.
- active restriction bypass regression through alternate endpoint, older client or internal service fails and records no release.

## 1. Current implementation audit

### Branch-wide controls and enforcement

- `GateConfiguration.pickupVerificationRequired` is a branch-level Boolean introduced by V65 with a database default of `TRUE`. It remains in Gate settings request/response DTOs, Gate settings persistence, campus/student scan projections, the web Gate settings switch, and mobile Gate settings models and UI.
- The scanner and some departure paths use that value to choose whether the student-card dismissal workflow or pickup workflow is offered. `StudentDismissalService` also has a branch-setting special case, so removing only the UI control would leave old branch enforcement active.
- V122 adds branch-wide self-dismissal, parent-management and school-management flags, age bounds, eligible classes, and weekly windows. The related branch-policy GET/PUT API and web/mobile settings editors still expose these controls.
- The current evaluator is an **authorization-to-leave-alone** evaluator, not the requested restriction engine. It denies by default unless school policy and an applicable enabled parent or school decision permit independent departure. It checks active student state, suspension, age, class, effective dates, and same-day weekday/time windows. Thus, a student without an explicit grant can currently be denied even when no school restriction applies.
- `StudentDismissalAuthorization` is unique per organization/branch/student. It stores one parent and one school decision, each with a status, dates and windows. It does not represent multiple independent school rules, class-section/guardian targeting, or nested AND/OR expressions. Its append-only history records source, actor, action, reason and before/after state.

### Existing Gate movement and pickup workflows

- Direct `GateService.recordDeparture` does not record a departure; it directs clients to dismissal confirmation or verified pickup.
- Student-card dismissal uses preview and explicit confirmation. The service checks the active student card, active/on-campus state and the current evaluator before writing a separate departure event and decision snapshot. A legacy `GATE:<id>` lookup is not an active student card and cannot confirm departure.
- Normal pickup release validates a usable credential, its parent authorization, collector association/validity, student tenant/branch and on-campus state. It locks relevant credential/authorization/student rows, prevents reuse, writes a departure plus a pickup release record, consumes the credential and audits/notifies the release.
- **Gap:** the normal pickup release path does not call the school dismissal evaluator. The inspected exceptional-release path also checks the active authorization, collector and on-campus state but does not evaluate a separate school departure restriction. This can let a valid pickup flow release a student despite a school prohibition unless enforcement is added to those server paths.
- Scanning is distinct from release. The clients support camera QR and USB/Bluetooth HID scanner coordination, and the backend has separate student-card and pickup-credential workflows. Preserve that separation and both input methods.

### Existing settings, profiles, parent and mobile screens

- Web `/gate` contains the branch-level pickup switch, time settings and pickup operations. `DismissalPolicySettings` exposes branch-level self-dismissal, parent consent, school approval, age, class and time-window controls.
- Staff can manage a student's existing dismissal decision from the separate Student Safety experience. The student detail route currently shows profile/class history and ID-card tools; it does not contain pickup-requirement controls.
- Parent Portal `ChildSafetyPage` shows branch policy and allows an eligible linked parent to enable/withdraw independent-dismissal consent and configure its dates/windows. Parent endpoints call `ParentPortalAccessService` and verify the authenticated parent's link to the requested child. Parent pickup-credential authorization is a separate existing workflow.
- Mobile `GateScreen` and `ChildSafetyScreen` mirror these branch-policy and independent-dismissal concepts. Mobile Gate settings can still send the branch pickup Boolean; the mobile parent screen uses raw `HH:mm` fields and displays raw serialized times.
- Existing permission catalog includes `GATE_SETTINGS_MANAGE`, `GATE_STUDENT_DISMISSAL_MANAGE`, `PICKUP_VERIFY`, `PICKUP_RELEASE`, and `PICKUP_EXCEPTIONAL_RELEASE`. Student decision endpoints use resource-scoped `GATE_STUDENT_DISMISSAL_MANAGE`. `SCHOOL_OWNER` is approved for full pickup and dismissal-rule authority across branches within its own tenant; ordinary staff remain governed by existing RBAC. Exact ordinary-staff permission mapping remains a technical review item.

### Contracts, migrations and audit

- Current routes include branch dismissal-policy GET/PUT, staff student dismissal authorization GET/PUT/suspend/reinstate, linked-parent dismissal authorization GET/PUT, Gate dismissal preview/confirm, and pickup verify/release/exceptional-release routes.
- The frontend OpenAPI YAML and operation ID file describe the branch policy and student/parent dismissal endpoints. The root V21 OpenAPI snapshots include some pickup-verification response/settings schemas but did not show the branch dismissal-policy paths in the inspected search. Contract artifacts are not fully aligned and must be regenerated or reconciled from the source contracts.
- V65 introduced the branch pickup field and pickup authorization/release tables. V122 introduced branch dismissal-policy and student decision/history structures; V123-V125 add workflow/scope/type follow-ups. Gate events already retain a dismissal decision code/snapshot and link to an authorization; pickup release has its own record. Reuse these audit paths where their semantics fit.
- Live local database state has now been inspected read-only. Staging and production remain out of scope.

### Latest cross-client and infrastructure reinspection

- The current evaluator still requires applicable independent-dismissal grants and branch policy configuration; it does not implement the approved default of independent departure when no pickup requirement or school restriction matches.
- The normal `GatePickupService.release` and `exceptionalRelease` paths do not call a shared school-restriction/pickup-policy evaluator. `GateService.recordDeparture` rejects direct departure writes and directs clients to the confirmation or verified-pickup paths.
- Branch-level `pickupVerificationRequired` is still present in backend configuration and settings DTOs, Gate campus/scan projections, web Gate settings, and mobile Gate settings. The school web/mobile experiences still expose the legacy branch dismissal policy; the web parent page and mobile parent screen still present independent-dismissal consent rather than student pickup preferences.
- Web currently has no pickup-requirement control on the individual student detail page. The school mobile Gate experience has legacy student dismissal controls, but no approved student-level pickup-requirement operation or advanced rule authoring.
- Existing parent-student links are many-to-many mappings without a uniqueness constraint enforcing one parent account per student. The mapping entity has no active/history state; unlinking physically deletes the mapping row. Existing reconciliation and relationship-history requirements therefore need an explicit additive design.
- Existing fixed weekday/time windows are normalized relational rows, and JSONB is used for immutable decision/history snapshots. The inspected code did not reveal a reusable nested AND/OR policy-expression model or established expression depth/node limits.
- The generic `X-Idempotency-Key` interceptor is optional and process-cache based; it rejects duplicates rather than replaying a persisted result. Attendance synchronization does provide a durable pattern with transaction advisory locking, a persistent operation receipt, actor/scope checks, payload fingerprinting and atomic result storage. This is a candidate pattern for safe parent bulk-update retries, not a Gate implementation already in place.
- The existing `AuthorizationService` has tenant-bound `SCHOOL_OWNER` permission bypass and resource-scoped staff permission checks. Existing `GATE_STUDENT_DISMISSAL_MANAGE` and `GATE_SETTINGS_MANAGE` permissions are available, but new school-wide versus branch-specific rule-operation mappings still need to be made explicit without weakening scope checks.
- Existing web/mobile policy time controls primarily use 24-hour `HH:mm` values. No shared AM/PM policy input component was found in the inspected client paths; the approved display/input format must be implemented consistently while preserving branch-local wall-clock semantics.

### Verified local database findings

- The live `school_db` Flyway history is complete through V125, with all 125 rows successful. The live latest rows include V122 (student-level dismissal policy), V123 (Gate workflows), V124 (event authorization scoping) and V125 (weekday column alignment). The local source migration inventory V1-V125 matches the history script list exactly.
- The live `school_admin_db` Flyway history is complete through V27, with all 27 rows successful. Its source inventory V1-V27 matches exactly. The policy implementation is tenant data and does not require an admin-database migration.
- `gate_configurations` contains both legacy branch pickup and old independent-dismissal fields. It has one row per organization/branch and is unsuitable as the student-specific authority source. Its legacy values must remain historical and must not be copied to student requirements.
- `gate_dismissal_policy_windows` and `gate_dismissal_policy_classes` hold the old branch policy. Five windows and six class mappings exist locally. The live overlap constraints reject overlapping same-day intervals and reject overnight ranges; they remain legacy-only and must not be extended or repurposed to the new rule model.
- `student_dismissal_authorizations`, `student_dismissal_decisions`, `student_dismissal_decision_windows`, `student_dismissal_suspensions` and `student_dismissal_decision_history` hold the old grant/deny model and must be preserved. The live local data has one PARENT/DISABLED decision and no live suspension rows.
- `parent_student_maps` has the existing unique `(parent_user_id, student_profile_id)` mapping and no parent-link history or reconciliation-status columns. Its 23 live zero-link students and 11 single-link students require additive reconciliation metadata; it must not be expanded by automatic merging or selection.
- `pickup_authorizations`, `pickup_credentials` and `pickup_release_records` reuse existing collector and credential flows. Live state includes active/cancelled/completed authorizations, active/consumed/revoked credentials and completed/exceptional releases. These structures remain reusable for credential identity and consumption, but their release decisions must also consult the shared policy evaluator.
- `gate_events` stores UTC/`TIMESTAMPTZ` movement times and has optional dismissal authorization/code/JSONB snapshot fields. It already has a distinguishable EXCEPTIONAL_RELEASE type and should preserve separate movement and release semantics.
- The live PostgreSQL extensions include `btree_gist` in `school_db`, useful only for compatible legacy overlap constraints or explicitly designed new scheduling constraints. `uuid-ossp` and `pgcrypto` are present where existing migrations use them.

### Time handling and reported 2 PM/2 AM discrepancy

- The database columns for dismissal windows are PostgreSQL `TIME` (without time zone); JPA request/entity/response fields are `LocalTime`. Scheduled wall-clock values are not instants.
- The evaluator converts the actual scan `Instant` into the branch `ZoneId`, then compares its local date, weekday and time with those wall-clock values.
- Web window/settings forms use native `type="time"` controls and store/submit `HH:mm`; parent window display currently slices the API value to five characters rather than formatting it. Mobile uses editable `HH:mm` text. These are not explicit 12-hour AM/PM controls and can expose a 24-hour value.
- The current backend time-window validator and V122 database checks require `start < end`; overnight windows are rejected. There is no current overnight-date-boundary evaluator.
- The reported PostgreSQL error shows attempted values `02:00` and `04:00` (with a `+01` binding annotation) colliding with an already-existing identical interval under `ex_gate_dismissal_policy_windows_no_overlap`. The reported 409 is an overlap/exclusion-constraint failure, not evidence by itself of a timezone conversion.
- The inspected API and parent display code do not convert a scheduled `14:00` into `02:00`; however, without the actual PUT JSON and subsequent GET JSON, it is not possible to determine whether the reported 02:00 originated in a client input, request serialization, database binding, or another display/client path. The exact root cause remains unconfirmed. Capture request and response values in an approved, non-production reproduction before changing conversion logic.

## 2. Approved target architecture

The policy outcomes and precedence below are **approved requirements**. Storage format, API shapes and other implementation details remain technical proposals until reviewed.

1. **Independent departure is the default.** No parent consent or school approval is needed. A student may leave after dismissal unless a matching school restriction or active pickup requirement applies. Every departure still requires the mandatory Gate scan and explicit release confirmation.
2. **Keep three concepts separate:** (a) parent pickup-verification preferences, (b) school-imposed pickup-verification requirements, and (c) school dismissal restrictions. Pickup verification independently determines when an authorized collector and valid credential are required. A parent cannot disable a school requirement.
3. **School dismissal restrictions block ordinary release.** Any matching restriction blocks both independent departure and ordinary verified pickup. Only the authorized exceptional-release workflow may release the student in that situation; a pickup credential cannot bypass the restriction.
4. **Compose multiple rules with OR.** Any matching active parent pickup rule makes pickup verification mandatory. Any matching school pickup requirement independently makes it mandatory and takes precedence over parent preferences. Any matching school dismissal restriction blocks ordinary release. Disabling one rule does not deactivate another matching rule. Conditions inside one rule retain their explicit nested AND/OR grouping.
5. **Represent school rules as explicit grouped expressions** (`ALL` / `ANY`) with typed leaf conditions and unambiguous precedence. School targeting includes whole school, branch, class, class section, individual student, children linked to a parent/guardian, and age range. Conditions include weekdays, specific dates, date ranges and time ranges. Parent preferences select one, multiple or all currently linked children and use weekdays, dates, time ranges and multiple schedules; they do not need age/class targeting.
6. **Use one server-side evaluator** for preview and every departure/release mutation. Evaluate a consistent, transactionally protected snapshot of the student, current enrollment/section, the single linked parent/guardian account, active school rules, pickup requirements, parent preferences, branch timezone and current Gate presence.
7. **Fail safely when policy cannot be evaluated.** Missing, unavailable, stale or invalid policy data must block ordinary release and permit only the authorized exceptional-release workflow with required reason, authorizing identity and audit.
8. **Return understandable explanations and effective sources.** Preserve evaluated rule/policy identifiers, source, actor and decision snapshot on event/release records for audit and review.
9. **Evaluate local conditions in the student's branch timezone.** Convert the scan instant to the branch timezone once and use that local date, weekday and wall-clock time. Browser/device timezone must not affect interpretation. Schedule start is inclusive and end is exclusive; overnight windows cross into the following branch-local day.
10. **Keep clients descriptive, not authoritative.** Web and mobile may configure, explain and preview policy; the backend remains the enforcement point.

## 3. Existing components to reuse

- `GateConfiguration` for school-day/arrival settings that remain in scope, after separating them from pickup enforcement.
- `GateEvent`, explicit departure preview/confirmation, student-card lookup, the `findForGateMovement` student lock, on-campus/duplicate checks and existing Gate event/reporting paths.
- `PickupAuthorization`, `AuthorizedCollector`, hashed/encrypted one-time pickup credentials, credential verification and consumption, `PickupReleaseRecord`, exceptional release, and pickup notifications.
- `StudentDismissalAuthorization`, decision/window/history and suspension entities as migration/audit inputs; do not assume their old grant/revocation meaning matches the new restriction semantics.
- `ParentPortalAccessService`, authenticated parent identity, and parent-child linkage validation for all parent reads and writes.
- Existing organization/branch scoping, `AuthorizationEvaluator` resource permissions, request audit filters, append-only dismissal history and Gate audit events.
- Existing branch timezone source and `StudentProfile`/`ClassSection`/class/session enrollment data for age and current-placement evaluation.
- Shared camera/HID `ScanCoordinator` and the separate student-card versus pickup-credential QR parsers. Keep the existing branch and tenant boundaries.

## 4. Obsolete behavior and dependencies to retire

Remove from active UI, DTOs/API validation, server configuration and enforcement, mobile models/screens, generated/static contracts, tests and docs:

- The branch `pickupVerificationRequired` control/field and any campus-wide default or branch setting that changes release mode.
- The branch self-dismissal/parent-consent/school-approval policy section, its age/class/weekday/window configuration and its GET/PUT endpoint.
- Any evaluator logic that requires an explicit parent/school grant for ordinary independent departure, or treats a branch flag as a release decision.
- Parent consent UI and copy that promises a child is permitted to go home alone because of a consent/grant.

Do not hide these controls while leaving the old branch-policy evaluator active. Preserve unrelated Gate safeguards such as valid student/collector identity, active/on-campus checks, duplicate prevention, explicit staff confirmation, exceptional-release authorization and audit records.

## 5. Proposed database changes and forward-only migration strategy

### Approved hybrid additive model

- Use relational rule headers and scope/target rows for organization, branch, status, effective dates, lifecycle, version, audit actor and policy category. Use schema-validated, versioned JSONB for each rule's nested AND/OR condition tree and schedule payload.
- Add separately auditable, versioned school pickup requirements and parent-account pickup preferences. Keep school and parent records distinct. Preserve the authenticated account/actor, creation/update time, effective dates, reason, revision and append-only history.
- Add parent-child preference membership snapshots. A rule for all currently linked children stores a snapshot of the selected child IDs at save time; future links are not included automatically. An immediate unlink removes applicability even if the historical snapshot remains auditable.
- Add additive relationship reconciliation records for students with zero or multiple parent mappings. Do not add a merge column or silently choose a parent. Preserve `parent_student_maps` and relationship history; parent preference APIs remain blocked until an administrator explicitly resolves the student.
- Add school dismissal-restriction and school pickup-requirement headers with relational organization/branch ownership and explicit scope/target rows for whole school, branch, class, section, student, guardian-linked children and age range. Store the nested expression and schedule semantics in validated JSONB.
- Share a schema/evaluator contract across parent and school rules, but do not merge the authority categories or permit parent records to override school records.
- Enforce optimistic versioning or row locks for rule edits and publish/disable lifecycle. Reevaluate policy under transaction locks on every preview and mutation.
- Constrain JSONB expressions to an approved maximum depth, node count and condition count. Reject unknown operators, malformed references, contradictory schedules and target IDs outside the tenant/branch scope. The evaluator must fail closed on unevaluable data.
- Reuse a common evaluator/condition model where possible, but keep the stored policy categories and authority sources separate. Enforce optimistic versioning or row locks for edits and publish/disable lifecycle.
- Extend the Gate event/release decision snapshot additively to record the evaluated outcome, matched school rule IDs, pickup requirement source(s), and any authorized exception. Preserve old event links and old snapshots.
- Ensure scheduled wall-clock values remain local `TIME` values plus branch timezone identity; do not convert them to UTC instants. Store actual timestamps consistently in UTC. Date ranges use branch-local calendar dates with inclusive start and end dates; time windows use inclusive start and exclusive end. Represent overnight windows such as 10:00 PM-6:00 AM across the next local date.

### Safe forward-only sequence

1. The live school database has been read-only verified at V125 and the live admin database at V27. Repository source files include V126 and V127, and neither migration is confirmed applied to `school_db`. The complete rehearsal chain is therefore `V125 -> V126 -> V127 -> subsequent remediation migrations`.
2. Additive `school_db` migration only: execute V126/V127 first in a disposable baseline that already reaches V125, then consider the proposed V128 and V129 split. Reuse existing tenant, branch, student, class, section and parent foreign-key conventions.
3. Add schema constraints and indexes for organization/branch/student/rule/version/status/effective-date ownership. Add JSONB shape validation with a documented JSON schema and application-side depth/node/resource limits. Do not reuse the legacy same-day window exclusion constraints for nested overnight schedules.
4. Preserve V65/V122-V125 legacy data and structures. Do not copy the live two branch `pickup_verification_required = TRUE` values to every student. Do not convert the live old PARENT/DISABLED decision or branch self-dismissal values into new requirements/preferences/restrictions.
5. Reconcile relationship metadata only through an additive reconciliation workflow: flag the 23 live zero-link students and preserve the 11 exact-one-link mappings. Do not infer or write a parent link. Legacy relationship history remains available through existing mappings and the new reconciliation audit.
6. Keep old columns/tables and historical rows during coordinated rollout. The new policy model becomes authoritative only after backend enforcement switches; preserve old audit/history and Gate-event snapshots.
7. Only after backup/export, reference review and a separately approved forward-only cleanup migration should obsolete V65/V122-V125 structures/fields be removed or no longer written. Preserve historical records and relationship audit history.

#### Proposed V128/V129 split (not approved)

The following split is a proposal only and requires explicit implementation approval:

- **Proposed V128 - relationship, tenant integrity and operation foundation**
  - Add organization ownership and tenant-composite mapping/reconciliation constraints required to distinguish and resolve zero-link and multiple-link students.
  - Add explicit reconciliation status/history and preserve existing `parent_student_maps` rows.
  - Add or correct composite foreign keys for parent users, resolved parents, reconciliations and parent-snapshot records.
  - Correct bulk-operation replay fields, payload-fingerprint storage, failed-child/failure-reason fields and operation outcome constraints.
  - Add append-only/privilege corrections if not already effective.
  - Preserve all existing mapping rows and history; do not merge, delete or select a parent automatically.

- **Proposed V129 - expression-v2 and rule scope**
  - Extend or replace the V126 expression storage contract with schema-v2 nested target/condition nodes.
  - Add explicit rule scope for `WHOLE_SCHOOL` or `BRANCH` and remove ambiguous organization scope semantics.
  - Add mixed target/condition representation for age/class/section/student/guardian/weekday/date/time combinations.
  - Add schema-v2 constraints, version checks, indexes and any compatibility views needed during the rollout.
  - Migrate or retain V126 expressions for compatibility without silently reinterpret them as school restrictions or pickup requirements.

The split and migration numbering remain proposals. A separate approval must select V128/V129 or an alternative forward-only composition before implementation.

## 6. API changes

- Remove branch pickup and independent-dismissal fields from `GateSettingsUpdateRequest` / `GateSettingsResponse` and their mobile/web equivalents. Remove or retire the branch dismissal-policy GET/PUT endpoint and DTOs.
- Add student-scoped school pickup-requirement and effective-configuration APIs. Parent APIs support one, multiple or all currently linked children and verify every child against the authenticated account's active relationship. Make bulk updates atomic, report the failing validation/child, audit the outcome, and make safe retries possible.
- Add school departure-rule list/create/update/activate/schedule/disable/clear/preview endpoints with version checks and explicit nested-expression validation. Disabling or clearing one rule must not affect other matching rules. Include a human-readable explanation and server-produced effective decision. Any matching restriction blocks ordinary release; any matching school pickup requirement independently requires pickup.
- Replace old parent self-dismissal updates with parent pickup-preference read/update APIs. Support enabled/disabled, child selection, weekdays, start/end dates, local time ranges and multiple schedules/conditions; do not add age/class parent targeting. Rules for all currently linked children are saved against the current child-set snapshot.
- Preserve existing pickup authorization/collector/credential operations, but make every release path call the shared evaluator inside the same transaction. Matching restrictions and unevaluable policy data block ordinary verified pickup; only authorized exceptional release can proceed. Clearing a restriction must not disable pickup verification.
- Preserve distinguishable `ARRIVAL`, independent-departure, verified-pickup and exceptional-release audit/event records. Student ID cards may identify a student and start a preview, but never act as pickup or authentication credentials or bypass a pickup requirement/restriction.
- Consume a pickup credential only when the release is confirmed; scanning or verification alone does not release the student or consume the credential.
- Update generated client models, `school-os-frontend/openapi/openapi.yaml`, operation IDs, root V21 YAML/JSON snapshots and API documentation from the authoritative source. Do not hand-maintain conflicting contracts.
- Backend policy enforcement is authoritative for every Gate release request, regardless of client version. Older clients must never bypass a new restriction. Preserve backward-compatible API behavior wherever safe; if an older client cannot safely complete a required workflow, return a clear, actionable update-required response. Roll out backend, web and mobile changes in coordinated stages. Retain legacy API support until compatibility and client adoption have been verified; do not silently accept obsolete writes that clients believe succeeded.
- Give `SCHOOL_OWNER` full pickup-verification and dismissal-rule authority across branches within the owner's own tenant. Ordinary staff remain governed by existing RBAC; all routes retain tenant isolation and audit.

## 7. Frontend and mobile changes

### Web

- Remove branch pickup and independent-dismissal controls from Gate settings and remove stale `DismissalPolicySettings` wiring.
- Add a pickup-requirement section to the individual `StudentDetailPage`, with school/parent source, effective dates/conditions, effective outcome, reason, history and clear school-authority precedence. Gate edit controls by exact resource permissions.
- Add an administrator-facing departure-restrictions page/editor with nested AND/OR groups, whole-school/branch/class/section/student/guardian/age targets, date/weekday/time conditions, validation, plain-language summaries and server-backed preview. Explain that a restriction blocks both ordinary independent departure and ordinary verified pickup.
- Update Parent Portal Child Safety to configure pickup preferences for one, multiple or all currently linked children under the authenticated parent/guardian account. "All currently linked" is the current child-set snapshot; later links require editing the rule and unlinking immediately removes applicability. Show school-imposed requirements separately and never imply that parent settings can override them. Use the existing authenticated design system and established simple parent-facing wording.
- Keep camera/HID scanner paths and show clear backend outcomes for student-card preview, pickup QR verification, restriction, missing/unavailable policy data, missing authorization, duplicate departure and authorized exception.
- Replace visible 24-hour inputs with explicit 12-hour controls (hour/minute plus AM/PM) for all policy and relevant Gate times. Keep internal API wire serialization unambiguous and test round-trips.

### Mobile

- Remove branch pickup and self-dismissal controls and obsolete DTO fields from Gate settings and child-safety screens as coordinated backend/client compatibility permits.
- Parent mobile must provide complete pickup-preference management: one child, multiple selected children, or all children linked at save time; weekday/date/time schedules; safe bulk-update feedback; school-imposed requirements shown separately; and clear source/effective state. Unlinking must immediately stop applicability, and future links must not silently join a saved snapshot.
- School mobile must support viewing applicable rules and their status plus essential student-level pickup-verification operations. Advanced school-rule authoring, including complex targeting and nested AND/OR conditions, is web-first initially.
- Backend APIs must support the complete approved rule-management capability independently of client capabilities. Web and mobile use the same server-side validation, authorization and policy evaluation; no client defines policy semantics.
- Preserve `SchoolOSQrScanner`, HID input and the shared scan coordinator. Keep student ID and pickup QR types distinct and route both to server previews/enforcement.
- Replace raw `HH:mm` controls/display with explicit AM/PM fields/formatters using branch-local policy values.

## 8. Gate departure enforcement

Apply this proposed transaction flow to **every** server-side departure entry point:

1. Resolve the student by authenticated tenant and active branch; acquire the existing student movement lock; validate active/non-archived status and latest Gate event is `ARRIVAL`.
2. Resolve current enrollment/class section, age, the student's single linked parent/guardian account, relationship-resolution status, active school rules, school pickup requirements, that account's preferences for the student and the branch timezone within the same tenant/branch boundary.
3. If applicable policy data is missing, unavailable, stale or cannot be reliably evaluated, block ordinary release. Only the authorized exceptional-release workflow may proceed, requiring staff authority, mandatory reason, authorizing identity and audit event.
4. Evaluate rule expressions using branch-local date, weekday and time. Multiple matching parent pickup rules combine with OR; any match requires pickup. Any matching school pickup requirement independently requires pickup and overrides parent opt-out. Multiple matching school dismissal restrictions combine with OR; any match blocks ordinary release. Nested conditions within each rule retain explicit AND/OR grouping.
5. With no matching school restriction or active pickup requirement, allow independent departure only after valid student ID scan and explicit release confirmation. No parent consent or school approval is required.
6. With an active pickup requirement and no matching dismissal restriction, require an authorized adult/collector and a valid pickup credential. Student ID QR is neither a pickup credential nor an authentication credential.
7. With a matching school dismissal restriction, block both independent departure and ordinary verified pickup, even if a pickup credential is valid. Require the authorized exceptional-release workflow, appropriate staff authority, mandatory reason, authorizing identity and auditable release event.
8. Reject invalid student identifiers and students already departed. Do not treat scan or credential verification alone as release. Consume a pickup credential only as part of confirmed release.
9. Recheck duplicate departure while holding movement/credential/authorization locks, then atomically write distinguishable arrival, independent-departure, verified-pickup or exceptional-release records as appropriate, with immutable decision snapshot. Preserve notifications and audit side effects.

The rule evaluator must be shared by preview and all release mutations; clients cannot bypass its result. Pickup verification and school dismissal restrictions remain separate inputs and outcomes.

The implementation and acceptance tests must explicitly cover: (a) no restriction/no pickup requirement permits independent departure after scan and confirmation; (b) an active pickup requirement demands an authorized collector and valid credential; (c) a matching school restriction blocks both ordinary release modes; (d) restriction plus pickup requirement uses exceptional release; (e) missing/unevaluable policy blocks ordinary release and uses exceptional release only; (f) invalid student identifiers are rejected; (g) duplicate departure is prevented; (h) student ID QR is never a pickup/authentication credential; (i) scanning alone never releases; and (j) pickup credentials are consumed only on confirmed release.

## 9. Security and authorization implications

- Parent preference access is limited to the authenticated parent/guardian account and its linked children. For bulk updates, validate every child before mutation and apply all or none. Never trust a client-supplied parent ID, child relationship, guardian target, class/section, branch or source. Spouses share the same account and preference history.
- Parent writes can alter only that account's preference. They cannot edit school policy, another parent/guardian account's preference, school restrictions, credential ownership, or school-imposed pickup requirements.
- `SCHOOL_OWNER` has full pickup-verification and dismissal-rule authority across branches inside its own tenant, including rule lifecycle, targets, conditions and parent-student reconciliation. Narrower staff assignment or permission restrictions must never block the owner. Ordinary staff operations must verify organization ownership, active branch, exact student/class/section scope and existing RBAC grants.
- Organization-wide or guardian-targeted rules need an explicit scope permission; a branch-only grant must not read or mutate other branches. Validate every referenced class, section, student and guardian in the same organization and branch policy context.
- Evaluate policy and write release in one transaction with row locks/version checks. Prevent duplicate releases across simultaneous student-card, pickup QR, exceptional-release and multiple-gate scans.
- Treat malformed, contradictory, stale-version, unavailable or unresolvable policy as a block on ordinary release, not as "no restriction." Only the authorized exceptional-release workflow may proceed with mandatory reason, authorizing identity and audit; restore normal evaluation when authoritative policy data is available.
- Keep actor/source, previous and new state, reason, time, rule revisions and release exception in append-only audit history. Avoid exposing collector secrets, private parent data or unrelated guardian links in administrative/parent projections.

## 10. Required test matrix

| Area | Required cases |
|---|---|
| Default and scan | No parent consent or school approval needed for ordinary independent departure; with no matching restriction or pickup requirement, active student ID scan plus explicit confirmation allows departure; scan alone never releases; invalid ID rejected; student ID QR is not a pickup or authentication credential; already-departed student rejected. |
| Pickup authority | Student-level parent preference and school requirement; permanent/temporary/scheduled requirements; parent enable/disable; parent cannot alter school requirement; school requirement overrides parent opt-out; multiple matching parent rules OR together; multiple matching school pickup requirements independently require pickup; disabling one rule does not deactivate another; authorized collector and valid credential required when pickup applies; clearing a restriction does not turn off pickup verification. |
| Restrictions and release modes | Multiple matching school restrictions OR together; disabling one rule does not deactivate another; matching restriction blocks both independent departure and otherwise-valid ordinary verified pickup; credential cannot bypass; restriction plus pickup requirement routes to authorized exceptional release; exceptional release requires staff authority, mandatory reason, authorizing staff identity and auditable event. |
| Targeting and conditions | Whole school, branch, class, section, individual student, guardian-linked children and age range; weekdays, specific dates, date ranges and time ranges; nested examples JSS 1 AND Monday, JSS 1A AND (Monday OR Wednesday), age 10-12 AND (JSS 1 OR JSS 2), Student X AND date range, Guardian X's children AND (Monday OR Tuesday) AND time range; invalid IDs, contradictory/empty groups and malformed rule versions. |
| Parent account and selection | Exactly one linked parent/guardian account per student; spouses sharing one account have the same access/preferences; one child, multiple children and all-currently-linked snapshot; future links excluded until parent edits rule; unlink immediately stops applicability; zero/multiple links flagged for admin reconciliation, no automatic merge/selection, parent preference management blocked until explicitly resolved by an administrator. |
| Parent bulk updates | Multi-child success changes every selected child; any failure rolls back every change; report failing child/validation; safe retry; audit records operation and outcome; unlinked child is never modified. |
| School-owner and staff permissions | SCHOOL_OWNER can manage all pickup and restriction functions across branches within its own tenant, including relationship resolution; ordinary staff remain governed by RBAC; branch-only staff cannot access another branch; cross-tenant access is denied. |
| Time | Branch-local weekday/date evaluation; inclusive start/end dates; time-window start inclusive and end exclusive; 2:00 PM-4:00 PM includes 2:00 PM and excludes 4:00 PM; overnight 10:00 PM-6:00 AM crosses to next local day; DST boundaries where applicable; browser/device timezone changes do not alter policy; 12-hour AM/PM round-trip in web and mobile; actual event timestamps stored/handled as UTC. |
| Fail-safe and credentials | Missing, unavailable, stale or unevaluable policy blocks ordinary release and permits only authorized exceptional release with reason, authorizing identity and audit; invalid, expired, consumed, cancelled or wrong-student credential rejected; collector inactive/expired/mismatched; credential consumed only on confirmed release. |
| Concurrency and event integrity | Concurrent student-card confirmations, pickup releases, independent/pickup races, policy edit/revocation and multiple-gate scans result in at most one release; preserve distinguishable arrival, independent departure, verified pickup and exceptional-release records and snapshots. |
| Audit/data | Actor/source/reason and before/after history; immutable history; exceptional release authorizer; bulk operation outcome; rule revision snapshot; old Gate event snapshots and relationship history preserved; legacy settings not auto-converted. |
| Backend integration | API/controller authorization, tenant/branch/resource isolation, evaluator across every release entry point; Flyway migration from supported prior schemas; forward-only cleanup rehearsal on disposable databases; schema constraints and query plans. |
| Web | Student profile pickup settings, advanced nested rule builder/preview/validation, parent one/multiple/all selection and snapshot semantics, school override display, missing-data and exceptional-release states, AM/PM conversion, unauthorized actions and generated API contract. |
| Mobile | DTO/API parity, linked-parent scope, parent bulk updates, school-versus-parent precedence, AM/PM conversion, camera and USB/Bluetooth HID, student QR/pickup QR distinction, server denial/exception flow, duplicate/backpressure handling. |

## 11. Implementation sequence and dependencies

1. **Maintain the verified decision register.** Preserve the live read-only findings: school V125, admin V27, local legacy inventory and relationship reconciliation counts. No production/staging access or runtime migration.
2. **Finalize the JSONB expression contract and evaluator limits.** Define finite depth/node/condition limits, the exact schema, rule revisions and invalid-expression behavior. Map existing scoped permissions to rule operations while preserving the approved OR composition, SCHOOL_OWNER authority, tenant isolation and fail-safe behavior.
3. **Design and review the forward-only additive school migrations.** The complete migration test chain is `V125 -> V126 -> V127 -> V128 -> V129 (proposed)`, followed by any separately approved later cleanup migration. V126 and V127 remain historical existing migrations; do not edit or infer them. V128 and V129 are proposed-only splits until explicitly approved.
4. **Implement and test backend policy models, validation, evaluation and APIs.** Use the approved/established retry mechanism for atomic parent bulk updates, preserve audit outcomes and keep parent and school requirements distinct.
5. **Enforce every server-side release path.** Wire preview/confirm, independent departure, ordinary pickup and exceptional release to the common evaluator and same-transaction rechecks. Add fail-safe, concurrency, tenant, branch and role tests.
6. **Deliver web school and parent flows.** Add student-level pickup controls, the web-first advanced rule builder, parent one/multiple/snapshot selection, bulk updates and AM/PM input/display; regenerate authoritative API contracts and add UI tests.
7. **Deliver approved mobile capabilities.** Implement complete parent preference management and school rule visibility/status plus essential student-level pickup operations. Keep advanced rule authoring web-first, remove obsolete forms/models as safe, preserve camera/HID scanning and add parity tests.
8. **Implement and verify legacy-client compatibility.** Enforce policy server-side for every version, preserve compatible behavior where safe, return actionable update-required responses when needed, and retain legacy APIs until compatibility/adoption is verified.
9. **Run migration and end-to-end acceptance in isolated databases/environments.** Verify schema/data preservation, relationship reconciliation readiness, old-client behavior, time/zone boundaries, scanner races and historical report rendering.
10. **Coordinate rollout and retire legacy schema/API.** Deploy backend, web and mobile in coordinated stages. Remove legacy API support only after compatibility and adoption are verified; drop obsolete schema only through a later, separately approved forward-only cleanup migration.

## 12. Risks and backward compatibility

- Live local source/history inventories match through V125 in `school_db` and V27 in `school_admin_db`, with no failed rows. Future checksum validation must still compare each final migration file against Flyway's installed history before rollout; never edit or rewrite historical migrations.
- A blanket backfill from branch `pickup_verification_required = TRUE` would preserve the rejected branch-wide requirement in another form. Old student decisions and suspensions do not map one-to-one to new pickup preferences or school restrictions; preserve them and do not reinterpret them automatically.
- Older mobile/web clients may still submit old fields or depend on old response semantics. Backend enforcement remains authoritative for every version; preserve API behavior only where safe, return an actionable update-required response when a client cannot safely complete a flow, and retain legacy APIs until compatibility and adoption are verified.
- The existing parent-child mapping and single `PARENT` decision may not yet enforce exactly one parent/guardian account per student. Read-only data review is required; flag zero- or multi-account links and require explicit administrator reconciliation before parent pickup management. Do not merge/select accounts or discard relationship history. Because spouses share one account, the audit trail identifies the account that made a change, not which spouse used it.
- A flat or loosely validated rule representation risks ambiguous AND/OR precedence, contradictory rules, expensive matching, and fail-open behavior on bad data.
- Rule evaluation during release must use a consistent snapshot while preventing races. Existing student/credential/authorization locks help but must cover rule edits, simultaneous arrival/departure and all release variants. Parent bulk edits must be all-or-none and safely retryable. The durable attendance synchronization operation-receipt pattern is available for consideration; the generic cache interceptor is not a durable substitute.
- Local wall-clock schedules must retain branch-local semantics through DST and overnight boundaries. Current data constraints reject overnight ranges; the approved target supports them. User-facing inputs remain AM/PM although wire/storage may use 24-hour `LocalTime`.
- Existing branch-policy save errors from overlapping windows may be rendered irrelevant by removing that endpoint, but historical records and any interim compatibility route must not be corrupted during rollout.
- Existing Gate reports and parent timelines must continue to render old events whose decision snapshots reference retired authorizations or branch policy.
- Data volume and rule counts may affect scan latency; approve finite evaluator limits, add indexes and profile realistic multi-branch rule sets before rollout.

## 13. Approved requirements and remaining technical questions

### Approved policy requirements

- Independent departure is allowed by default; no parent consent or school approval is required. The mandatory Gate scan and explicit release confirmation remain required.
- Remove branch-wide pickup-verification configuration and the old branch-level opt-in permission-to-go-home-alone policy. Configure pickup verification per student.
- Keep parent pickup preferences and school-imposed pickup requirements separate and independently auditable. Parent rules cannot disable or override school requirements.
- Each student has exactly one parent/guardian account; spouses may share it. Parents select one child, multiple children, or all children currently linked. The all-children selection saves the current child-set snapshot; later links are not included automatically, and unlinking stops applicability immediately.
- Parent conditions include weekdays, dates, time ranges and multiple schedules, without age/class targeting. School rules retain advanced targets and nested AND/OR conditions.
- Parent pickup rules combine using OR; any matching rule requires pickup. Any school pickup requirement independently requires pickup and takes precedence. Multiple matching school dismissal restrictions combine using OR; any matching restriction blocks ordinary independent departure and ordinary verified pickup.
- A matching dismissal restriction or unavailable/unevaluable policy blocks ordinary release. Only authorized exceptional release can proceed; it requires appropriate staff authority, mandatory reason, authorizing identity and an auditable release event.
- Zero/multiple parent-account links require administrative reconciliation, no automatic merge/selection, preserved relationship history, and no parent preference management until resolution.
- Multi-child preference updates are atomic, safely retryable, report the failing child/validation and audit the completed operation/outcome.
- `SCHOOL_OWNER` has full pickup and dismissal-rule authority across branches within its own tenant, including relationship resolution. Ordinary staff remain governed by existing RBAC; tenant isolation and audit remain mandatory.
- Time conditions use the branch's local calendar. Start and end dates are inclusive; visible web/mobile inputs and displays use 12-hour AM/PM. Time ranges are inclusive at start and exclusive at end; overnight ranges are supported. Actual timestamps use UTC; scheduled wall-clock values retain local-time semantics and branch timezone identity.
- Parent mobile must fully manage pickup preferences for one child, multiple selected children or the linked-child snapshot. School mobile must provide rule visibility/status and essential student-level pickup operations; advanced school-rule authoring is web-first. Backend APIs remain complete, and web/mobile share server-side validation, authorization and evaluation.
- Backend enforcement applies to every Gate release request regardless of client version. Preserve old API behavior where safe; otherwise provide a clear actionable update-required response. Coordinate backend/web/mobile rollout and retain legacy API support until compatibility and adoption are verified.
- Preserve historical records and use forward-only migrations. Do not carry rejected legacy behavior into the new policy model.
- Every release path applies the same server-side decision. Student ID QR is not a pickup or authentication credential; scanning alone does not release; credentials are consumed only on confirmed release. Preserve camera and USB/Bluetooth HID support and distinguish arrival, independent departure, verified pickup and exceptional release records.

### Remaining technical/product questions (not approved by this directive)

1. **02:00/14:00 defect:** Approve a safe reproduction target and request/response capture. The reported overlap/exclusion-constraint 409 and code inspection do not establish where the 2 PM-to-02:00 AM discrepancy originates.
2. **Rule expression limits and JSON schema:** Approve the exact JSONB expression schema, maximum depth, node/condition counts, schedule representation and invalid-expression behavior. The hybrid relational + JSONB architecture is approved; these finite validation limits remain a technical design implementation decision.
3. **Ordinary-staff permission mapping:** Confirm the scoped mapping of existing permissions to school-wide/branch rule operations, student-level pickup settings and parent-student reconciliation. The repository has tenant-bound `SCHOOL_OWNER` bypass and resource-scoped staff checks; ordinary staff must not inherit owner-wide access.

These remaining items are technical or rollout questions; they do not reopen the approved policy decisions above.

## Audit conclusion

The repository already has substantial Gate, pickup credential, parent-link, student decision, audit and scan infrastructure to reuse. Read-only live inspection verified local Flyway and legacy schemas and data. The requested behavior is not a small switch removal: current authorization-to-leave-alone semantics must be replaced, branch-wide controls must be retired across all clients/contracts, and every release path must share a new rule-aware server decision. Policy precedence, relationship reconciliation behavior, owner authority, fail-safe handling, time-window behavior, mobile capabilities, hybrid relational/JSONB rule storage and legacy-client rollout behavior are approved.

This document is still being refined and implementation has **not** been authorized. The approved policy decisions remain separate from implementation approval. Remaining non-policy items are limited to the exact JSONB expression limits/schema, AM/PM defect reproduction and ordinary-staff permission mapping. No database write, DDL, migration run, application source edit or migration change occurred during this inspection.

## Remediation dependencies and acceptance gates

### Mandatory remediation order

1. **R1/R2 data and tenant correction**
   - Fix zero/multiple mapping behavior and independent-departure default.
   - Correct whole-school and branch rule scope.
   - Add tenant-composite mapping/reconciliation and target constraints in a forward-only migration.
   - Acceptance: zero-link and multiple-link students do not block independent departure unless a restriction/pickup rule applies; preference management remains blocked until resolution.

2. **R3 expression-v2 implementation**
   - Implement nested mixed target/condition expressions.
   - Align Java and PostgreSQL validation.
   - Acceptance: `AGE AND (CLASS OR CLASS)` and other approved combinations evaluate deterministically with the same result in both Java and SQL.

3. **R4 replay and bulk remediation**
   - Add fingerprint replay, failure receipts, row/advisory locking and all-or-none transaction behavior.
   - Acceptance: identical replay returns the original result; changed payload conflicts; failed child and reason are retained; no partial snapshot/update survives rollback.

4. **R5 fail-safe release remediation**
   - Wrap policy repository/evaluator failures in fail-closed outcomes.
   - Keep exceptional release available for restriction/fail-closed conditions.
   - Acceptance: ordinary release cannot proceed on policy retrieval/evaluator failure; exceptional release remains impossible unless permission, reason, identity and auditable transaction are available.

5. **R6 tenant, database and concurrency protections**
   - Add composite foreign keys/triggers/privileges and pessimistic/optimistic locking for policy, student, credential and movement changes.
   - Acceptance: cross-tenant inserts and concurrent duplicate releases fail safely.

6. **R7 regression and compatibility**
   - Re-run existing Gate tests and add new behavioural/PostgreSQL tests.
   - Verify legacy API paths are routed through the shared evaluator.
   - Acceptance: no old client route can bypass restriction/pickup/fail-safe behavior.

### Mandatory acceptance criteria

- No active policy result is produced from cross-tenant parent, student, branch, class, section or guardian data.
- Zero and one parent mappings preserve independent departure unless restriction/pickup applies.
- Multiple and unresolved mappings block parent preference management, not independent departure.
- Whole-school rules match every relevant branch; branch rules match only the target branch.
- Nested AND/OR expression tests match approved examples.
- Completed bulk operation IDs compare canonical payload fingerprints before replay.
- Bulk failure outcomes identify the affected child and reason and no partial state persists.
- Ordinary independent, ordinary pickup and exceptional release are three separate auditable outcomes.
- A school restriction blocks both independent and ordinary pickup.
- Pickup credential verify alone does not consume or release.
- Release consumes the credential only after the confirmed release transaction.
- Repository/evaluator failure fails ordinary release closed and still permits audited exceptional release only under the approved conditions.
- Audit/evaluation persistence failure prevents exceptional release rather than permitting an unaudited bypass.
- All existing legacy Gate event snapshots and history remain readable and append-only.
- Every server-side release entry point enforces the shared policy: ordinary `/gate/departures`, `/dismissals/preview`, `/dismissals/confirm`, `/pickups/release`, `/pickups/exceptional-release`, legacy mutation endpoints and internal services capable of recording departure or pickup.
- The bypass regression test proves an active school restriction cannot be bypassed through an alternate endpoint or older client.

### Rollback and recovery

- V128 and later policy migrations must be forward-only.
- Do not edit V126/V127 or V1-V125.
- Preserve V126/V127 rows if migrations are applied; no cleanup migration is part of this remediation.
- A failed migration rehearsal must stop rollout; never repair or rewrite live Flyway history.
- Database rollback for an applied policy migration is not a data rewrite: restore from verified backup/export or use a separate approved forward migration.
- Policy rule rollout must be staged: backend enforcement plus additive schema first, then client/contract migration, then legacy setting deactivation.
- If a rule is malformed or unretrievable, fail ordinary release closed rather than rollback legacy policy values.

### Compatibility and staged rollout

- Keep current API fields and endpoints during the compatibility stage where they can be made authoritative and read safely.
- Legacy endpoints may remain for compatibility, but every release mutation must invoke the shared policy evaluator. Legacy branch pickup, independent-dismissal, grant or self-dismissal fields must never become an alternative enforcement fallback.
- Return clear update-required/actionable responses for old clients that cannot supply exceptional-release reasons or policy snapshots.
- Do not silently accept obsolete branch pickup writes as student requirements.
- Retire legacy branch self-dismissal/pickup controls only after compatibility and adoption verification.
- Preserve existing `/gate/departures`, `/dismissals/preview`, `/dismissals/confirm`, `/pickups/verify`, `/pickups/release` and `/pickups/exceptional-release` routes while all release mutations call the shared evaluator.

### Deferred work

Deferred until the remediated backend passes acceptance:
- Web/mobile UI authoring and 12-hour AM/PM controls.
- Retiring branch-wide pickup and independent-dismissal DTO/UI fields.
- Removal of legacy branch dismissal-policy endpoints and old UI.
- Cleanup migration dropping obsolete V65/V122/V123/V124/V125 structures.
- Mobile advanced nested-rule authoring.
- Contract/OpenAPI deprecation and stale snapshot cleanup.

### Unresolved implementation decisions requiring approval

No policy decision is unresolved. The approved policy remains unchanged.

The following implementation design remains a **proposal requiring explicit approval**, not an approved implementation decision:
- Split the forward-only remediation migrations into proposed V128 for mapping reconciliation/tenant integrity/bulk replay and proposed V129 for expression-v2/rule scope. Alternatively, the school and designer may approve a different split or a combined migration.

When approved, reconciliation must preserve existing mappings and history; it must not silently merge or delete a second mapping. Zero-link resolution must explicitly create the chosen mapping, and multiple-link resolution must explicitly select the authoritative parent while preserving extra relationship records as history/non-authoritative state.

The audit-unavailable exceptional-release response should be service unavailable (HTTP 503) to keep it fail-closed. This status choice also requires approval before implementation if it may affect legacy client compatibility.
