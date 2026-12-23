# School OS - Phase 7 Gradebook Integration Gap Analysis

**Audit date:** 23 December 2026
**Baseline:** `dbaffa8b91c67fa8133bbd62b89d71607cce46ff`
**Scope:** Read-only gradebook/CBT transfer audit plus the focused Phase 7 implementation pass. No Phase 8 functionality was added.

## 1. Executive summary

Phase 7 is **PARTIALLY COMPLETE**.

Existing Phase 7 foundation:

- V106 creates `assessment_cbt_score_transfers` and provenance fields on `StudentScore`.
- `CbtScoreTransferService` maps approved/published CBT results to the existing `AssessmentConfig` and draft `StudentScore`.
- It scales CBT awarded/maximum marks to the configured component maximum.
- It uses a SHA-256 transfer key derived from attempt/result identity.
- It rejects practice attempts and unapproved results.
- It rejects submitted existing scores and unrelated draft scores.
- `AssessmentResultController` exposes transfer.

Remaining gaps:

- no service-level permission/reconciliation status API;
- no explicit corrected-result reconciliation;
- concurrency protection is incomplete;
- result status handling does not clearly distinguish pending transfer, already transferred, blocked, failed and reconciliation required;
- frontend has no transfer visibility/reconciliation controls;
- mapping should validate exact academic session/term/subject/class/branch/organization config;
- transfer tests cover only practice/unapproved rejection and do not prove success, idempotency or locking;
- PostgreSQL and browser verification are unavailable.

## 2. Existing gradebook model

The authoritative gradebook records are `AssessmentConfig` and `StudentScore`.

`AssessmentConfig` includes organization, branch, academic session, term, subject, class, weight, maximum, lock and delivery/aggregation policy.

`StudentScore` includes student, assessment config, class section, earned score, recorder, timestamps, submitted flag and CBT provenance fields.

`ScoreLifecycleService` protects submitted scores and requires resource-scoped permission, tenant/branch/student/class/config scope and configured maximum.

## 3. Existing transfer implementation

`CbtScoreTransferService.transfer`:

- locks no attempt/result row explicitly;
- verifies attempt status and practice flag;
- requires APPROVED or PUBLISHED result;
- derives a unique transfer key;
- returns an existing score for an existing transfer;
- finds a session class mapping that is CBT/SINGLE and matches the candidate current class;
- loads an exact config only if locked;
- validates organization/branch but not every academic session/term/subject/class field;
- rejects an existing submitted score;
- rejects an unrelated existing draft;
- scales CBT result to config maximum;
- creates the StudentScore as draft/unsubmitted;
- creates an immutable-looking transfer record.

## 4. Required gaps

### 4.1 Concurrency

The transfer key and transfer result/student-score unique constraints help. Explicit attempt/result pessimistic locking and StudentScore lookup locking are still required for a safe concurrent implementation.

### 4.2 Corrected-result reconciliation

A corrected CBT result keeps the same result/attempt identity in the existing model, but V106 has no reconciliation record or reconciliation operation. An existing transfer must not update a submitted/locked score silently.

The implementation will add append-only reconciliation history and require `ASSESSMENT_CBT_RECONCILE` permission.

### 4.3 Status visibility

Frontend should derive/receive transfer status:

- eligible;
- transferred;
- blocked submitted/locked;
- failed/retryable;
- reconciliation required.

Transfer failure audit remains needed.

## 5. Permissions

Existing transfer endpoint uses `SCORE_CREATE`. Reconciliation will use a separate `ASSESSMENT_CBT_RECONCILE` permission if no existing permission represents transfer reconciliation.

The existing system can use `SCORE_CREATE` for eligible transfer initiation and `SCORE_UPDATE/SCORE_SUBMIT` resource scope for existing draft score protections.

## 6. Implementation pass

- Added forward-only `V112__assessment_cbt_transfer_reconciliation.sql` with `ASSESSMENT_CBT_RECONCILE` permission and append-only reconciliation history.
- `CbtScoreTransferService.transfer` now locks the attempt/result row for the transfer transaction.
- Student score lookup for transfer/reconciliation uses a pessimistic write lock.
- Exact mapping validation compares organization, branch, academic session, term, subject and class to the locked assessment config.
- Existing transfer plus CORRECTED result requires reconciliation instead of silent overwrite.
- Reconciliation rejects submitted scores and updates only an existing draft score.
- Reconciliation records previous/current scores, config, student score, reason, actor and timestamp.
- Added transfer status and reconciliation API endpoints.
- Assessment operations UI exposes transfer status and reconciliation controls when permissions allow.

The existing transfer tests were not expanded to full database success/idempotency/concurrency. PostgreSQL and real-browser verification remain blocked.

## 7.1 Test evidence

- Forced focused backend rerun: `CbtScoreTransferServiceTest` plus `CbtScoreTransferMigrationContractTest` passed 6 tests.
- Assessment operations frontend rerun passed 4 tests.
- Frontend typecheck passed.
- `git diff --check` passed.
- No PostgreSQL database was used, and no real-browser reconciliation/report-card flow was exercised.

## 8. Targeted concurrent-transfer remediation

The first-transfer path now flushes `StudentScore` and transfer inserts inside the
existing transaction and explicitly inspects database unique-constraint violations.
Known first-transfer constraints include `uq_student_assessment`,
`uq_student_scores_cbt_transfer_key`, and the CBT transfer unique result/attempt/score/key
constraints. A matching violation is returned as a controlled conflict; unrelated
constraint violations are rethrown and not misclassified.

The attempt row remains pessimistically locked, and the existing database
`uq_student_assessment` constraint remains in place. A second transaction that
starts after the successful transfer may observe the existing transfer and remain
idempotent. A simultaneous competing insert is prevented by the database and
returns a conflict instead of a success-shaped response.

PostgreSQL two-connection concurrency is not executed in this task because the
isolated database credentials are unavailable.

## 9. Phase 7 status

**PARTIALLY COMPLETE.**

The source foundation and focused reconciliation implementation exist, but isolated PostgreSQL success/idempotency/concurrency and real-browser verification remain incomplete.
