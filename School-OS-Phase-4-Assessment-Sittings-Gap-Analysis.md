# School OS - Phase 4 Assessment Sittings, Candidates and Device Operations Gap Analysis

**Audit date:** 22 December 2026
**Baseline:** `dbaffa8b91c67fa8133bbd62b89d71607cce46ff`
**Scope:** Read-only implementation audit plus focused Phase 4 completion work. No Phase 5 attempt-engine implementation was added.

## 1. Executive summary

Phase 4 is **PARTIALLY COMPLETE**.

The repository already contains substantial Phase 4 implementation:

- assessment sessions, subject/date/time/venue/class-section and change-history workflows;
- class-derived and individual candidate allocation;
- candidate inclusion/exclusion, search/list and duplicate prevention;
- invigilator assignment and chief-invigilator designation;
- branch/tenant, resource and published-version lifecycle enforcement;
- active/stale venue and overlap validation;
- registered examination computers with stable codes, enrollment, venues and operational status;
- candidate-to-computer leases and one-time candidate credentials;
- heartbeat/disconnected/status dashboard behavior;
- secure submitted-awaiting-release and release-confirmation state;
- supervised card check-in and manual check-in exception;
- audit and immutable device/check-in event history;
- web devices and assessment-detail operations UI.

This pass added server-side candidate eligibility hardening, publication-required invigilator validation, academic-session/class-section consistency and visual-confirmation enforcement for card check-in.

Remaining acceptance work:

- dedicated writable PostgreSQL lifecycle fixtures for candidate, invigilator, device and rollback verification;
- real-browser examination operations/check-in workflow;
- practical 500+ candidate/device load or soak evidence;
- real kiosk/browser secure-release verification.

## 2. Dependency assessment

Phase 4 reuses Phase 3:

- published assessment versions;
- sessions and class-section mappings;
- assessment component snapshots;
- immutable published paper/configuration state.

No Phase 3 defect prevents the source-level Phase 4 implementation. Deferred Phase 3 PostgreSQL publication/snapshot verification remains a later system-wide acceptance task.

## 3. Sessions

Relevant backend:

- `AssessmentSessionService`
- `AssessmentSessionRepository`
- `AssessmentSessionClassRepository`
- `AssessmentValidationService`
- `AssessmentController`
- V102/V103/V104 migrations

Implemented:

- create, bulk-create, update and delete draft sessions;
- subject, date, start/end, venue, notes, class sections and check-in windows;
- school/branch/subject/venue ownership checks;
- date/time, overlap, venue and class eligibility validation;
- published-session postpone/cancel status change with append-only history;
- audit and notification hooks.

This pass strengthened `AssessmentValidationService` to:

- reject class sections outside the assessment academic session;
- require at least one invigilator before publication;
- preserve published scheduling immutability.

## 4. Candidates

Relevant backend and frontend:

- `AssessmentCandidateService`
- `AssessmentCandidateRepository`
- `CandidateAllocationRequest`
- assessment-detail candidate modal;
- assessment devices checked-in-candidate picker.

Implemented:

- derive candidates from active class-section enrollment;
- add individual candidates;
- exclude/remove candidates;
- keep individual/class-derived source distinction;
- scope candidates to organization/branch/resource;
- reject capacity overflow;
- preserve candidate history by version copy.

This pass hardened individual allocation to require:

- active, non-archived student enrollment;
- a current class section;
- matching assessment academic session;
- current class section assigned to the selected session.

Published roster correction is preserved by correction-version/copy behavior rather than silent mutation.

## 5. Invigilators

Relevant backend:

- `AssessmentInvigilatorService`
- `AssessmentInvigilatorRepository`
- `AssessmentValidationService`

Implemented:

- assign/remove invigilators;
- chief designation;
- duplicate assignment protection;
- active staff and branch/organization validation;
- timetable overlap and invigilator overlap checks;
- audit history.

Before publication, validation now reports an error when no invigilator is assigned.

## 6. Venues

Existing venue functionality is reused:

- active exam venue selection;
- branch/organization ownership;
- venue capacity;
- candidate-count capacity rejection;
- venue overlap validation;
- venue display in session and device operations.

No new room/capacity policy was invented. Capacity remains the existing venue data value.

## 7. Devices

Relevant backend:

- `AssessmentComputer`
- `AssessmentComputerController`
- `AssessmentDeviceClientController`
- `AssessmentDeviceService`
- `AssessmentComputerRepository`
- `AssessmentDeviceLeaseRepository`
- V103/V104 migrations.

Implemented:

- stable computer code and unique branch identity;
- venue/branch/tenant ownership;
- active/maintenance/retired status;
- one-time enrollment credentials;
- hashed device and candidate credentials;
- 15-second heartbeat and 45-second stale threshold;
- reserved, credential issued/redeemed, in use, submitted pending release, recovery required and released lease states;
- active per-computer/per-candidate lease uniqueness;
- one-time candidate credential replay protection;
- secure submission/release contract;
- recovery to an available replacement computer after identity verification;
- immutable device event history.

The dashboard distinguishes available, reserved, in use, submitted pending release, disconnected, maintenance/retired, recovery required and unknown states.

## 8. Identity and check-in

Relevant backend/frontend:

- `AssessmentCandidateCheckInService`
- `AssessmentCandidateCheckIn`
- `StudentIdCardService`
- assessment devices check-in UI.

Implemented:

- card check-in separate from Gate attendance;
- invigilator-assigned-session enforcement;
- published/scheduled/active session enforcement;
- active card token verification;
- card-versus-candidate binding;
- manual exception with 1–500 character reason;
- immutable check-in records;
- audit of card version and manual reason;
- check-in status list.

This pass added an explicit `visualConfirmed=true` requirement for card check-in. The backend rejects card confirmation without invigilator visual confirmation and records it in audit details.

## 9. Security and permissions

Existing Phase 4 permissions are reused:

- `ASSESSMENT_VIEW`
- `ASSESSMENT_UPDATE`
- `ASSESSMENT_PUBLISH`
- `ASSESSMENT_MANAGE_CANDIDATES`
- `ASSESSMENT_MANAGE_INVIGILATORS`
- `ASSESSMENT_MANAGE_VENUES`

Server enforcement remains in controllers and services. Manual card-exception entry now uses the invigilator permission rather than the venue-only permission.

## 10. Test evidence

Backend command:

`.\school-os-api\gradlew.bat -p .\school-os-api test --tests '*AssessmentValidationServiceTest' --tests '*AssessmentCandidateCheckInServiceTest' --tests '*AssessmentCheckInWindowTest' --tests '*AssessmentDeviceServiceTest' --tests '*AssessmentCandidateCheckInMigrationContractTest' --tests '*AssessmentDeviceMigrationContractTest' --tests '*AssessmentSessionComponentMappingTest' --console=plain`

Frontend command:

`npm test -- --run src/features/academics/scheduling/assessment-devices-page.test.tsx src/features/academics/scheduling/assessment-detail-page.test.tsx`

Frontend typecheck:

`npm run typecheck`

`git diff --check`

Actual backend result: 43 tests, 43 passed, 0 failed, 0 errors, 0 skipped.
Actual frontend result: 4 tests, 4 passed, 0 failed, 0 errors, 0 skipped.
Frontend typecheck and `git diff --check` passed.

No isolated PostgreSQL variables were available, so no real database lifecycle or rollback evidence was produced.

## 11. Remaining gaps

1. Real PostgreSQL candidate/roster/lease/rollback fixtures.
2. Real-browser session/candidate/invigilator/device/check-in workflow.
3. Persisted visual-confirmation audit verification.
4. Real kiosk secure-release/browser cleanup verification.
5. 500+ candidate/device load/soak evidence.
6. Browser camera/ID-card QR workflow end-to-end.

## 12. Phase 4 status

**PARTIALLY COMPLETE.**

The source implementation and focused unit/component verification are substantial. PostgreSQL persistence, real-browser operations and practical scale/load verification remain open. Phase 5 was not started.
