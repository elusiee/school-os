# School OS - Phase 6 Marking, Moderation and Results Gap Analysis

**Audit date:** 23 December 2026
**Baseline:** `dbaffa8b91c67fa8133bbd62b89d71607cce46ff`
**Scope:** Read-only audit plus focused Phase 6 implementation. No Phase 7 or Phase 8 functionality was added.

## 1. Executive summary

Phase 6 is **PARTIALLY COMPLETE**.

Existing backend infrastructure already provided:

- submitted attempt and answer persistence;
- objective marking for supported types;
- manual mark/review fields;
- DRAFT/PENDING_MODERATION/APPROVED/PUBLISHED/CORRECTED result statuses;
- result total maximum/awarded fields;
- approve and publish operations;
- an immutable attempt answer snapshot boundary;
- existing assessment operations and result transfer boundaries.

This implementation pass added:

- forward-only V111 marking-governance migration;
- separate marking, moderation, approval, publication and correction permissions;
- mark/marking-workspace APIs;
- moderation submission and return APIs;
- controlled result correction API;
- mark-change history and result-correction history entities;
- idempotent repeated publication behavior;
- resource-scoped marking workspace and result operations;
- authenticated operations-page marking/correction controls.

Remaining acceptance work:

- real PostgreSQL persistence and migration application for V111;
- real-browser marking/moderation/approval/publish/correct flows;
- persisted mark-history and correction-revision verification;
- end-to-end moderation role separation with real custom roles;
- concurrent marking/approval integration tests;
- isolated database rollback tests.

## 2. Existing functionality reused

The implementation reused:

- `AssessmentAttemptService`;
- `AssessmentResultController`;
- `AssessmentAttemptResult`;
- `AssessmentAttemptResultMark`;
- `AssessmentAttemptResultStatus`;
- `AssessmentAttemptMarkingStatus`;
- `AssessmentObjectiveMarkingService`;
- `AssessmentCandidatePaper`;
- `AssessmentOperationsPage`;
- existing audit and resource-scope services;
- existing `StudentScore`/`CbtScoreTransferService` boundary.

No subject score table or report-card calculator was changed. Phase 7 transfer remains separate.

## 3. Objective marking

Existing objective marking is retained:

- single-choice full/zero;
- true/false full/zero;
- numerical tolerance;
- exact short-answer with optional manual review;
- explicit exact-answer partial credit for multiple-choice/matching/ordering;
- essay and fill-in-the-blank unresolved/manual behavior.

The same snapshot answer-key and marking-rules JSON is consumed from the candidate paper.

## 4. Subjective marking

The existing manual mark API remains, with a dedicated permission and resource-scope check:

- only submitted/auto-submitted attempts can be marked;
- marks must be zero through question maximum;
- reason is required;
- reviewer/ timestamp/reason are stored;
- every mark change is appended to mark history.

The marking workspace exposes candidate, result, submitted answer, snapshot prompt/options, marking rules and mark fields to authorized markers/moderators/approvers.

## 5. Moderation

States reuse existing `AssessmentAttemptResultStatus`:

- DRAFT: not yet submitted or returned for correction;
- PENDING_MODERATION: marking is waiting for moderation;
- APPROVED: approved result;
- PUBLISHED: published result;
- CORRECTED: reasoned correction created.

Moderators can return a pending result to DRAFT with an audited 1–2000-character reason.

## 6. Approval and publication

Approval remains protected by submitted-attempt, result, unresolved-mark and resource-scope checks.

Publication is idempotent: repeated publication of an already PUBLISHED result returns the existing result.

Publication still requires APPROVED status and submitted/auto-submitted attempt status.

## 7. Corrections

Corrections use a reason-required operation and create append-only correction history. The current result status becomes CORRECTED and the total awarded value can be adjusted within total maximum. Historical original totals/status are retained in correction records.

`CORRECTED` results remain protected from reset and score/result operations according to existing reset/result protections.

## 8. Permissions

V111 seeds:

- `ASSESSMENT_MARK_SUBMIT`
- `ASSESSMENT_MODERATE_RESULTS`
- `ASSESSMENT_APPROVE_RESULTS`
- `ASSESSMENT_PUBLISH_RESULTS`
- `ASSESSMENT_CORRECT_RESULTS`

V111 grants marking to teacher/class-teacher and all five governance permissions to system owner, administrator and principal roles. Custom-role grants remain configurable and backend-enforced.

## 9. Frontend

The assessment operations page now includes a marking workspace for submitted attempts:

- candidate/result context;
- question-level submitted response;
- marks and feedback;
- submit for moderation;
- moderation return;
- approval;
- idempotent publication;
- reason/total correction.

The UI is permission-gated and calls existing/new backend endpoints.

## 10. Phase 7 contract

Phase 7 should consume:

- an attempt ID;
- PUBLISHED result status;
- result ID;
- total awarded/maximum;
- submitted/approved/published timestamps;
- existing assessment session/component mapping;
- existing `CbtScoreTransferService` idempotency/provenance mechanism.

No new Phase 7 gradebook implementation was added.

## 11. Test evidence

- Phase 6 backend lifecycle/migration/marking focused rerun: 30 tests passed.
- Assessment operations frontend rerun: 4 tests passed.
- Frontend typecheck passed.
- `git diff --check` passed.
- PostgreSQL fixture and real-browser evidence remain unavailable because dedicated database variables and browser infrastructure are not present.

## 12. Outstanding blockers

1. V111 migration has not been applied to any database.
2. Mark-history/correction history requires real PostgreSQL fixture verification.
3. Concurrent marker/moderator/approval operations require persisted lock tests.
4. Real-browser marking/moderation/approval/publish/correction verification is missing.
5. Custom role assignment and resource-scope behavior need authenticated end-to-end tests.

## 13. Targeted append-only remediation

Forward-only migration `V114__assessment_append_only_history_protection.sql` adds
PostgreSQL `BEFORE UPDATE OR DELETE` triggers for:

- `assessment_attempt_result_mark_history`
- `assessment_attempt_result_corrections`
- `assessment_cbt_score_reconciliations`

The shared trigger raises PostgreSQL SQLSTATE `55000` and rejects ordinary mutation.
INSERT remains permitted. No existing V111 or V112 migration was edited. PostgreSQL
trigger behavior is not claimed until an isolated PostgreSQL test is available.

## 14. Phase 6 status

**PARTIALLY COMPLETE.**

The marking, moderation, approval, publication and correction source lifecycle is implemented with permissions, history and UI. PostgreSQL persistence, real-browser acceptance and concurrency evidence remain outstanding.
