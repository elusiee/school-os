# School OS - Phase 4 to Phase 5 Integration Readiness Assessment

**Assessment date:** 22 December 2026
**Baseline:** `dbaffa8b91c67fa8133bbd62b89d71607cce46ff`
**Scope:** Read-only source and test evidence assessment. No application code, migration, database, Azure, Git or deployment operation was performed.

## 1. Executive summary

**Readiness verdict: PARTIAL / SOURCE REMEDIATION COMPLETE / ACCEPTANCE NOT READY.**

Phase 4 and Phase 5 share the same core identities:

- candidate: `AssessmentCandidate.id`
- sitting: `AssessmentSession.id`
- published paper: `AssessmentCandidatePaper.id`
- device: `AssessmentComputer.id`
- lease: `AssessmentDeviceLease.id`
- attempt: `AssessmentAttempt.id`
- result: `AssessmentAttemptResult.id`

The source implementation is substantially integrated:

- candidate check-in precedes computer assignment and credential issuance;
- candidate/device/sitting lease binding is enforced at attempt start and answer/submission operations;
- one active attempt and one active lease are protected by database indexes and service locks;
- submission creates a result and changes the lease to `SUBMITTED_PENDING_RELEASE`;
- secure release changes the lease to `RELEASED` and is row-lock protected;
- reset preserves the prior attempt/answers/events/result and requires a secure release.

The three source-level lifecycle defects identified by this assessment have been remediated:

1. **Answer synchronization now rejects future client versions.** Normal updates require an exact server version, identical retries remain idempotent, stale lower-version same-payload retries remain supported, and stale/conflicting payloads are rejected.
2. **Attempt start and resume now revalidate session eligibility.** The authoritative operation rejects cancelled, unpublished, inactive or otherwise ineligible sessions and also rechecks candidate eligibility and the lease.
3. **Secure release now uses a one-time server-issued cleanup nonce.** The kiosk clears the candidate cookie and application-managed buffer/state before confirmation, and the server refuses confirmation until the nonce, attempt, lease and device match and the candidate cookie is absent. This remains application-level proof, not OS/browser-profile forensic guarantee.

Additional integration acceptance work remains:

- attempt start/resume should explicitly recheck the current session status/published state rather than relying only on the lease issued earlier;
- PostgreSQL, real-browser, secure-release cleanup and 500+ load evidence are unavailable.

## 2. Existing architecture and reused services

Phase 4:

- `AssessmentCandidateCheckInService`
- `AssessmentCandidateService`
- `AssessmentInvigilatorService`
- `AssessmentSessionService`
- `AssessmentDeviceService`
- `AssessmentComputerController`
- `AssessmentDeviceClientController`

Phase 5:

- `AssessmentAttemptService`
- `AssessmentAttemptClientController`
- `AssessmentAttemptDeadlineScheduler`
- `AssessmentAttemptRepository`
- `AssessmentAttemptAnswerRepository`
- `AssessmentAttemptEventRepository`
- `AssessmentAttemptResultRepository`

Supporting persistence:

- V103: immutable candidate check-in
- V104: computers, leases and immutable device events
- V105: attempt, answer, event and result persistence
- V107: attempt limit and reset policy
- V108: RESET answer immutability
- V109: navigation position, expired-attempt index and incident linkage

No parallel attempt, device, candidate or gradebook system is used.

## 3. Phase 4 to Phase 5 integration matrix

| Lifecycle transition | Starting state | Trigger | Backend enforcement | Persistence | Authorization | Resulting state | Failure handling | Verification |
|---|---|---|---|---|---|---|---|---|
| Published roster and sitting | Draft assessment, no published candidate paper | Assessment publish | `AssessmentService.publish`, `AssessmentPaperService.publishSnapshot` | Published assessment version, snapshot, candidates and candidate papers | `ASSESSMENT_PUBLISH`; tenant/branch/section scope | Published immutable version and candidate roster/papers | Publication throws before version/snapshot transition if validation fails | Unit/component source evidence; PostgreSQL publication verification blocked |
| Candidate card check-in | Included candidate, scheduled sitting | Invigilator scans card and confirms visual identity | `AssessmentCandidateCheckInService.checkIn` | `assessment_candidate_check_ins` immutable row | Assigned invigilator; active account; invigilator permission; tenant/branch | Check-in verified, card version/audit recorded | Repeat/unallocated/inactive/ineligible session rejected | Candidate check-in unit tests pass; DB fixture not run |
| Manual check-in | Included candidate, no card verification | Assigned invigilator submits reason | `AssessmentCandidateCheckInService.checkInManually` | Check-in row with `MANUAL_EXCEPTION` and reason | Invigilator permission and assigned-session check | Audited manual check-in | Blank reason or repeat/rejected candidate rejected | Unit/migration contract coverage exists |
| Computer registration | Active exam venue | Staff registers computer | `AssessmentDeviceService.createComputer` | `assessment_computers` enrollment state | `ASSESSMENT_MANAGE_VENUES`; branch/venue ownership | Enrollment code issued | Duplicate code/capacity/inactive venue rejected | Unit/migration tests pass |
| Candidate-to-device assignment | Candidate checked in; computer available | Invigilator assigns candidate | `AssessmentDeviceService.assignCandidate` | `assessment_device_leases` status `RESERVED` | Invigilator permission; scheduled session; venue match; candidate included/checkedin | Computer/candidate lease reserved | Duplicate computer/candidate or unverified candidate/checkin rejected | Unit tests cover session/candidate/lease rules |
| Candidate credential issuance | Reserved lease | Invigilator issues code | `AssessmentDeviceService.issueCandidateCode` | Hash and expiry on lease; status `CREDENTIAL_ISSUED` | Assigned invigilator/session and check-in | One-time code available for kiosk | Lease state/release/candidate checkin rechecked | Unit tests/migration contract pass |
| Credential redemption | CREDENTIAL_ISSUED | Kiosk redeems code | `AssessmentDeviceService.redeemCandidateCode` | Status `CREDENTIAL_REDEEMED`; candidate token hash/expiry and HttpOnly cookie | Device cookie and exact candidate code/tenant | Candidate access bound to sitting/computer/candidate | Invalid replay/expired/other device rejected and failed attempts tracked | Controller/unit tests pass |
| Attempt start | CREDENTIAL_REDEEMED and no active attempt | Candidate starts in kiosk | `AssessmentAttemptService.start` | `assessment_attempts` row; result lease moves to `IN_USE` | Candidate/device cookies; exact lease/candidate/session/tenant/branch | `IN_PROGRESS`, attempt number, server deadline and candidate paper | Existing active attempt returns only when same lease; mismatch/policy limit/paper missing rejected | Unit/resume/policy tests pass; persisted DB skipped |
| Attempt resume/recovery | IN_PROGRESS with valid lease | Browser refresh/reconnect calls resume | `AssessmentAttemptService.resume` | Reads attempt/answers from persisted tables | Candidate/device/lease/session/candidate/tenant/branch exact match | Server deadline, current question, answer versions and attempts returned | Mismatch unauthorized; expired attempt auto-submitted | Unit/component tests pass; no real persisted browser test |
| Answer synchronization | IN_PROGRESS | Autosave/reconnect | `AssessmentAttemptService.saveAnswer` | `assessment_attempt_answers`, sync version | Exact attempt/candidate/device/lease and in-progress status | Answer persisted; sync version incremented | Stale low versions can return same answer; invalid payload/size/navigation rejected | Unit/component tests pass; one high-sync-version gap remains |
| Navigation | IN_PROGRESS | Candidate moves question | `AssessmentAttemptService.navigate` | `assessment_attempts.current_question_number` and event | Exact lease/candidate/device; snapshot navigation mode | Current question changes or sequential bypass rejected | Submitted attempt/deadline rejects; direct API free/sequential enforced | Unit/component tests pass |
| Normal/automatic submission | IN_PROGRESS | Candidate submit or deadline scheduler | `AssessmentAttemptService.completeSubmission`; `confirmAttemptSubmission` | Attempt status, result, marks, event and device lease | Exact candidate/device lease and attempt lock | SUBMITTED/AUTO_SUBMITTED; DRAFT/PENDING_MODERATION result; lease SUBMITTED_PENDING_RELEASE | Submission transaction rollback joins lease update; second submit returns existing result | Unit/policy tests pass; persisted end-to-end blocked |
| Secure release | SUBMITTED_PENDING_RELEASE | Kiosk posts release confirmation | `AssessmentDeviceService.confirmSecureRelease` | Lease status RELEASED and release metadata | Device token; exact pending lease/submission confirmation | Live status AVAILABLE | Concurrent call rechecked under lease row query; invalid state rejected | Unit/component tests pass; browser cleanup acknowledgement absent |
| Reset/retake | Submitted attempt | Authorized staff reset | `AssessmentAttemptService.resetAttempt` | Attempt status RESET, reset metadata/audit/event; old rows preserved | Reset permission, reason, secure released lease, protected result checks | Historical state preserved; next attempt can be allocated/started | Permission/reason/lease/result/limit failures reject | Unit/PG lifecycle test source exists; PG suite skipped |

## 4. Critical security and lifecycle findings

### Candidate start with published session and roster

**Finding: MOSTLY ENFORCED, ONE SESSION-STATE GAP.**

- `start` loads the lease and `candidateRepository.findForAttemptPolicy`, requiring the candidate ID and included roster record on the session.
- `requireCandidateAccess` confirms the candidate code and exact computer lease.
- `candidatePaperRepository.findByCandidateIdAndSnapshotVersionId` requires a candidate paper for the published version.
- It does not independently recheck `AssessmentSessionStatus.SCHEDULED`, `AssessmentVersionStatus.PUBLISHED`, or `Assessment.isActive` after an existing lease remains. The lease can have been issued earlier, and the session could later be postponed/cancelled or version status changed.
- Existing `assignCandidate` and `issueCandidateCode` call `requireAssignedSession(..., true)`, so normal issuance is scheduled/published at issuance time. Direct late start/resume is the remaining gap.

### Attempt on a device not allocated to the candidate

**ENFORCED.**

`authorizedAttempt` and `start` require the lease computer/candidate/session/tenant/branch/lease ID to match. `requireCandidateAccess` requires the exact current computer device cookie and candidate cookie.

### Two candidates active on the same device

**ENFORCED.**

Database active lease indexes and `assignCandidate` checks reject simultaneous candidate/computer active leases. Attempt repository also has a unique active attempt per session/candidate.

### Candidate using another candidate's lease or attempt

**ENFORCED.**

The candidate/lease/attempt identity checks cover candidate ID, session ID, lease ID, organization and branch. Cookies are separate candidate/device credentials.

### Disconnect during attempt

**PARTIAL / ACCEPTED SOURCE BEHAVIOR.**

- Heartbeats update the computer; stale last heartbeat produces `DISCONNECTED` live status.
- The lease and attempt remain persisted and do not become Available or reset automatically.
- Reconnect requires the same valid candidate/device cookies and same lease.
- Local buffered answers reconcile with the server and are not silently overwritten by older local data.

Real-browser recovery and 500+ disconnect behavior are NOT VERIFIED.

### Submitted attempt modification/resubmission

**ENFORCED.**

Attempt status prevents answer writes after submission. V108 protects `SUBMITTED`, `AUTO_SUBMITTED`, `ABANDONED` and `RESET` answer updates/deletes. Submission returns the existing result if already submitted, and active-attempt lookup is row locked.

### Secure release idempotency/concurrency

**PARTIAL / CONCURRENTLY SAFE.**

- Lease status must be `SUBMITTED_PENDING_RELEASE`, submission reference and confirmation must exist.
- Lease lookup is row locked and computer/candidate state is updated in one transaction.
- A second/repeated call normally finds no active lease and rejects, so it is not an idempotent success response but it does not make another state transition.

### Available before cleanup

**NOT SAFE / GENUINE INTEGRATION GAP.**

The server sets `RELEASED` and live status `AVAILABLE` inside `confirmSecureRelease` before the browser's `onSuccess` clears React state and `sessionStorage`. The server does not receive or verify a cleanup acknowledgement. If the response succeeds at the network edge but the browser fails to clear, or cleanup throws, the server can still mark the lease Available.

### Browser closes unexpectedly

**PARTIAL.**

- If closure happens before submission, in-progress attempt/answers and lease remain; reconnect can resume.
- If closure happens after server submission, the lease is `SUBMITTED_PENDING_RELEASE` and remains unavailable.
- If closure happens after release request succeeds, server release is already recorded and browser sessionStorage is normally gone with the closed tab, but the server has no cleanup evidence.

### Invigilator stuck release state

**ENFORCED/AVAILABLE IN UI.**

The operations and device dashboards show submitted pending release, and the secure release endpoint is kiosk/device initiated. Staff can view lease status/event history. There is no separate staff “force release” endpoint; this is intentionally not silently inferred.

### Audit state transitions

**MOSTLY ENFORCED.**

Attempt, answer, event, device, lease, reset, submission and check-in actions have existing audit/device/attempt event records. Candidate focus/visibility events are allowlisted. Browser-visible event details are server augmented.

No audit record proves browser cleanup, and no cleanup acknowledgement audit exists.

### Tenant and branch boundaries

**ENFORCED WHERE SOURCED.**

Attempts, answers, leases, check-ins and staff operations carry organization/branch checks and exact candidate/session/lease comparisons. The device cookie is also bound to the lease tenant/branch.

Persisted cross-tenant/branch integration fixtures are NOT VERIFIED.

## 5. Genuine implementation gaps

1. **Answer sync version:** FIXED.
   - `AssessmentAttemptService.saveAnswer` treats `syncVersion` as the client's base server version.
   - Exact payload retries are idempotent.
   - A base version older than the server is stale and rejected unless it is an identical retry for the immediately previous server version.
   - A base version newer than the server is rejected.
   - A request at the current server version with changed content is a legitimate sequential update and advances to the next version.
   - Pessimistic attempt/answer locking serializes concurrent writes so a second conflicting request cannot overwrite the first writer.

2. **Start/resume session eligibility:** FIXED.
   - `start` and active-attempt `resume` recheck assessment active, version published, session scheduled and candidate included.

3. **Secure release cleanup:** SOURCE REMEDIATED.
   - V110 adds nonce/expiry/completion metadata. The kiosk prepares cleanup, clears candidate/application state, then confirms with the scoped nonce and attempt ID.
   - Browser-storage forgery and OS/browser-profile erasure remain outside the web application's trustworthy proof. A standard browser does not prove actual OS-level sanitization.

## 6. Integration gaps

1. Submission, attempt result and lease transition are mostly integrated in one transaction through `completeSubmission`/`confirmAttemptSubmission`, but PostgreSQL transaction rollback under a real failure is not verified.
2. Refresh/reconnect restoration is connected to candidate papers, answer rows and navigation position, but real network-loss and lost-response browser tests are missing.
3. Kiosk sessionStorage reconciliation is integrated but browser-close/session-expiry behavior is unverified.
4. Candidate check-in visual confirmation is now source-connected in this worktree, but persisted audit fixture verification is unavailable.
5. Reset lifecycle is source-integrated with secure release and attempt history, but dedicated PostgreSQL suite skips without credentials.
6. Browser/tab visibility, connectivity and sync-failure event UI exists, but real-browser event/incident persistence is unverified.

## 7. Deferred acceptance verification

Not classified as missing features:

- PostgreSQL migration and fixture verification for V105–V109;
- real persisted answer sync and stale/high-version tests;
- real persisted resume/reconnect and navigation state;
- real persisted submitted/result/lease/reset/rollback lifecycle;
- real browser refresh/disconnect/recovery/close/cleanup;
- secure-release acknowledgement/browser cleanup;
- 500+ concurrency/load/soak;
- real kiosk and staff reset browser workflows.

## 8. Existing test evidence

Backend focused Phase 4–5 selectors:

- 87 tests discovered;
- 65 passed;
- 22 skipped;
- 0 failed;
- 0 errors.

The 22 skips are the two PostgreSQL suites with 11 cases each.

Focused lifecycle remediation rerun:

- 49 tests discovered;
- 49 passed;
- 0 failed;
- 0 errors;
- 0 skipped.

This rerun covered answer versioning, resume/session eligibility and device cleanup/release source behavior.

Frontend focused CBT/operations tests:

- 4 test files;
- 15 tests passed;
- 0 failed.

A second focused remediation frontend rerun passed:

- 3 test files;
- 11 tests passed;
- 0 failed.

Frontend typecheck passed.

The dedicated PostgreSQL credentials are unavailable. No PostgreSQL test used the dedicated database.

## 9. Exact dependencies and blockers

Immediate implementation blockers before safe lifecycle completion:

The source fixes for answer sync monotonicity, session eligibility and nonce-based cleanup are implemented.
No remaining source implementation blocker is established in this report; acceptance verification remains blocked.

Acceptance blockers:

1. Dedicated isolated PostgreSQL URL/role/password.
2. Real-browser infrastructure for kiosk and staff reset workflows.
3. Practical load environment for 500+ candidate/device concurrency.

## 10. Recommended implementation order

1. Retain and verify the existing answer/session/nonce source fixes.
2. Add PostgreSQL integration fixtures for V110 cleanup, answer version monotonicity and complete lifecycle behavior.
3. Add real-browser disconnect/refresh/close/secure-release tests.
4. Run concurrency/load tests only after isolated database/browser verification.

## 11. Readiness verdict

**SOURCE REMEDIATION COMPLETE / ACCEPTANCE NOT READY.**

Phase 4 and Phase 5 are substantially integrated, and the three identified implementation gaps now have source fixes and focused tests. The normal happy path is source-connected, but PostgreSQL, real-browser secure-release and 500+ load evidence remain required before an end-to-end lifecycle completion claim.
