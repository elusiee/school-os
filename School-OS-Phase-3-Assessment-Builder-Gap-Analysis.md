# School OS - Phase 3 Assessment Builder and Publication Gap Analysis

**Audit date:** 22 December 2026
**Baseline:** `dbaffa8b91c67fa8133bbd62b89d71607cce46ff`
**Scope:** Read-only dependency audit plus the focused implementation pass for the Assessment Builder and publication workflow. No Phase 4 or Phase 5 functionality was added.

## 1. Executive summary

Phase 3 is **PARTIALLY COMPLETE**.

The repository already contains a substantial Phase 3 implementation:

- V102 paper configuration, sections, pools, snapshots and candidate variants.
- Manual, blueprint and hybrid paper composition.
- Fixed and randomized question pool validation.
- Paper templates.
- Snapshot capture and immutable snapshot database triggers.
- Candidate paper variants with shuffled questions/options.
- Authenticated assessment paper save, validate, preview and snapshot APIs.
- Web paper builder and assessment detail publication/correction workflow.
- Backend publication authorization and published-version lifecycle.

The implementation pass closed two concrete gaps:

- Correction-draft paper copy now preserves `navigationMode` and existing attempt/attempt-limit policy fields.
- Unauthorized fixed question selections are converted into paper-validation issues instead of leaking an access exception.

The remaining acceptance work is isolated writable-PostgreSQL publication/snapshot verification and real-browser end-to-end publication evidence. The dedicated database variables are unavailable, and no real-browser runner is configured.

## 2. Dependency assessment

Phase 3 depends on the current Phase 2 implementation. No blocking Phase 2 defect prevents the source-level Phase 3 workflow:

- `QuestionBankService.requireApprovedVersionForAssessment` verifies approved private/shared question eligibility.
- `QuestionBankService.findApprovedVersionsForAssessment` supplies blueprint candidates.
- Private approved questions are reusable by authorized owners.
- Approved shared question revisions remain historical until review.
- V102 remains the snapshot mechanism; no second snapshot model was introduced.

Phase 2 outstanding acceptance work remains separate and is not falsely marked complete:

- dedicated PostgreSQL fixture verification;
- persisted Question Bank lifecycle and isolation;
- real-browser Question Bank verification;
- media E2E verification;
- authoritative curriculum-topic dataset.

## 3. Backend findings

Relevant files:

- `school-os-api/src/main/resources/db/migration/V102__assessment_paper_builder.sql`
- `AssessmentPaperService.java`
- `AssessmentPaperController.java`
- `AssessmentService.java`
- `AssessmentPaperConfig.java`
- `AssessmentPaperRequest.java`
- `AssessmentPaperPoolRequest.java`

V102 provides:

- paper templates;
- paper configuration;
- sections and pools;
- fixed/blueprint pool questions;
- immutable paper and candidate snapshots;
- snapshot hash and candidate variants;
- session change history;
- snapshot/session-history mutation triggers.

The paper service:

- locks the editable assessment version;
- validates section order and class scope;
- validates fixed pool selection count and question availability;
- validates blueprint criteria and candidate-mark equivalence;
- rejects duplicate fixed questions and cross-pool duplicate versions;
- validates total marks and optional required answer count;
- warns if section time guidance exceeds duration;
- saves/flushes the paper structure transactionally;
- materializes print and candidate variants;
- snapshots prompt, options, answer key, marking rules, marks and media references;
- rejects later edits to published paper structures.

The assessment lifecycle:

- requires `ASSESSMENT_UPDATE` for draft changes;
- requires `ASSESSMENT_PUBLISH` for publication;
- validates schedule and paper before publication;
- creates a snapshot before marking the version published;
- supersedes the previous published version;
- records and audits publication.

## 4. Web frontend findings

Relevant files:

- `assessment-paper-builder.tsx`
- `assessment-paper-builder.test.tsx`
- `assessment-detail-page.tsx`
- `assessment-detail-page.test.tsx`
- `assessment-papers.ts`

The web builder supports:

- duration, attempt limit and navigation policy;
- instructions and paper templates;
- section subject/class/title/instructions/time guidance;
- fixed and blueprint pools;
- blueprint type/difficulty/topic/marks criteria;
- shuffle questions/options;
- question picker for approved versions;
- save, validate and preview actions;
- validation and preview feedback;
- published-version view-only behavior.

The assessment detail page supports:

- draft/validated/published status;
- validate and publish actions;
- confirmed publication;
- create correction draft;
- paper builder open/close.

## 5. Snapshot integrity

V102 snapshot JSON captures:

- assessment and version identity;
- assessment name/type/term/session;
- instructions;
- duration;
- attempt limit;
- navigation mode;
- total marks;
- template;
- sections;
- question version identity/type/subject/class/marks/prompt/options;
- topic and media references;
- answer keys and marking rules.

Candidate variants:

- preserve candidate/sitting context;
- select fixed or blueprint questions;
- number questions;
- shuffle questions/options where configured;
- retain a separate candidate answer-key variant.

Database triggers make snapshot and candidate-paper snapshot rows update/delete immutable, and snapshot-question rows immutable.

The remaining real-PostgreSQL acceptance gate is to insert a real persisted fixture, publish it, then change/archive/revise the source question and verify the snapshot JSON and variant remain unchanged.

## 6. CBT-specific configuration

The paper config includes duration, max attempts and navigation mode. CBT enablement remains associated with session delivery/component mapping rather than a separate assessment model.

The current paper builder does not implement candidate check-in, device assignment or attempt lifecycle. This remains Phase 4/5 scope.

## 7. Requirement status matrix

| Requirement | Status | Evidence / remaining work |
|---|---|---|
| Assessment/session/term/class/subject configuration | **COMPLETE (source)** | Existing assessment and session components are reused. |
| Assessment component and paper/CBT mapping | **COMPLETE (source)** | Existing V100/V102 mapping foundation remains intact. |
| Draft creation/editing | **COMPLETE** | Assessment lifecycle and paper save APIs/UI exist. |
| Manual fixed question selection | **COMPLETE** | Fixed pool resolver and question picker exist. |
| Blueprint selection | **COMPLETE** | Criteria and candidate-mark equivalence validation exist. |
| Hybrid composition | **COMPLETE** | Mixed fixed/blueprint build-mode validation exists. |
| Private question selection | **COMPLETE (source)** | Private approved versions are allowed for authorized owners. |
| Shared question selection | **COMPLETE (source)** | Approved sharing scope is enforced by the Question Bank service. |
| Pending/unauthorized question rejection | **COMPLETE** | Fixed resolver rejects unavailable/unauthorized versions as paper issues. |
| Duplicate question prevention | **COMPLETE** | Fixed-pool duplicates and cross-pool duplicate versions are rejected. |
| Sections/instructions/time guidance | **COMPLETE** | Section and pool configuration is persisted and validated. |
| Marks/total calculation | **COMPLETE (unit)** | Paper validation tests cover fixed totals and blueprint mark equivalence. |
| All nine question types | **COMPLETE (source)** | Question picker and snapshot support consume existing Question Bank types. |
| Validation before publication | **COMPLETE** | Schedule and paper validation run before publish. |
| Publication authorization | **COMPLETE** | `ASSESSMENT_PUBLISH` permission and tenant/branch locks are enforced server-side. |
| Published detail/status | **COMPLETE (source/UI)** | Assessment detail/version UI exposes published status and immutable view. |
| Cancellation/postponement | **COMPLETE (source)** | Existing assessment session change history remains available. |
| Snapshot creation | **COMPLETE (source)** | `publishSnapshot` creates paper, key, print and candidate variants. |
| Snapshot immutability | **COMPLETE (schema) / NEEDS DB VERIFICATION** | V102 triggers exist but real PostgreSQL update/delete attempts remain blocked. |
| Correction-draft copy | **COMPLETE** | Paper configuration and navigation/attempt policy copy is implemented. |
| CBT paper configuration | **COMPLETE (source)** | Duration/navigation/attempt/paper configuration exists; attempt engine remains Phase 5. |
| PostgreSQL integration | **BLOCKED** | Dedicated variables unavailable. |
| Real-browser publication | **BLOCKED** | No Playwright/real-browser runner is configured. |

## 8. Remaining implementation and verification gaps

1. Real PostgreSQL publication fixture:
   - create/publish a draft;
   - verify snapshot JSON and SHA;
   - revise/archive source questions;
   - verify snapshot, candidate variants and print/key JSON remain unchanged.
2. Real PostgreSQL trigger test:
   - update/delete snapshot and snapshot-question rows must be rejected;
   - candidate variants must remain update/delete immutable.
3. Real PostgreSQL transaction/concurrency test:
   - concurrent publication or correction must not create duplicate snapshots;
   - failed publication must roll back snapshot and candidate variant writes.
4. Real-browser publication test:
   - build/save/validate/preview/publish a real assessment;
   - create a correction draft and verify the published version remains view-only.
5. Media snapshot E2E:
   - publish with question media references;
   - verify restricted media references and PDF rendering against persisted snapshots.

## 9. Test evidence

- Backend paper/lifecycle command:
  `.\school-os-api\gradlew.bat -p .\school-os-api test --tests '*AssessmentPaperServiceTest' --tests '*AssessmentLifecycleServiceTest' --console=plain`
- The focused Phase 3 backend run passed.
- Frontend command:
  `npm test -- --run src/features/academics/scheduling/assessment-paper-builder.test.tsx src/features/academics/scheduling/assessment-detail-page.test.tsx`
- The focused frontend run passed: 5 tests.
- Frontend typecheck passed.
- Dedicated isolated PostgreSQL variables were unavailable, so no database writes or PostgreSQL publication/snapshot checks were executed.

## 10. Phase 3 status

**PARTIALLY COMPLETE.**

The source implementation and component/unit verification are substantial. The Phase 3 immutable-snapshot/database and real-browser publication gates remain open. No code should start Phase 4 or Phase 5 until those explicit blockers are resolved or recorded as approved deferred system-wide verification.
