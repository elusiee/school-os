# Assessment/CBT Work Review

**Status:** Further Assessment/CBT implementation is stopped. This file records existing work only. No tests, database commands, implementation, commits, pushes, or deployments were run for this report.

## Evidence files and scope

- `ASSESSMENT_CBT_FILE_INVENTORY.tsv` lists every file changed in the latest implementation commit, with Git status (`M`, `A`, or `D`).
- `ASSESSMENT_CBT_WORK_DIFF.patch` is the complete binary-safe Git diff from parent `034b2f984c2866a1b3ee964350a90b32b413c95c` to `d148fd39cf23b8c5215b66a7a16000f31ce26c9f`. It is 766,329 bytes; SHA-256: `08F62871888AAA9030BC9DB3118319F2A1FE5A90BC89DBB644C10F356443FB97`. Git's existing `.gitignore` rule `*.patch` ignores this artifact.
- The commit diff contains **137 paths: 118 modified, 14 added, and 5 deleted** (6,713 insertions and 2,417 deletions). It spans Assessment/CBT, Question Bank, Azure backup/deployment scripts, and broad mobile work; it is not an Assessment-only diff.
- The inventory and diff describe that commit only. The report and inventory are new review artifacts; they are not included in that commit diff. No tracked file was changed to produce this report.

## 1. Modified, created, and deleted files

See `ASSESSMENT_CBT_FILE_INVENTORY.tsv` for the complete 137-file list. The Assessment/CBT and Question Bank paths in that list are:

**Modified**

- `School-OS-Assessment-CBT-Implementation-Plan.md`
- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/assessment/controller/AssessmentAttemptClientController.java`
- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/assessment/dto/response/AssessmentPaperResponse.java`
- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/assessment/entity/AssessmentComputer.java`
- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/assessment/service/AssessmentAttemptService.java`
- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/assessment/service/AssessmentDeviceService.java`
- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/assessment/service/AssessmentPaperService.java`
- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/questionbank/repository/QuestionBankQuestionRepository.java`
- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/questionbank/repository/QuestionBankVersionRepository.java`
- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/questionbank/service/QuestionBankContentValidator.java`
- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/questionbank/service/QuestionBankService.java`
- `school-os-api/src/main/resources/db/migration/V104__assessment_device_identity_and_operations.sql`
- `school-os-api/src/test/java/com/empuci/school_mgt_system/modules/academic/assessment/service/AssessmentDeviceServiceTest.java`
- `school-os-api/src/test/java/com/empuci/school_mgt_system/modules/academic/questionbank/service/QuestionBankServiceTest.java`
- `school-os-frontend/src/features/academics/scheduling/assessment-detail-page.tsx`
- `school-os-frontend/src/features/academics/scheduling/assessment-device-kiosk-page.test.tsx`
- `school-os-frontend/src/features/academics/scheduling/assessment-device-kiosk-page.tsx`
- `school-os-frontend/src/lib/api/assessment-attempts.ts`

**Created**

- `school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/assessment/dto/response/AssessmentAttemptResumeResponse.java`
- `school-os-api/src/test/java/com/empuci/school_mgt_system/modules/academic/assessment/service/AssessmentAttemptResumeTest.java`
- `school-os-frontend/src/features/academics/scheduling/assessment-detail-page.test.tsx`
- `school-os-frontend/src/features/academics/scheduling/assessment-paper-builder.test.tsx`
- `school-os-frontend/src/features/academics/scheduling/assessment-paper-builder.tsx`
- `school-os-frontend/src/lib/api/assessment-papers.ts`

The remaining files, including all Azure and mobile changes and all five deletions, are enumerated in the TSV and included in the patch. No files were deleted by the report-generation step.

## 2. Complete Git diff

The complete diff is `ASSESSMENT_CBT_WORK_DIFF.patch`, generated from the exact parent/HEAD range stated above using `git diff --binary --full-index`. The matching status inventory is `ASSESSMENT_CBT_FILE_INVENTORY.tsv`. No files outside that commit range are silently omitted from those artifacts; the artifacts themselves are necessarily outside their own source diff.

## 3. Phase 3 features implemented

- Authenticated paper-authoring UI integrated into the assessment detail page.
- Draft paper configuration for manual/fixed-question, blueprint, and mixed/hybrid pool strategies.
- Section configuration for subject, optional class restriction, title, instructions, order, and time guidance.
- Pool configuration for label/order, selection count, question type, class, topic, difficulty and mark ranges, plus question/option shuffling.
- Approved Question Bank question picker for fixed pools and paper-template selection.
- Server-backed validation feedback, preview, and draft save actions, with loading/error/retry handling for supporting catalog queries.
- Paper responses now include section `classId`; without this, loading and re-saving an edited paper could discard its persisted class restriction.
- The assessment page's existing confirmation-based publish action and new-draft correction flow are reused. Browser tests cover publication confirmation and creating a correction draft; existing backend correction/snapshot tests are recorded in the implementation plan.

**Phase 3 is not complete.** Publication through saved-paper validation and persisted snapshot/correction behavior still needs verification against an isolated writable database. The paper-builder UI itself does not add a separate publication endpoint or mutate published versions.

## 4. Migrations, database changes, commits, pushes, deployments

**Yes, migrations/schema changes and database writes occurred in the prior work. They did not occur while creating this report.**

- The Assessment CBT migration series includes V101–V106. The recorded normal local `dev` startup applied V104–V106 to the local School database and validated the 106-migration history with Hibernate schema validation. The local Admin database was already at V27 and had no migration applied in that startup. Earlier migration history records V101–V103 as present; exact separate execution commands for each are not retained here.
- Separate, approved fresh validation databases were created. School V1–V99 and Admin V1–V27 were applied and validated there; this changed only those isolated databases.
- A rehearsal copy, `school_db_history_rehearsal_20261216`, was created from a dump. Its Flyway history was rewritten/remapped and four checksum fields were adjusted in guarded transactions; Flyway validation then passed. The recorded before/after checks found no application schema/data, sequence, or large-object changes in that rehearsal copy. This was still a database write to its Flyway history.
- A dedicated test role and the two isolated migration-validation databases were created. No production database was accessed or changed according to the retained reports. A later rehearsal-profile server run used read-only connections; attempted scheduler/seeder writes were rejected.
- A commit already exists: `d148fd39cf23b8c5215b66a7a16000f31ce26c9f` (`School-OS-Assessment-CBT-Implementation`), authored and committed 2026-12-22 13:50 +0100. `origin/main` points to the same commit, so it is already present on the remote. This predates the report request; no commit or push was made for this report.
- No deployment execution is recorded. The commit changes Azure deployment/backup scripts, but that is not evidence that a deployment occurred.

## 5. Existing uncommitted changes

At the start of this report request, `git status --porcelain=v2 --branch` showed a clean worktree and `main` exactly matched `origin/main`. The current committed diff includes 137 paths. No prior uncommitted change was overwritten by the report-generation step. The historical intermediate uncommitted state before the existing commit cannot be reconstructed from the current clean worktree; the report does not claim otherwise.

The only new worktree artifacts from this report are `ASSESSMENT_CBT_WORK_REPORT.md` and `ASSESSMENT_CBT_FILE_INVENTORY.tsv`; the patch artifact is ignored by the existing `*.patch` rule. No existing files were reset, discarded, or replaced.

## 6. Test and validation commands

Commands from the latest Phase 3/resume work and their recorded outcomes:

| Command | Result |
|---|---|
| `npm --prefix .\school-os-frontend run typecheck` | Passed on subsequent runs. The first run failed on `Field` receiving an unsupported `className`; that was fixed before passing. |
| `.\school-os-api\gradlew.bat -p .\school-os-api test --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentPaperServiceTest --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentAttemptResumeTest --console=plain` | Passed; Gradle reported tasks up-to-date. |
| `npm --prefix .\school-os-frontend exec vitest run src/features/academics/scheduling/assessment-device-kiosk-page.test.tsx` | Failed to resolve the `@/lib/api/errors` alias because Vitest was launched from the repository root. No tests ran. |
| `Push-Location .\school-os-frontend; npm run test -- --run src/features/academics/scheduling/assessment-device-kiosk-page.test.tsx; Pop-Location` | Passed: 4 tests. |
| `Push-Location .\school-os-frontend; npm run test -- --run src/features/academics/scheduling/assessment-paper-builder.test.tsx; Pop-Location` | First run: 2 passed, 1 assertion failed because the test expected an omitted optional `classId` to be explicit `null`; the expectation was corrected. |
| `.\school-os-api\gradlew.bat -p .\school-os-api test --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentPaperServiceTest --rerun-tasks --console=plain` | Passed after rerunning compilation and the focused test. |
| `Push-Location .\school-os-frontend; npm run test -- --run src/features/academics/scheduling/assessment-paper-builder.test.tsx src/features/academics/scheduling/assessment-device-kiosk-page.test.tsx; Pop-Location` | Passed: 7 tests. |
| `Push-Location .\school-os-frontend; npm run test -- --run src/features/academics/scheduling/assessment-detail-page.test.tsx; Pop-Location` | Passed: 2 tests. |
| `git diff --check -- School-OS-Assessment-CBT-Implementation-Plan.md school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/assessment/dto/response/AssessmentPaperResponse.java school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/assessment/service/AssessmentPaperService.java` | Passed. |
| `git diff --check` and `git diff --check HEAD^ HEAD` | Failed only on pre-existing trailing spaces in `school-os-mobile-app/MOBILE_GAP_ANALYSIS.md` lines 3–5. Those unrelated lines were not edited. |

Earlier retained validation records also report the Question Bank service regression, attempt-resume/device suites, six Phase 3 backend suites, mobile `:shared:testAndroidHostTest`, fresh Flyway validations, and safe-runtime health checks passing. Their exact shell invocations are not available in the retained command history, so they are not represented here as exact commands. The latest recorded full backend suite had 1,130 passed and 2 failed: the absent V78 migration contract and a permission-catalog parity test.

No commands were run for testing or database access while preparing this report.

## 7. Incomplete work, limitations, and risks

- **Phase 2:** No authoritative curriculum-topic dataset is present; do not invent entries. The fixed `lower(bytea)` search issue has a code regression test, but no live PostgreSQL Question Bank request was rerun.
- **Phase 3:** The isolated writable-database publication/snapshot verification remains outstanding.
- **Phase 4:** Lifecycle end-to-end coverage and hundreds-of-devices load/soak verification remain outstanding. Browser/device behavior does not establish OS-level kiosk lockdown or attestation.
- **Phase 5:** Resume and answer hydration, autosave correction, and question-type controls have been added, but incident-register integration, approved retake/reset policy, and isolated write-enabled workflow tests remain outstanding.
- **Phase 6:** Backend marking/approval foundations exist, but teacher marking UI, versioned rubrics, moderation, appeals/corrections policy, and database-backed workflow verification remain incomplete. Partial/negative-mark policy must not be invented.
- The local migration source/history provenance gap remains: reconstructed/missing V73–V95 history is unresolved. The failed full backend tests above must be resolved before claiming a clean full-suite result.
- Full diff whitespace validation flags the unrelated mobile markdown whitespace noted above. No cleanup was made.
- The complete latest commit includes changes outside Assessment/CBT. Review the attached file inventory and patch before authorizing any further work.

**No further Assessment/CBT implementation will be taken until explicit authorization is given.**
