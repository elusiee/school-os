# School OS - Phase 2 Question Bank Gap Analysis

**Audit date:** 22 December 2026
**Baseline:** `dbaffa8b91c67fa8133bbd62b89d71607cce46ff`
**Scope:** Read-only audit of the local backend, web frontend, mobile app, migrations and Phase 2 requirements. No application source, migration or database changes were made.

## 1. Executive summary

Phase 2 is **PARTIALLY COMPLETE**.

The implementation pass added the missing web authoring/governance/import/classification workflows and closed the backend private/shared-edit/partial-credit policy gaps. The remaining PostgreSQL fixture and dedicated-database verification are not complete because `SCHOOL_OS_QUESTION_BANK_IT_DB_URL`, `SCHOOL_OS_QUESTION_BANK_IT_DB_USERNAME`, and `SCHOOL_OS_QUESTION_BANK_IT_DB_PASSWORD` are unavailable.

The backend has a substantial Question Bank implementation: the V101 schema and permissions are present, all nine planned question types are stored and validated, immutable version records exist, organization/branch sharing and approval workflows are implemented, and CSV/XLSX import preview/confirmation and duplicate detection exist. There is also an implementation for rich prompt blocks, media references, topics, custom difficulties, answer-key protection and ownership reassignment.

The main remaining gaps are:

- The web frontend exposes only a read/search/list page. It does not provide question authoring, editing, version history, sharing approval, archive/restore, topic/difficulty management, import preview/confirmation or answer-key viewing.
- The mobile application has no Question Bank API, model, route or screen.
- No authoritative curriculum-topic dataset is present. CURRICULUM topics are supported by the data model, but no approved school catalog can be seeded.
- Persistent, database-backed HTTP and PostgreSQL fixture coverage for the full Question Bank workflow is incomplete. Unit/repository tests exist, but the repository PostgreSQL test is read-only and uses random IDs rather than real fixture-backed visibility assertions.
- Permanent deletion is intentionally absent. This is consistent with the plan's historical-safety rule; deletion is not a required Phase 2 default if archive/restore is complete.
- Partial marking configuration is validated as a boolean flag for supported types, but its exact scoring semantics are not an independently verified end-to-end Phase 2/Phase 6 policy. Negative marking is permission-gated and disabled when omitted.
- Equation rich text is implemented; candidate equation-editor/student drawing persistence and full media authoring UX remain outside the existing web UI and must remain separate from Question Bank CRUD unless explicitly scoped.

## 1.1 Implementation pass evidence

- Private questions now create directly approved private versions that remain eligible for authorized owners and private paper use. Their version history is still retained and answer-key access remains permission-controlled.
- Editing an approved private question creates a new approved private version.
- Editing an approved shared master creates a draft revision. `publishShared=true` is rejected on revision creation; it cannot replace the shared master by direct API manipulation.
- Branch/organization shared questions still require submit plus approve/reject review.
- Explicit answer-specific partial-credit award tables are validated and persisted for multiple-choice, matching and ordering. The system never infers proportional/fractional marks. Full correct answers remain full marks; unlisted answers remain zero unless an exact award entry is configured.
- The web page now includes browse/detail/version history, create/edit revision, private/shared status, review, approve/reject, archive/restore, CSV/XLSX import preview/confirmation, topic/difficulty management and media upload.
- Mobile remains explicitly deferred; no mobile Question Bank API, route or model was added.
- No migration was added. V101 remains the forward-only Question Bank migration; no already-applied migration was edited.

## 2. Confirmed Phase 2 requirements

The implementation plan requires:

- Create, view, edit, archive/restore and safely preserve questions.
- Preserve ownership and version history.
- Support subject, class, topics, difficulty, tags and status/search/filter metadata.
- Support all nine question types with type-specific data and marks.
- Store answer keys, marking rules, partial-credit settings and essay rubrics.
- Support rich text, equations, media and later candidate drawing/response integration.
- Support private, branch and organization sharing with submit/review/approve/reject history.
- Enforce organization, branch and resource permissions on every operation.
- Support CSV/XLSX preview, validation, duplicate detection and explicit confirmation.
- Preserve immutable published question snapshots for later paper publication.
- Prevent permanent deletion or archiving of questions used by published papers.
- Keep teacher-owned questions portable to the school with reassignment rather than user-account ownership.
- Preserve the existing grading/report-card architecture.

## 3. Backend findings

### Core entities and schema

Relevant files:

- `school-os-api/src/main/resources/db/migration/V101__assessment_question_bank.sql`
- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/questionbank/entity/QuestionBankQuestion.java`
- `QuestionBankVersion.java`
- `QuestionBankTopic.java`
- `QuestionBankDifficulty.java`
- `QuestionBankVersionTopic.java`
- `QuestionBankVersionTopicId.java`

V101 creates the question, version, topic, difficulty, version-topic, media, import-batch and import-row structures. It also seeds all Question Bank permission codes and grants them to the documented system roles.

Key safety rules in the schema include organization-scoped IDs, immutable version columns, unique question/version numbering, approved/draft/submitted/rejected statuses, share-scope constraints, media-role constraints, import expiry/status constraints and restricted foreign keys.

### API and service

Relevant files:

- `QuestionBankController.java`
- `QuestionBankService.java`
- `QuestionBankContentValidator.java`
- `QuestionBankQuestionRepository.java`
- `QuestionBankVersionRepository.java`
- DTO classes under `modules/academic/questionbank/dto`

Backend endpoints include:

- Search/list and get question versions.
- Create question and create new question version.
- Submit, approve and reject versions.
- Archive and restore.
- Reassign ownership.
- Manage topics and difficulty labels.
- Upload question media.
- Preview and confirm CSV/XLSX imports.
- Download import templates.
- Read scoped media content.

Every protected controller operation uses permission-code `@PreAuthorize` checks, while the service also checks tenant context, organization/branch scope and resource access for academic and question resources.

The service:

- Prevents editing while an unresolved draft/submission exists.
- Creates an immutable new version for approved-question edits.
- Separates submitter, author and reviewer identities.
- Preserves the approved version if a submitted edit is rejected.
- Blocks archiving of questions referenced by a published paper snapshot.
- Keeps private owner-only drafts separate from organization/branch shared questions.
- Reassigns ownership without changing author/history identities.
- Protects answer keys and marking rules with a dedicated answer-key permission.
- Supports organization and branch sharing and organization/branch review scopes.

Potential implementation issue: `createVersion` allows a caller with `QUESTION_BANK_PUBLISH_SHARED` to directly approve a newly created version through `publishShared=true`. This may be appropriate for an administrator creating or publishing shared questions directly, but the plan requires editing an approved shared question to produce a pending approval version. This behavior needs a specific permission-policy review or test to confirm it is never used for ordinary edits.

### Question types and validation

`QuestionType` has all nine planned values. `QuestionBankContentValidator` validates:

- structured rich-text prompt objects;
- 1–300 rich-text blocks;
- paragraph, heading, equation, media and table blocks;
- unsafe LaTeX command rejection;
- single/multiple choice, true/false, short answer, essay, fill-in-the-blank, matching, ordering and numerical answer structures;
- UUID option/item references;
- fill-in-the-blank markers and answer groups;
- essay rubrics;
- numerical tolerances and units;
- maximum marks and database precision;
- negative marking bounds.

This is a strong backend data-contract implementation. Actual answer scoring remains a later attempt/marking concern and does not need to be implemented in Phase 2.

### Import and duplicate detection

CSV/XLSX preview supports 12 declared columns, 500-row limits, formula rejection, row-level errors and preview expiry. Confirmation requires an explicit decision for every valid row: `CREATE`, `CREATE_SEPARATE`, or `SKIP`.

Duplicate detection compares exact prompt hashes and Jaccard-style token similarity for approved questions with the same organization, subject, class and type. Candidates are limited to five. A visible duplicate blocks `CREATE`; it requires `CREATE_SEPARATE` or `SKIP`.

Import confirmation locks the batch and validates that every valid preview row has a decision. It never silently overwrites an existing question.

### Archiving and deletion

No permanent question deletion endpoint or service operation exists. Archive/restore operations exist and published-paper references block archive. This matches the plan's historical-record preservation requirement.

### Snapshot integration

V102 adds `assessment_paper_snapshot_questions` and the paper service copies question-version content and answer-key/marking data into publication snapshots. V105 also stores candidate attempt answers against immutable question-version IDs. This reuse foundation exists, but end-to-end snapshot persistence is outside the current backend unit evidence.

## 4. Web frontend findings

Relevant files:

- `school-os-frontend/src/features/academics/question-bank/question-bank-page.tsx`
- `question-bank-api.ts`
- `question-bank-model.ts`
- `question-bank-page.test.tsx`
- `question-bank-model.test.ts`
- `src/app/router.tsx`
- `src/app/navigation.ts`

The frontend is **PARTIAL**:

- The Question Bank route and navigation entry exist.
- It is permission-gated with `QUESTION_BANK_VIEW`.
- It lists approved/owner-visible question versions with question text, type, marks, difficulty and status.
- It supports text, type and difficulty search plus pagination.
- It does not render answer keys in the list.

It is missing all authoring and governance workflows:

- create question;
- edit question/create version;
- rich-text/equation/table/media editor;
- answer-key and marking-rule editor;
- subject/class/topic/difficulty/tag selection;
- share scope and branch selection;
- submit for review;
- review queue;
- approve/reject;
- archive/restore;
- ownership reassignment;
- CSV/XLSX template download;
- import preview and row decisions;
- topic/difficulty management;
- question detail/version-history view.

The test coverage confirms list, filters and answer-key exclusion, but it does not cover protected authoring actions or the backend workflows.

## 5. Mobile application findings

The local mobile audit found no `QUESTION_BANK` permission usage, Question Bank API client, route, model, screen or test coverage. The mobile app contains only assessment scheduling/API capabilities, not Question Bank CRUD or search.

For the initial scope, this is **MISSING** in the mobile app. Question Bank authoring is primarily a staff web workflow under the implementation plan; mobile parity is not established but may be deferred unless the approved scope explicitly requires mobile authoring. Existing mobile assessment scheduling and assessment APIs must not be disrupted.

## 6. Database and migration findings

V101 is complete for the Phase 2 core schema, and V102/V105 reuse question versions.

Verified migration structures include:

- question records and immutable versions;
- all nine question types;
- marks and JSON payload columns;
- approval/rejection and submit/review timestamps;
- private/branch/organization sharing;
- topics and custom difficulties;
- version-topic and version-media relationships;
- import batches and row decisions;
- organization and branch tenant constraints;
- restricted delete behavior.

Remaining database verification:

- a database-backed, fixture-populated HTTP visibility test;
- PostgreSQL search tests with real questions rather than random empty-ID queries;
- transaction/rollback and fixture-cleanup verification for import confirmation;
- published-paper archive protection against real snapshot rows;
- answer-key visibility with real permissions and real branch resource scope;
- V101 migration behavior from a clean/upgrade database.

The existing `QuestionBankQuestionRepositoryPostgresIntegrationTest` is opt-in and read-only. It demonstrates repository SQL execution with text columns but does not prove actual tenant visibility or data-bearing search behavior.

## 7. Security and permissions findings

The permission model is complete at the backend catalog level:

- view
- create
- update
- share
- review
- approve
- reject
- direct shared publish
- archive
- restore
- import
- topic management
- difficulty management
- answer-key view
- negative-marking configuration
- ownership reassignment

Backend operations check permission codes and organization/branch/resource scope. Answer keys are not returned unless the dedicated permission is present. Tenant mismatch checks reject cross-organization subject/class/topic access.

Remaining security verification:

- end-to-end custom-role grants and resource assignments;
- whether organization permission and branch permission combinations allow unauthorized cross-branch review;
- direct-publish/edit behavior for approved shared versions;
- media-content access for approved, draft, submitted and archived questions;
- import batch owner isolation;
- duplicate visibility not leaking cross-tenant prompts.

## 8. Integration findings

### Reuse for Phase 3

The paper builder already uses `QuestionBankService.requireApprovedVersionForAssessment` and `findApprovedVersionsForAssessment`. It can use approved versions and organization/branch/class/subject scopes. V102 snapshots immutable question data.

### Reuse for Phase 5

The same nine question types and JSON structures are present in the backend and in the Phase 5 attempt DTO/validation implementation. This is compatible at the source level, but end-to-end snapshot-to-candidate-answer persistence still needs acceptance testing.

### Existing grading

Question-level marks and marking rules are distinct from `AssessmentConfig` and `StudentScore`. No parallel gradebook was introduced. Phase 6 remains responsible for calculating/recording marks and transfer remains Phase 7.

## 9. Requirement-by-requirement status matrix

| Requirement | Status | Evidence / remaining work |
|---|---|---|
| Create questions | **COMPLETE** | Backend `create` and web authoring UI create private or review-requested shared questions. |
| Edit questions | **COMPLETE (backend/web)** | Private revisions become approved private versions; shared revisions remain drafts requiring approval. |
| View question details | **COMPLETE (backend/web)** | Backend get/versions and web detail/history modal are present. |
| Archive/restore | **COMPLETE (backend/web)** | Backend snapshot guard and web actions are present. |
| Permanent delete | **MISSING, not recommended** | No normal delete operation. Plan says used questions cannot permanently delete; archive is sufficient. |
| Duplicate question | **PARTIAL** | Import duplicate candidates and explicit create-separate decision exist; no general authoring duplicate action. |
| Ownership/reassignment | **COMPLETE (backend) / MISSING (web)** | Reassignment service/API exists; UI missing. |
| Subject/class metadata | **COMPLETE** | Tenant-scoped subject/class validation and version fields. |
| Topics/subtopics | **COMPLETE (custom model) / BLOCKED (data)** | Topic API and hierarchy fields exist; authoritative curriculum catalog unavailable. |
| Difficulty | **COMPLETE** | Easy/Medium/Hard plus organization custom labels. |
| Tags/status | **COMPLETE** | Tag JSON/text search and version status fields. |
| Search/filter | **COMPLETE (backend/web-list)** | Subject/class/type/difficulty/topic/query repository filters and web text/type/difficulty controls. |
| All nine question types | **COMPLETE** | Validator and enum cover all nine. |
| Answer structures | **COMPLETE** | Type-specific JSON validation exists. |
| Marks and answer-key storage | **COMPLETE** | Max marks, answer keys and marking rules are versioned and answer-key protected. |
| Partial-credit rules | **PARTIAL** | Boolean partial-credit and supported-type restriction exist, but exact multi-choice/matching/ordering scoring policy is not independently verified. |
| Essay rubrics/model guidance | **COMPLETE (configuration) / NEEDS VERIFICATION (workflow)** | Rubric validation and storage exist; marking UI is Phase 6. |
| Negative marking | **PARTIAL** | Stored and permission-gated in backend; school policy remains default-off. |
| Rich text, equations, media | **PARTIAL** | Rich-text JSON, LaTeX safety and asset roles exist; complete web authoring/player/secure media UX remains incomplete. |
| Drawing/handwritten working | **MISSING** | No Question Bank authoring or candidate-drawing implementation is established by this audit. |
| Version history | **COMPLETE (backend)** | Previous version, sequential version number and immutable version fields exist. |
| Published snapshot safety | **COMPLETE (source) / NEEDS VERIFICATION (database)** | Paper snapshot code exists; persisted snapshot tests need isolated DB evidence. |
| Sharing | **COMPLETE (backend)** | Private/branch/organization scope and target branch constraints exist. |
| Approval workflow | **COMPLETE (backend/web)** | Submit/approve/reject APIs and web review queue are present; direct publish is blocked on shared revisions. |
| Branch/tenant isolation | **COMPLETE (source) / NEEDS VERIFICATION (fixture data)** | Organization and branch checks exist; database-backed HTTP fixture test remains needed. |
| Import CSV/XLSX | **COMPLETE (source/web) / NEEDS DB VERIFICATION** | Templates, preview, row decisions and confirmation UI exist; real PostgreSQL acceptance is blocked by missing credentials. |
| Duplicate detection | **COMPLETE (source)** | Exact and similarity duplicate candidates with explicit review decision exist. |
| Audit history | **COMPLETE (source)** | Create/edit/share/archive/reassign/import/audit actions call `AuditService`. |
| Mobile integration | **DEFERRED** | No mobile implementation was added. The mobile gap file records the backend/web contracts and future scope. |

## 10. Missing functionality

1. Real PostgreSQL migration, fixture-backed HTTP visibility/import/archive/snapshot verification.
2. Authoritative curriculum-topic data input.
3. Mobile Question Bank workflow, if product scope later approves it.
4. Real-browser verification of the web authoring/import/review workflows. Vitest/Testing Library component coverage exists, but no Playwright or real-browser run is configured.
5. Media rendering and E2E upload/retrieval verification in a real browser against the dedicated database.

## 11. Risks and unresolved decisions

- **Curriculum catalog:** no approved predefined topic dataset exists. Do not invent one.
- **Shared edit policy:** implemented as a mandatory draft revision for approved shared masters. Direct `publishShared=true` revision requests are rejected; administrator-only direct creation remains allowed.
- **Partial marking:** implemented as explicit author-configured exact-answer award tables for multiple-choice, matching and ordering. This avoids invented formulas. The eventual attempt marker must continue to honor these exact entries.
- **Drawing:** the plan includes a later student drawing/handwritten-working tool. It is not a backend Question Bank question-type requirement and should not be invented here.
- **Media:** answer-key and question-media storage requires secure access and malware-safe upload. Reuse is strong, but browser candidate media rendering and full authoring remain unverified.
- **Mobile scope:** no current mobile Question Bank gap; product decision is needed before adding mobile authoring or read-only parity.
- **PostgreSQL:** V101 and its integration must be verified against the dedicated writable database. Unit tests alone are not completion evidence.

## 12. Recommended implementation sequence

1. Confirm the two policy decisions: shared-version direct publishing and partial-credit semantics.
2. Obtain an authoritative curriculum-topic dataset from the product/school data owner.
3. Add backend test fixtures for real branch/tenant/resource visibility and import rollback.
4. Build web question CRUD/detail/version/rich-content UI using existing APIs.
5. Add web sharing/submission/review/approval/archive/restore/reassignment UI.
6. Add web topic/difficulty/media/import UI and duplicate decisions.
7. Add database-backed PostgreSQL integration coverage and run migration/HTTP tests.
8. Update mobile only after an approved mobile scope is selected; start with read-only parity if required.

## 13. Acceptance criteria for Phase 2 completion

Phase 2 is complete only when:

- all Question Bank APIs are exercised through authenticated tenant/branch/resource-scoped tests;
- create/edit/version/submit/approve/reject/archive/restore/reassign/import flows work end-to-end;
- all nine question types validate and persist through real PostgreSQL rows;
- answer keys and marking rules are hidden from unauthorized callers;
- direct-publish and shared-edit behavior matches the agreed approval policy;
- CSV/XLSX preview and confirmation reject bad rows and never silently overwrite or leak data;
- duplicate detection is verified with real persisted fixtures;
- published-paper snapshot immutability is verified after question edits;
- web CRUD/governance/import/topic/media workflows are implemented and tested;
- mobile scope is either implemented or formally recorded as deferred with no accidental gaps;
- an approved curriculum dataset is imported or the product explicitly records it as an external unresolved data dependency;
- migration and rollback tests pass on a dedicated isolated PostgreSQL database;
- no commit, push, deployment or Azure/database change occurred.

## 13.1 Implementation and validation evidence

- Backend focused command: `.\school-os-api\gradlew.bat -p .\school-os-api test --tests '*QuestionBank*Test' --tests '*AssessmentObjectiveMarkingServiceTest' --tests '*AssessmentPaperServiceTest' --tests '*AssessmentAttemptMigrationContractTest' --console=plain`
- Actual focused backend result: 40 tests discovered, 38 passed, 0 failed, 0 errors, 2 skipped. The two skipped tests are the existing opt-in PostgreSQL repository cases.
- Frontend command: `npm run typecheck` passed.
- Frontend test command: `npm test -- --run src/features/academics/question-bank/question-bank-page.test.tsx src/features/academics/question-bank/question-bank-model.test.ts` passed: 7 tests.
- `git diff --check` passed for the implementation changes.
- PostgreSQL dedicated variables remain unavailable, so no database migration or real fixture-backed PostgreSQL lifecycle test was run.
- Mobile Question Bank functionality was not added.
- No migration was added or edited.

## 14. Audit status

**Phase 2 status: PARTIALLY COMPLETE.**

The backend, web, privacy/sharing revision policy, partial-credit configuration, paper integration and component tests are implemented. PostgreSQL fixture-backed verification, real-browser verification and authoritative curriculum data remain external or infrastructure blockers. Mobile parity remains intentionally deferred.
