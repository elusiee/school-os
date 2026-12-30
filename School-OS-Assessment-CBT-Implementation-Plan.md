# School OS — Assessment, Examination & CBT Implementation Plan

**Document type:** Product and technical implementation plan  
**Status:** Phases 0–1 COMPLETE; Phase 2 PARTIALLY COMPLETE (curriculum catalog data pending); Phases 3–8 PARTIALLY COMPLETE with specific UI, workflow and end-to-end verification gaps below; Phase 9 COMPLETE within the approved native-extension boundary
**Last consolidated:** 22 December 2026
**Product:** School OS  
**Repository:** `elusiee/school-os`  
**Canonical file:** `School-OS-Assessment-CBT-Implementation-Plan.md`

---

## 1. Purpose and direction

This document consolidates the decisions made across the Assessment Module Design discussions (2), (3), (4), and the continuation on 20 December 2026.

The objective is to introduce a complete Assessment, Examination and Computer-Based Testing (CBT) capability into School OS while reusing the existing academic assessment, grading, student identity, permission, communication, audit and reporting foundations.

This plan records the approved scope and current implementation evidence; it is not blanket permission to modify unrelated code, infrastructure or Git history. The user has subsequently authorized implementation work across Phases 2–9. Preserve unrelated worktree changes and keep each phase status tied to its acceptance evidence.

### 1.1 Product principles

- Reuse existing School OS functionality wherever practical; do not create a parallel grading or report-card engine.
- Keep paper-based and CBT assessments within one coherent assessment model.
- Preserve existing student records. Students do not have portal accounts.
- Make supervised, in-school CBT the initial delivery model.
- Make examination activity auditable, recoverable, permission-controlled and tenant/branch isolated.
- Keep published examination versions immutable.
- Protect candidate answers, marks, official results and historical records.
- Support large examination sittings, including 500+ candidates.
- Prefer a web CBT client initially. Windows desktop/kiosk delivery is a later enhancement.
- Defer OMR scanning and automated paper answer-sheet marking.
- Do not silently infer unconfirmed implementation details. Resolve technical choices during the required read-only repository audit and detailed design.

---

## 2. Scope

### 2.1 Initial scope

1. Assessment and examination scheduling/configuration.
2. Reusable Question Bank and question governance.
3. Manual, blueprint-generated and hybrid examination paper construction.
4. Paper and CBT delivery configuration per assessment component.
5. Examination publication, versions, sittings and candidate allocation.
6. Student ID-card scan and invigilator-supervised identity verification.
7. Temporary exam-specific candidate access without student accounts.
8. Web-based supervised CBT attempt experience.
9. Autosave, connectivity recovery and server-authoritative timing.
10. Objective auto-marking and teacher marking of subjective responses.
11. Moderation, approval and official result publication.
12. Auditable transfer of CBT marks into the existing score register as draft scores.
13. Invigilator, venue, room and computer management.
14. Examination attendance, incidents and accommodations.
15. Practice examinations and pre-examination device checks.
16. Examination analytics, reports and exports.
17. Backup, recovery, retention and tamper-resistant audit history.
18. Standard browser security controls and suspicious-activity review.

### 2.2 Explicitly deferred or excluded from initial delivery

- Remote/home CBT. Initial CBT is in-school and invigilator-supervised only.
- Native/mobile CBT client. Initial candidate client is web-based.
- Windows desktop CBT application and managed kiosk lockdown. These are future enhancements; the existing KMP architecture/platform readiness must be verified during Phase 0 before making compatibility claims.
- OMR scanning and automated marking of paper answer sheets.
- Replacing or duplicating the existing Assignments module. Assignments remain separate initially.
- Student portal accounts or permanent student passwords.
- Biometric or facial-recognition identity verification.
- A claim that an ordinary browser can make cheating impossible.
- Unrestricted fully offline examinations. Temporary connectivity interruption and recovery are in scope; full offline mode requires separate security design and approval.

---

## 3. Confirmed product decisions

#### A.1.1 Delivery model and student identity

- CBT initially takes place at school under invigilator supervision.
- Students do not have portal accounts.
- Students must present and scan their official School OS student ID card.
- The invigilator must visually compare the student with the card photo/displayed student profile and confirm identity.
- A valid card scan alone is not proof that the holder is the rightful student.
- A failed/invalid/revoked card scan or identity mismatch must not grant normal CBT access.
- A manual exception for a forgotten, damaged or revoked card may exist only for appropriately authorised staff, with a scoped permission, reason, actor, timestamp and audit record. There must be no student-ID-only bypass.
- After successful card validation and invigilator confirmation, the system issues a short-lived, single-use, exam-specific access credential.
- The credential is bound to the verified student and examination sitting and cannot be reused by another candidate.
- Keep check-in, identity verification, access authorisation and attempt initiation as distinct auditable events.
- Candidate self-service check-in is supervised: the student scans; the system validates and displays identity/exam details; the invigilator confirms; the system enables access automatically. Do not require an invigilator to manually start each candidate's attempt.
- The process must support many simultaneous candidates and 500+ candidates.

#### A.1.2 Card-scanner integration

Existing Gate functionality should be reused safely:
- Reuse the official QR token format and canonical card-token validation, active/revoked/replaced-card checks, branch scoping and student lookup.
- Reuse scanner UI/camera patterns where appropriate.
- Prefer extracting a shared internal card-token validation service if that is the cleanest way to keep Gate and Examination consistent.
- Do not invoke Gate arrival/departure, pickup or campus-presence workflows as a side effect of exam check-in.
- Preserve existing Gate semantics and behaviour.
- Preserve legacy `GATE:<studentId>` compatibility only as a backend-validated student lookup/reference with tenant, school and branch isolation and the existing Gate permissions/audit. It is not equivalent to the official secure card token and cannot authenticate a student or satisfy examination identity verification.

#### A.1.3 Paper and CBT component configuration

- Each subject assessment component (for example CA1, CA2, Exam) can independently be configured as paper-based or CBT.
- Paper components continue to use existing manual score-register entry or supported spreadsheet import.
- CBT results populate the corresponding configured component through the controlled score-transfer lifecycle.
- Multiple CBT activities may contribute to one score component when the school configures that arrangement.
- Aggregation must be explicit and visible; never silently choose or apply an aggregation rule.
- The exact supported aggregation policies and re-transfer semantics must be finalised after inspecting the existing assessment configuration and score lifecycle.

#### A.1.4 CBT result transfer

- CBT results transfer into the existing subject score register as draft/unsubmitted scores.
- Objective questions are automatically marked.
- Subjective questions must be marked before the result is complete and transferable.
- The teacher reviews the draft score and submits it through the existing `Submit Scores` workflow.
- No silent overwrite of submitted scores.
- Existing locked/submitted-state checks and correction/override processes remain authoritative.
- Transfers must be idempotent, traceable and auditable, with provenance linking the CBT result/attempt to the corresponding `StudentScore`.
- Validate organisation, branch, session, term, subject, class, student, component, maximum score and lifecycle state before transfer.

#### A.1.5 Assessment categories

- Provide standard built-in categories and allow school-defined custom categories.
- Categories are independent of delivery mode.
- Examples: CA1, CA2, Quiz, Test, Midterm, Examination, Mock, Practical, Project, Oral, Classwork and Other.
- Inspect existing `AssessmentType` and assessment configuration before finalising the category model. Avoid creating duplicate concepts if the current model already supports them.

#### A.1.6 Candidate client and future desktop

- Initial candidate CBT client is web-only and intended for school computers/browsers.
- No mobile CBT in the initial implementation.
- Existing KMP mobile app development should not be disrupted.
- A Windows desktop app may be considered in a later phase. Phase 0 must verify the actual KMP architecture and platform compatibility; do not assume current readiness.
- Dedicated kiosk/lockdown mode is a future enhancement, not a requirement for the initial standard web client.

### 3.7 Assignments and OMR

- Keep the existing Assignments module separate from the Assessment/Examination/CBT module initially.
- Any later integration must be justified and separately planned.
- Defer OMR scanning and automated paper-answer-sheet marking.
- Paper marks initially use existing manual score entry and spreadsheet import.

---

## 4. Question Bank

### 4.1 Core capabilities

Provide a reusable Question Bank. Questions can be reused in multiple assessments, with immutable snapshots in published examinations.

Organise and search questions by:
- School/organisation and permitted branch scope.
- Subject.
- Class/year group or applicable level.
- Curriculum topic(s).
- Difficulty.
- Question type.
- Tags and other useful metadata.

### 4.2 Ownership and permissions

- Teachers create and manage their own questions within their teaching scope and permissions.
- Authorised academic administrators manage the school's shared Question Bank.
- Teachers may reuse questions they are permitted to access.
- Answer keys, marking schemes and rubrics require appropriate permission controls.
- Questions belong to the school organisation, not to a teacher's portable personal account.
- If a teacher leaves, authorised academic administrators can reassign management while preserving authorship, ownership, version history and approval history.
- Different school organisations must be isolated.
- Organisation-wide sharing across branches is supported, with branch-level restrictions where required.
- Align all access with existing organisation, branch, role, permission and resource-scope rules.

### 4.3 Sharing and approval

Support both sharing paths:
1. Teachers submit selected questions for colleague sharing.
2. Authorised academic administrators review, approve or reject teacher submissions.
3. Approved questions become available in the school's shared bank.
4. Authorised administrators can also create and publish shared questions directly.

Record ownership, submitter, reviewer, approval/rejection decision, reason where applicable, timestamps and version history.

### 4.4 Versioning and publication safety

- Editing an approved shared question creates a new version that requires approval.
- The previous approved version remains available while the edit is pending.
- Rejected edits do not alter the approved version.
- Preserve version author, history, status and timestamps.
- Published examinations store immutable question and marking-rule snapshots. Later Question Bank edits must not change published papers or completed attempts.

### 4.5 Import and duplicate detection

- Support Excel and CSV templates.
- Import question content, types, marks, options, correct answers, metadata and supported media references.
- Validate and preview before saving.
- Show row-by-row validation errors.
- Allow confirmation before importing valid rows.
- Detect likely duplicates and show candidate matches for review.
- Let the user skip or import as a separate question.
- Never silently overwrite an existing question.
- Imported questions follow the same ownership, versioning, sharing and approval rules as manually created questions.

### 4.6 Topics and difficulty

- Support predefined curriculum topics and school-defined custom topics.
- Teachers select existing curriculum topics; authorised users manage custom topics.
- A question may have one or more topics.
- Topics are reusable, searchable and filterable.
- Each school controls its own curriculum/topic structures.
- Provide standard Easy, Medium and Hard difficulty levels.
- Allow difficulty to remain unassigned.
- Schools may define custom difficulty labels.
- Topic and difficulty edits must not mutate published examination snapshots.

### 4.7 Rich content and media

Question authoring must support:
- Rich text, headings and formatting.
- Mathematical notation and symbols.
- Images, diagrams, maps, charts and illustrations.
- Audio, including listening-comprehension material.
- Video questions.
- File attachments.

Plan file validation, secure access, storage limits, upload permissions, malware/content validation as appropriate, performance and compatibility with the web CBT player.

### 4.8 Equation editor and student responses

Authoring equation support includes:
- Fractions, powers, roots and logarithms.
- Greek symbols and mathematical notation.
- Matrices and structured expressions.
- Chemical formulae and scientific notation.

Student responses:
- Provide an equation editor for short-answer and structured responses.
- Essay responses support ordinary rich text.
- Preserve equation formatting through save, autosave, reopen and teacher marking.
- Teachers see the student's original response.

### 4.9 Drawing and handwritten working

Provide an optional supplementary drawing/handwritten-working tool alongside the equation editor:
- Mouse, touchscreen and stylus input.
- Diagrams, geometry, scientific illustrations and circuits.
- Erase, undo and redo.
- Persist the drawing as part of the student's answer.
- Teachers can inspect the original drawing during marking.

### 4.10 Archive and deletion

- Teachers may archive their own unused draft questions subject to permissions.
- Authorised academic administrators may archive shared questions.
- Questions used in published assessments or completed attempts cannot be permanently deleted through normal operations.
- Archived questions are hidden from normal selection but retained for historical examination records.
- Restore requires appropriate permission.
- Archiving must not affect published papers, attempts, marking or results.

### 4.11 Initial question types

All of the following are included at launch:
1. Single-choice.
2. Multiple-choice.
3. True/False.
4. Short answer.
5. Essay.
6. Fill in the blank.
7. Matching.
8. Ordering.
9. Numerical answer.

### 4.12 Marking rules

- Single-choice and True/False: full marks when correct, zero when incorrect.
- Multiple-choice: configurable partial marking.
- Matching and Ordering: partial marks for correct pairs/positions.
- Numerical answer: configurable tolerance.
- Short answer and Fill in the blank: predefined acceptable answers, with optional manual review.
- Essay: teacher marking with allocated marks and rubrics.
- Negative marking is disabled by default; an authorised examination administrator may configure it.
- Each question's maximum marks and marking rules are captured in the published examination snapshot.

### 4.13 Randomisation and question pools

- Optional question-order shuffle.
- Optional answer-option shuffle.
- Question pools can randomly select a configured number of questions from a larger bank.
- Fixed questions remain possible.
- Candidate papers must have equivalent total marks and intended examination coverage.
- Preserve each candidate's exact selected questions, order and option order so the attempt can be reconstructed.

---

## 5. Examination construction and publication

### 5.1 Paper-building methods

Support all three:
- Manual selection from the Question Bank.
- Blueprint-based automatic generation using subject, topics, difficulty, question types and marks.
- Hybrid manual and automatic selection.

Provide preview, structural validation, total-mark validation and approval before publication.

### 5.2 Sections and question selection

An examination may contain multiple sections with:
- Separate instructions.
- Time guidance.
- Marks.
- Question-selection rules.
- Compulsory questions.
- Optional choices (for example, answer 3 of 5).
- Different marks per question.
- Section-specific pools and randomisation.

Validate the examination's total marks and structure before publication.

### 5.3 Templates and printable papers

Provide reusable templates for CBT and printable paper examinations:
- School header and branding.
- Instructions.
- Subject, class, term and session.
- Duration and total marks.
- Sections and numbering.
- Candidate details.

Schools manage shared templates; teachers customise only permitted elements.

Generate professional PDF question papers and separate marking schemes/answer keys, including:
- Branding, headers, footers and page numbers.
- Equations, diagrams, images and tables.
- Candidate details and instructions.
- Restricted answer-key access.
- Version tracking so a printed paper can be matched to the approved examination version.

### 5.4 Publication immutability and changes

- A published examination version is immutable.
- Ordinary edits cannot alter a paper scheduled for candidates.
- Corrections require an authorised administrator and a recorded reason.
- Significant changes create a new examination version.
- Postponement or cancellation records the reason and notifies affected staff and parents using existing communication channels.
- Candidates already in progress must be protected from unexpected changes.
- Preserve previous versions, schedules and decisions in the audit history.

---

## 6. Sittings, candidates, venues and devices

### 6.1 Multiple sittings

One examination may have multiple sittings on different dates/times/venues:
- Each sitting has its own schedule, duration, venue, invigilators and candidates.
- Candidates cannot enter a different sitting unless authorised.
- Generate equivalent papers from the same approved blueprint.
- Protect later sittings from questions exposed in earlier sittings where necessary.
- Sittings contribute to the same examination result and configured score-component workflow.

### 6.2 Timetable conflict detection

Before publication, detect:
- A student assigned to overlapping examinations.
- A room/lab exceeding capacity.
- An invigilator assigned to overlapping examinations.
- A computer assigned to multiple candidates in the same sitting.
- Insufficient turnaround time where a venue/equipment needs preparation.
- Conflicts involving authorised accommodations.

Identify conflicts clearly. Require resolution before publication unless an authorised person explicitly overrides a permitted conflict with a recorded reason.

### 6.3 Venues and rooms

- Schools create examination venues/labs.
- Configure venue/computer capacity.
- Assign candidates to venues and optionally specific computers.
- Assign invigilators to venues.
- Prevent capacity overflow.
- Check-in confirms assigned venue/computer.
- Authorised candidate transfers require an audit record.
- Schools may operate without room/computer assignment if that is their chosen operating model.

### 6.4 Computer management

- Register school examination computers with unique device identities.
- Group devices by laboratory or venue.
- Track available, unavailable and maintenance states.
- Assign candidates to computers where required.
- Prevent conflicting active examination sessions on the same computer.
- Restrict examination access to authorised school computers.
- Authorised release/reassignment must be auditable.

The exact trust mechanism for device identity and browser enrolment must be designed after the repository/security audit. Do not treat a browser-supplied identifier alone as strong device attestation.

### 6.5 Invigilators and dashboard

Provide a live dashboard for assigned examinations and candidates:
- Check-in and identity-verification status.
- Candidate state: started, in progress, disconnected, submitted.
- Technical difficulties.
- Remaining time and submission status.
- Incident recording.
- Controlled exceptions such as late arrival and extra time.
- Filters by examination, class, room and status.
- Scale to 500+ simultaneous candidates.

### 6.6 Live Invigilator Computer Monitoring and Candidate Turnover Dashboard

The system must provide invigilators with a live dashboard showing every registered examination computer in the selected examination venue or sitting.

**Dashboard information per computer:**
- Unique computer identifier (e.g. PC001, PC002).
- Assigned venue, laboratory and seat number.
- Current candidate's name and student ID, where applicable.
- Examination and sitting currently assigned.
- Current attempt/session status.
- Last heartbeat or communication time.
- Whether the computer is available for another candidate.

**Computer statuses:**
- Available — ready for an eligible candidate.
- Reserved/Assigned — allocated to a candidate who has not started.
- In Use — a candidate currently has an active examination session.
- Submitted — Awaiting Release — the candidate has submitted, but secure computer release has not yet been confirmed.
- Disconnected — the computer has lost communication with the server.
- Unavailable/Maintenance — administratively taken out of service.
- Status Unknown — the system cannot reliably determine the computer's state.

**Candidate submission and computer release workflow:**

1. When a candidate submits an examination, the server records and locks the submission according to the existing submission rules.
2. The candidate's active session and temporary examination credential are invalidated or expired.
3. The examination client securely clears candidate-specific information and returns to its waiting/ready screen.
4. The computer reports that it has completed the release process.
5. The dashboard changes the computer to Available only after the server receives and validates the release confirmation.
6. The invigilator can direct the next eligible candidate to that computer.
7. The next candidate must complete the normal identity-verification and examination-access process before starting.

**Security and identity requirements:**

- Every registered examination computer must have a unique, authenticated device identity.
- Candidate examination sessions must be bound to the verified candidate and the correct examination/sitting. Where applicable, they must also be bound to the allocated computer.
- Temporary examination credentials must not be reusable by another candidate or on an unauthorised computer.
- The server must reject candidate, examination, sitting or device mismatches and record the event for invigilator review.
- An active examination must not silently move between computers. Recovery or reassignment requires an authorised, audited process and renewed identity verification.
- A submitted attempt must not become editable merely because the computer has been released.
- A disconnected computer must never automatically be treated as available.
- If a computer stops sending heartbeats, its status must become Disconnected or Status Unknown according to configured thresholds. An active candidate session must remain protected until its state is safely resolved.
- Device release, reassignment, disconnection, reconnection and administrative status changes must be audited.

**Operational requirements:**

- The dashboard must update automatically without requiring invigilators to refresh the page.
- It must support large examination venues and hundreds of candidates/computers.
- Invigilators must be able to filter computers by venue, status and current candidate.
- The system should support an optional waiting queue or next-candidate allocation workflow.
- The dashboard must clearly distinguish a genuinely available computer from one that has merely lost connectivity.

**Important design distinction:**

This dashboard is an operational tool for monitoring computer occupancy and managing candidate turnover. It does not replace identity verification, device authentication or server-side examination security.

---

## 7. Candidate examination experience

### 7.1 Timing and attempts

- Configure overall duration.
- Configure scheduled availability and session close.
- Automatically submit on expiry.
- Permit early submission with confirmation.
- Allow authorised late arrival within configured closing rules.
- Allow individual extra time with reason and audit.
- Server-authoritative timer.
- Reconnection, browser refresh or power loss must not reset the candidate's allowed time.

### 7.2 Navigation and answer handling

Default to free navigation:
- Autosave answers.
- Mark questions for review.
- Show answered, unanswered and flagged states in a question navigator.
- Allow answer changes until final submission.
- Final review highlights unanswered questions.
- Lock answers after submission/automatic submission.
- Offer optional sequential navigation where return to earlier questions is disallowed.

### 7.3 Connectivity interruption and recovery

- Protect answers locally immediately.
- Securely synchronise to the server whenever connectivity is available.
- Permit continued work during temporary connectivity interruption where the approved client design safely supports it.
- Show local, synced and pending-sync status.
- Automatically synchronise when connection returns.
- Keep the server authoritative for deadlines; an outage does not automatically extend time.
- Permit resumption on another authorised computer after identity re-verification.
- Prevent duplicate/conflicting submissions and answer loss.

Unrestricted fully offline examinations are not included by default. Define and test the security boundary before any full offline mode is enabled.

### 7.4 Security and anti-cheating

Initial web security controls:
- Configurable full-screen mode.
- Detect tab/window focus changes.
- Optional copy/paste/right-click restrictions.
- Question and option randomisation.
- Candidate attempt isolation.
- Invigilator monitoring of check-in, progress, connectivity and submission.
- Log suspicious activity for review; browser signals are not automatic proof of cheating.
- Authorised staff investigate and record decisions.

Be clear in product wording: a normal web browser cannot guarantee that cheating is impossible.

### 7.5 Accommodations and accessibility

Support authorised arrangements:
- Individual extra time with reason.
- Adjustable text size and high contrast.
- Keyboard-only navigation.
- Screen-reader compatibility.
- Optional simplified examination layout.
- Approved rest breaks with configurable timer treatment.

Keep accommodation details confidential. Invigilators see the arrangements necessary to supervise, not sensitive personal reasons. Audit authorisation, actor, time and changes.

### 7.6 Attempts and retakes

- Configurable attempt limit; one attempt by default.
- Technical/connectivity recovery resumes the same attempt, not a new attempt.
- Authorised examination administrator may grant a retake/reset with reason.
- Preserve all previous attempts; no silent deletion or overwrite.
- Configure the result policy before publication.

Supported multiple-attempt result policies:
- Highest score (default).
- Latest score.
- First score.
- Manually selected.

### 7.7 Practice mode and device checks

- Provide practice examinations with sample questions.
- Practice attempts cannot create official attempts or transfer marks to the score register.
- Check computer, browser, screen and network readiness before an examination.
- Allow practice with equation editor, drawing tools and navigation.
- Teachers/invigilators may organise practice sessions.

### 7.8 Browser lockdown future enhancement

- Initial delivery uses the standard web browser with the controls above.
- A managed Windows examination application or kiosk environment may later restrict other applications and system functions.
- Kiosk/desktop work is a future phase and must not interrupt current KMP mobile development.
- Do not claim standard browser mode provides operating-system-level lockdown.

---

## 8. Attendance, incidents and notifications

### 8.1 Examination attendance

Keep examination attendance separate from daily class attendance.

States include:
- Present and verified.
- Absent.
- Late.
- Excused.
- Denied entry.
- Checked in but not started.
- Left early.
- Other authorised exceptions.

Record status, timestamps, invigilator and incident/explanation as applicable.

### 8.2 Incident management

Support incidents including:
- Suspected cheating or suspicious activity.
- Identity verification issue.
- Technical/computer issue.
- Connectivity issue.
- Disruptive behaviour.
- Medical/emergency event.

Record:
- Examination, sitting and candidate where applicable.
- Time and reporter.
- Observed facts separately from allegations.
- Notes and restricted evidence attachments.
- Investigation and outcome by authorised administrators.

Do not automatically label a student guilty based on browser signals or an allegation. Keep incident records confidential and auditable.

### 8.3 Notifications

Students have no portal account. Do not design direct student in-app notifications.

- Students receive examination information through class announcements and timetable.
- These should include date, time, venue, sitting and instructions.
- Parents may receive upcoming examination information and published results where enabled.
- Teachers receive marking assignments, pending-marking and score-submission reminders.
- Invigilators receive assignments, candidate lists, room allocations and schedule changes.
- Academic administrators receive pending approvals, marking delays, incidents and publication-status notifications.
- Reuse existing School OS notification infrastructure wherever possible.

---

## 9. Marking, moderation, publication and score integration

### 9.1 Marking workflow

1. Candidate submits or the attempt auto-submits.
2. Objective questions are auto-marked.
3. Subjective responses are assigned for teacher marking.
4. Teachers mark using allocated marks and rubrics.
5. Academic review/moderation takes place.
6. Authorised approval is recorded.
7. Official results are published.

Unpublished results are visible only to authorised staff.

### 9.2 Official result visibility

Published results use existing School OS result/report-card channels and parent portal where applicable. Do not invent student accounts or student portal access.

### 9.3 Corrections and appeals

Where the school enables review requests:
- Students/parents may request a review through supported existing channels.
- Teachers may review and recommend corrections but cannot silently change approved results.
- Authorised academic administrators approve corrections/re-marking.
- Preserve original and revised marks, reason, actor and timestamp.
- Published results change only through an authorised correction process.
- Keep full revision history.
- Reuse existing result-override and audit mechanisms where appropriate.

### 9.4 Existing score register integration

The existing grading engine and report-card system remain authoritative:
- Map CBT activities to the exact configured `AssessmentConfig`.
- Create/update only eligible draft/unsubmitted `StudentScore` records.
- Teacher reviews and submits through existing workflow.
- Enforce locks, submitted-state rules, scope and validation.
- Never silently overwrite a submitted score.
- Retain attempt/result provenance and idempotency keys or equivalent safeguards.
- Explicitly design how multiple CBT activities aggregate into one component and how corrections/re-transfer behave.

---

## 10. Analytics, reports and exports

### 10.1 Analytics

Include:
- Overall examination performance.
- Performance by subject, class, section and examination.
- Individual student performance and progress.
- Question-level percentage correct, incorrect and unanswered.
- Difficulty analysis and potentially too-easy/too-difficult questions.
- Pass rates and grade distributions.
- Comparison between examination sittings.
- CBT participation, completion and absence statistics.
- Teacher marking and submission progress.

All reports respect permission codes, resource scopes, organisation and branch boundaries. Analytics complement, not replace, official grading and report cards.

### 10.2 Export formats

- Excel: detailed results, candidate lists, attendance, question analysis and performance reports.
- CSV: bulk data for external analysis.
- PDF: official summaries, individual result reports and printable reports.
- Teacher exports are limited to permitted classes and subjects.
- Administrator exports follow their permissions.
- Sensitive information, answer keys and incident records have separate export permissions and audit logging.

---

## 11. Audit, backup, recovery and retention

### 11.1 Audit trail

Maintain a tamper-resistant audit history for:
- Creation, editing, approval and publication.
- Question changes, marking rules, schedules and candidate-list changes.
- Identity verification and check-in decisions.
- Attempt starts, pauses, resumptions and submissions.
- Answer changes and suspicious-activity events.
- Marking, moderation, approval and result publication.
- Score transfers, corrections, appeals and overrides.
- Retakes, extra-time grants and administrative exceptions.

Authorised administrators can search/review records. Ordinary users cannot alter or delete them. Reuse/align with the existing School OS audit architecture after verification.

### 11.2 Backup and recovery

- Automatically save candidate answers throughout the examination.
- Keep server-side answer and submission records.
- Preserve published paper and question snapshots.
- Maintain attempt, marking, approval and result histories.
- Include examination data in normal school backup and disaster-recovery arrangements.
- Provide controlled recovery for interrupted attempts.
- Recovery must not silently overwrite submitted answers, approved marks or published results.

### 11.3 Retention and archiving

- Retain published papers, candidate attempts, submitted answers, marks and official results for the school's required retention period.
- Keep question versions and snapshots needed to reproduce historical examinations.
- Protect incident reports and audit records with stricter access controls.
- Allow authorised administrators to archive old examinations.
- Do not permanently delete records needed for official results, appeals, audits or historical reporting through ordinary operations.
- Make retention periods configurable according to school policy; do not invent a universal number of years.

---

## 12. Existing School OS foundations to reuse

The following is based on prior read-only inspection of the GitHub main snapshot and the School OS User Guide. It is not a substitute for auditing the actual local working tree.

### 12.1 Assessment scheduling and versioning

Existing backend package:
`school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/assessment/`

Relevant existing classes include:
- `AssessmentController`
- `Assessment`
- `AssessmentVersion`
- `AssessmentCandidate`
- `AssessmentCandidateService`
- `AssessmentSessionService`
- `AssessmentInvigilatorService`

Previously observed capabilities:
- Assessment organisation/branch/session/term relationships.
- Assessment type, name and date range.
- Participating class sections.
- Version numbers, draft/publication validation state, publisher and timestamps.
- Candidate links to actual `StudentProfile` records.
- Candidate inclusion from class sections and individual student selection.

Reuse this foundation where it fits. Verify current local implementation before designing changes.

### 12.2 Gate ID-card scanning

Previously inspected:
- `modules/gate/controller/StudentIdCardController.java`
- `modules/gate/service/StudentIdCardService.java`
- `POST /gate/student-cards/scan`
- Web: `src/features/gate/gate-page.tsx`
- Mobile: `GateScreen.kt`, `GateViewModel.kt`

Observed behaviour included secure token hashing/lookup, active-card checks, rejection of invalid/replaced cards, student resolution, and identity fields including photo URL. Gate arrival/departure and pickup functions are separate business actions and must not be triggered by examination check-in.

### 12.3 Grading and score lifecycle

Previously inspected `modules/grading/` included:
- `AssessmentConfig`
- `AssessmentConfigService`
- `AssessmentConfigController`
- `StudentScore`
- `StudentScoreRepository`
- `ScoreLifecycleController`
- `ScoreLifecycleService`
- `GradingService`
- `ReportCardService`

Observed model:
- Assessment components include name, weight, maximum score, sequence, lock state, term, subject, class, branch, organisation and session.
- Score entry depends on configured/locked components.
- `StudentScore` links student and assessment component and records score, recorder, timestamps and submitted state.
- Existing score lifecycle supports register reads, score entry/upsert, batch entry and submission, with scope, max-score, lock and submitted-state validation.
- Existing report cards consume this grading data.

CBT integration must feed this existing lifecycle, not replace it.

### 12.4 Permissions and scopes

The School OS User Guide says authorisation is based on permission codes, not role names; roles are bundles, and assignments carry scope/resource limits. Organisation and branch isolation are fundamental. See User Guide pages 5 and 8–10.

The implementation must:
- Add narrowly scoped permission codes only where needed.
- Follow existing permission seed/catalogue conventions.
- Respect organisation, branch, class-section, subject and resource scopes.
- Never rely on frontend hiding alone for security.
- Verify current role grants and custom-role behaviour.

### 12.5 Existing Assignments

The User Guide documents Assignments as a separate teaching workflow. Keep it separate initially.

---

## 13. Required Phase 0: local read-only repository audit

**This is the next project activity. It is read-only and does not authorise implementation.**

Before any code change, inspect the actual local repository and report:
1. Current branch, HEAD commit and working-tree status.
2. All staged, unstaged and untracked changes; preserve them.
3. Current Flyway migration chain and schema state.
4. Existing assessment scheduling/versioning/candidate/invigilator implementation.
5. Existing grading configuration, score lifecycle, report-card and result-correction paths.
6. Gate card issue/scan/revoke validation and frontend/mobile scanner patterns.
7. RBAC permission catalogue, SQL seeds, assignment scopes and audit architecture.
8. Assignments module boundaries.
9. Existing question-bank, quiz, test, examination or CBT-related code anywhere in the repository.
10. Web frontend structure and API clients.
11. KMP/mobile architecture and actual platform targets; do not assume desktop readiness.
12. File/media storage, upload validation and access controls.
13. Notifications/announcements/timetable capabilities.
14. Existing export, PDF and spreadsheet infrastructure.
15. Tests, test fixtures and integration-test conventions.
16. Docker/deployment/runtime constraints only where relevant to the eventual architecture; do not modify infrastructure.

### Examination Device Monitoring and Session Management Audit

The audit must inspect and document:

- Whether the backend already supports device registration or device identity.
- Whether examination sessions can be associated with a specific computer.
- Whether an existing heartbeat or real-time status mechanism can be reused.
- Whether WebSocket, Server-Sent Events (SSE), polling or another existing mechanism is available for live dashboard updates.
- How the backend currently detects expired, disconnected or abandoned sessions.
- How candidate-specific information is stored locally by the examination client and how it can be securely cleared after submission.
- How device release can be confirmed by the server rather than assumed.
- Whether the existing invigilator and examination dashboards can accommodate live computer occupancy.
- How concurrent sessions, duplicate logins and candidate/device mismatches are currently prevented.
- What additional backend, frontend and infrastructure work would be required.

Phase 0 must recommend an appropriate heartbeat interval, stale-device threshold, release-confirmation mechanism and recovery procedure.

Do not choose these technical values before inspecting the existing architecture.

Deliver a reuse/gap matrix, proposed domain model, permission matrix, API/UI outline, migration impact assessment, security risks, testing strategy and dependency order.

**Hard restrictions for Phase 0**
- No file modifications.
- No generated code or migrations.
- No formatting or cleanup.
- No commits, pushes, rebases, resets, stashes or branch changes.
- No deployments or runtime database changes.
- Do not discard or overwrite any user work.
- Stop at access/permission barriers and report them.
- Clearly distinguish local working-tree findings from any previously inspected GitHub snapshot.

### 13.1 Local audit completion — current working tree

**Status: COMPLETE — read-only audit.** These findings are from the local working tree and the local databases inspected read-only, not merely the GitHub snapshot in Appendix A.

#### Repository and preservation baseline

- Branch: `main`; HEAD: `b685ae9595201834c6df46116ddb40c85914eaa9`.
- Before this audit, `git status` contained 111 entries: no staged changes, 103 tracked modified/deleted paths, and 8 untracked paths. The changes are predominantly Azure deployment/backup work and broad mobile-app work. The plan file itself was untracked. Mobile assessment-scheduling files are already modified. Backend feature source and the web frontend had no existing modifications. All pre-existing work was left intact; no files were changed during the audit.
- API migration files on disk are V1–V99. Read-only `flyway_schema_history` queries found 99 successful School records (versions 1–99, ranks 1–99, no NULL checksums) and 27 successful Admin version records (1–27, no NULL checksums; installed ranks span 1–28). The database contents inspected are current local state; the earlier `backend-port-8080.log` validation failure is stale and does not describe the current history. No Flyway command or database mutation was run as part of this audit.
- The School schema contains the existing assessment, version, session, candidate, invigilator, assessment-component, score, permission, audit and asset tables. `assessment_configs` is the established score-component table; it currently has no delivery-mode or scheduled-assessment mapping columns.

#### Reuse/gap matrix

| Area | Verified local foundation | Gap / implementation boundary |
|---|---|---|
| Assessment scheduling | `Assessment`, `AssessmentVersion`, `AssessmentSession`, session/class links, candidates and invigilators. Versions are draft/published/superseded; publication and later draft creation preserve history. Validation checks dates, subject/class/venue ownership, capacity and candidate/class/venue/invigilator conflicts. | No delivery-mode configuration, question paper, CBT attempt, answer, sitting credential or result mapping exists. Sessions are subject-based and may cover multiple class sections. |
| Assessment categories and score components | `AssessmentType` already covers QUIZ, CONTINUOUS_ASSESSMENT, TEST, MID_TERM_EXAMINATION, FINAL_EXAMINATION and OTHER. `AssessmentConfig` is the component with term/session/subject/class/branch/org, weight, maximum, sequence and lock state. | Do not introduce a parallel category or gradebook. No relationship currently maps a scheduled activity/session and class section to its exact `AssessmentConfig`. |
| Score lifecycle and report cards | `ScoreLifecycleService` validates tenant/branch/class/student/subject/term, locked config, active term, maximum and submitted state. Draft scores may be updated; submitted scores are rejected. Existing report-card and result-override services remain authoritative and audit corrections. | Scores have no CBT source/provenance or idempotent transfer record. Result transfer belongs in a later phase and must preserve draft/submitted and override behavior. |
| Gate identity | Student-card scan hashes and checks the active token within org/branch, validates active enrollment, and returns student identity plus campus-presence/pickup fields. Issue/revoke is audited. | The scan controller requires Gate movement permissions and exposes Gate-specific data. Do not call it as exam check-in or trigger arrival/departure/pickup. Extract/reuse only canonical card validation in a purpose-specific exam flow; invigilator visual confirmation remains required. |
| RBAC and audit | Permission codes live in SQL catalogue/seeds; authorization is permission-code based with organization/branch and `ResourceAccess` fences. Assessment has view/create/update/delete/publish/candidate/invigilator permissions. `AuditService` records actor, org, branch, entity and request metadata. | Add narrowly scoped question, exam check-in/device, marking/moderation permissions only when needed. AuditLog is an application audit facility, not evidence of tamper-proof external retention. |
| Assignments | `modules/assignment` has separate assignment lifecycle, audience, publish, tracking and scoring APIs. | Keep assignments distinct from timed CBT attempts and examination result state. |
| Question bank / CBT | Repository-wide search found no local question bank, examination attempt engine, answer persistence, exam-only credential, or CBT module outside this plan. | New module and schema are required; candidate data must not be added to student login/account flows. |
| Web frontend | React 19, TypeScript, Vite, TanStack Router/Query, React Hook Form/Zod, and Orval-generated API endpoints. Existing assessment schedule/detail pages already manage versions, sessions, candidates, invigilators and validation. | Extend generated API contracts from backend OpenAPI conventions and reuse the authenticated design system; avoid duplicating score setup/register/report-card views. No CBT UI exists. |
| Mobile / future desktop | KMP shared module has Android and iOS targets (iOS device/simulator); current assessment and Gate screens/API patterns are present. | No JVM/Windows desktop target or mobile CBT client exists. Several mobile files, including assessment-scheduling files, have pre-existing uncommitted changes and must not be overwritten. Mobile CBT remains excluded. |
| Media and exports | Asset service derives tenant from authentication, applies size/type/content checks and virus scanning, stores private organization-prefixed assets, and serves through authorized APIs. Grading uses Apache POI for spreadsheet templates/imports; web uses `@react-pdf/renderer` for PDF output. | Local asset storage is not shared across API nodes without a shared mount or storage adapter. Question-media handling must apply safe content rendering and scoped reads; answer keys/marking schemes need stricter permissions than ordinary assets. |
| Notifications and scheduling | Existing internal/email/announcement infrastructure and timetable/schedule rules are present. | Reuse notifications for lifecycle events; do not make exam activity a Gate or daily-attendance side effect. |
| Realtime/device/session management | No assessment-computer registration, device identity, device lease/heartbeat, candidate-device binding, or server-confirmed release was found. No backend WebSocket/SSE implementation or frontend EventSource client was found. Refresh-token cleanup exists, but it is unrelated to CBT device/session expiry. | Add an exam-specific server model and APIs; use venue-scoped polling initially unless a separately justified realtime transport is approved. A disconnected device must stay occupied/unavailable until server-confirmed release or audited recovery. |
| Tests and contract tooling | Backend uses JUnit 5, Mockito and AssertJ; assessment lifecycle, validation and resource-scope tests exist. Frontend uses Vitest/Testing Library and generated Orval clients. Mobile has common Kotlin tests and a backend OpenAPI endpoint-contract check. | Add tenant/branch, concurrency, immutable-publication, credential, autosave/idempotency and gradebook-regression coverage as each phase introduces behavior. Phase 0 ran no builds or tests. |

#### Device/session design recommendation (evidence-based)

- Start with a venue-scoped REST status endpoint polled by the invigilator view every 5 seconds; there is no existing WebSocket/SSE service to extend. Candidate heartbeat every 15 seconds with a 45-second stale threshold is a reasonable initial proposal (three missed heartbeats); verify load at 500+ clients before rollout. These are recommendations, not deployed settings.
- Reuse existing assessment sessions/candidates as the authoritative roster. Add registered examination computers scoped to branch/venue and a server-side lease binding one computer to one candidate, assessment version/session and attempt. Enforce one active lease per computer and one active attempt/device per candidate with database constraints and transactional state changes.
- Keep `AVAILABLE` distinct from `DISCONNECTED`, `OCCUPIED`, `SUBMITTED_PENDING_RELEASE` and `RECOVERY_REQUIRED`. A timeout must never make a computer available. Only server-committed submission plus a release acknowledgement/clearance protocol should free a computer; invigilator recovery/reassignment requires identity re-verification, a reason and audit record.
- No current CBT client stores answer data. The existing web application persists authentication/session state, not exam answers. Do not use shared app `localStorage` for candidate answers or exam credentials. Design the candidate client with no-store response policy, idempotent server saves, minimal temporary local buffering, explicit purge after server-confirmed submission, and honest handling that a standard browser cannot prove secure erasure or prevent cheating.
- At 15-second heartbeats, 500 active devices produce roughly 34 heartbeat requests/second before dashboard polling and answer saves. Add a load test and database/pool/hosting capacity check before rollout. Local asset storage also needs a shared-volume or object-storage plan if multiple API nodes serve question media.

#### Phase 1 design input and dependency order

- Reuse `AssessmentType` as the existing activity category. Configure paper/CBT delivery against the existing `AssessmentConfig` score component, and create an explicit mapping from scheduled session + class section to the exact component. Validate organization, branch, academic session, term, subject and class relationships server-side.
- Preserve existing paper behavior by treating legacy/unconfigured components as paper delivery. Keep published session/version mappings immutable by snapshotting them with the published assessment version.
- Do not silently aggregate multiple CBT activities. Proposed safest initial policy is `SINGLE` (one activity per score component); additional activity mappings require an explicitly configured aggregation policy with defined score scaling/maximum rules. The exact policy set and rounding/scaling rules are not evidenced by current code and remain for Phase 1 review; no aggregation behavior is implemented by this audit.
- Dependency order: Phase 1 delivery/component mapping → Phase 2 question model/governance → Phase 3 versioned paper builder/publication → Phase 4 sitting/device/identity → Phase 5 attempt/answer engine → Phase 6 marking/approval → Phase 7 idempotent draft score transfer → Phase 8 reporting/operations. Phase 9 remains separate and future.
- Schema work should be forward-only in a new migration after V99; do not rewrite historical migrations or execute migrations against either main database during design/audit. No migration file was created in Phase 0.
- Phase 1 tests should cover default paper compatibility, exact component scope matching, version-copy/publication immutability and explicit aggregation configuration. Later phases add candidate credential isolation, atomic device leases, heartbeat staleness/release/recovery, answer conflict resolution and score-transfer idempotency.

**Phase 0 outcome:** local inspection is complete. No repository code, migration, configuration, or runtime data was modified during the audit. The user approved Phase 1 with legacy/unconfigured components defaulting to paper, explicit session/class-section mapping to the exact component, and `SINGLE` activity per component. Multi-activity aggregation and browser device-attestation limits remain deferred.

---

## 14. Proposed implementation phases

These are a proposed sequence, subject to refinement after Phase 0 and explicit user approval.

### Phase 0 — Read-only audit and final technical design [COMPLETE]
Complete the audit described above. No modifications.

### Phase 1 — Assessment delivery foundation and score-component mapping [COMPLETE]
Add paper/CBT delivery metadata to the existing score component and an explicit, scope-validated mapping from scheduled session/class section to that component. Preserve legacy paper behavior and published mapping snapshots. Enforce `SINGLE` activity per component; do not implement multi-activity aggregation or score transfer in this phase.

#### Phase 1 outcome [COMPLETE]

- Existing `AssessmentType` remains the category model; the delivery mode is independent of category.
- Existing score components now default to `PAPER` / `SINGLE`. A component can be changed to `CBT` through the existing assessment-config update endpoint while unlocked; locked component settings remain protected.
- Scheduled sessions accept an optional class-section-to-component map. The server verifies exact organization, branch, academic session, term, subject and class alignment, requires a locked component and its resource-scoped `ASSESSMENT_CONFIG_UPDATE` access, and returns the selected component and delivery snapshot.
- Legacy clients that omit the new map retain paper behavior. On session updates, omission preserves existing mappings; an explicitly empty map clears them. Published version mappings are not edited in place, and new drafts copy the component reference and delivery snapshot.
- `SINGLE` permits one CBT assessment activity per score component. Mapping and publication validation check for competing assessment IDs; the component row is locked during assignment/validation. Multi-activity aggregation and score transfer are not included.
- New forward-only `V100__assessment_delivery_component_mapping.sql` adds the delivery/policy fields, nullable component FK, mapping snapshots, constraints and lookup index. It was not executed; no database was accessed or changed.

#### Phase 1 implementation report

- **Files changed:** `school-os-api/src/main/resources/db/migration/V100__assessment_delivery_component_mapping.sql`; grading component enum/entity/repository/service/controller/DTO files (`AssessmentDeliveryMode`, `AssessmentAggregationPolicy`, `AssessmentConfig`, `AssessmentConfigRepository`, `AssessmentConfigService`, `GradingService`, `AssessmentConfigController`, `AssessmentConfigUpdateRequest`, `AssessmentConfigResponse`); assessment session mapping DTO/entity/repository/service files (`AssessmentSessionRequest`, `AssessmentSessionResponse`, `AssessmentSessionComponentMappingResponse`, `AssessmentSessionClass`, `AssessmentSessionClassRepository`, `AssessmentSessionService`, `AssessmentService`, `AssessmentValidationService`); focused assessment/config/migration tests (`AssessmentConfigServiceDeliveryModeTest`, `AssessmentDeliveryMigrationContractTest`, `AssessmentSessionComponentMappingTest`, and updates to `AssessmentValidationServiceTest`, `AssessmentLifecycleServiceTest`, `AssessmentResourceScopeTest`).
- **API/permissions:** The existing `PATCH /assessment-configs/{configId}` accepts `deliveryMode` and `aggregationPolicy`; existing assessment-session create/update APIs accept `assessmentConfigIdsByClassSectionId` and return `componentMappings`. No new permission code was added.
- **Validation:** `compileJava` and `compileTestJava` passed. Eight focused suites passed: 44 tests, 0 failures, 0 errors, 0 skipped. The suites cover legacy paper defaults, config lock behavior, exact component scope, one-activity enforcement, config resource authorization, old-client update preservation, draft-copy snapshots, migration contract, grading configuration/search and assessment resource-scope regressions.
- **Security/regression:** Config selection is tenant/branch/resource scoped and checked against session/class/subject/term/session context. Existing paper flows and older request shapes remain compatible. No Gate, grading lifecycle, report-card, frontend or mobile behavior was changed.
- **Not run:** No Flyway migration, app startup, database query/mutation, frontend/mobile build or full backend test suite. A whole-worktree `git diff --check` also reports pre-existing trailing whitespace in `school-os-mobile-app/MOBILE_GAP_ANALYSIS.md`; that unrelated file was not changed.
- **Deferred:** Generated frontend clients and configuration UI, custom assessment categories, question content/publication, CBT attempts, device/identity flows and result transfer remain later-phase work. `SINGLE` is the only supported aggregation policy.

### Phase 2 — Question Bank and governance [PARTIALLY COMPLETE]
Implement the backend question bank and governance requirements in Section 4: question types, rich content, metadata, permissions, sharing, approval, versioning, imports, duplicate detection and archive safety. Keep paper construction/publication (Phase 3), attempts/candidate client (Phase 5), marking and score transfer (Phases 6–7), and frontend/mobile UI out of this phase.

#### Phase 2 gap-analysis audit — 22 December 2026

The read-only Phase 2 audit is recorded in `School-OS-Phase-2-Question-Bank-Gap-Analysis.md`.

- **Backend:** V101 and the Question Bank entities, repositories, service, controller, validators, import service and permission catalogue are implemented. All nine question types, immutable version structures, private/branch/organization sharing, submission/review history, answer-key permission protection, duplicate preview, CSV/XLSX templates, topic/difficulty management and archive/restore are present in source.
- **Web:** The authenticated route and permission-gated browse/search/list page exist, but authoring, detail/version history, sharing/review, import, topic/difficulty/media and archive/restore workflows remain missing.
- **Mobile:** No Question Bank API, model, route or screen was found. Mobile scheduling remains separate and is not being modified.
- **Data:** Custom and standard topics/difficulties are supported. No approved authoritative curriculum-topic dataset is present; do not invent or seed it.
- **Verification:** Unit and service tests cover substantial backend behavior. The PostgreSQL repository test is opt-in/read-only and has no real data-bearing visibility fixtures. Database-backed HTTP/import/archive/snapshot acceptance remains open.
- **Main unresolved policy:** Confirm whether ordinary edits to approved shared questions must always enter review or whether a narrowly permissioned direct-publish edit is allowed; confirm exact partial-credit scoring semantics before Phase 6 completion.
- **Status:** Phase 2 remains **PARTIALLY COMPLETE**. The audit does not authorize implementation and no application source or migration was changed.

#### Phase 2 implementation report

- **Backend scope:** Added the forward-only `V101__assessment_question_bank.sql` migration and Question Bank API, service, repositories, entities and DTOs. V101 is now present in the school Flyway history.
- **Question lifecycle:** Supports all nine planned question types with constrained rich-text JSON, type-specific answer/marking validation, immutable content versions, branch/organization sharing, submitter/reviewer history, approval/rejection, ownership reassignment, archive/restore and permission-gated answer keys.
- **Metadata and imports:** Adds subject/class/topic/difficulty/tag metadata, duplicate previews, CSV/XLSX templates, row validation and explicit create/create-separate/skip confirmation. Import confirmation locks its tenant/user-owned batch and never overwrites existing questions.
- **Media and access:** Reuses private scanned asset storage for question media, validates media role/content type, scopes content reads to the question version's sharing target, and prevents deletion of referenced assets. Search, topic/subject/class checks and stored import cleanup are tenant/branch scoped.
- **Validation:** `compileJava` and `compileTestJava` passed. Six focused suites passed: 47 tests, 0 failures, 0 errors, 0 skipped. Coverage includes all question types, bounds, version immutability, approval/rejection, submitter history, answer-key visibility, branch isolation, import templates/duplicate confirmation, media validation, identity resource handling and asset service regressions. `git diff --check` passed for the assessment changes; only existing line-ending warnings were reported.
- **Deferred data dependency:** The API supports school-managed `CURRICULUM` topics, but the repository has no authoritative curriculum-topic dataset to seed as predefined topics. Do not invent curriculum entries; provide that catalog as a separately reviewed data input.
#### Phase 2 implementation completion pass — 22 December 2026

- **Private lifecycle:** Private question creation now creates an approved private version usable by the owner and authorized private-question readers. Private revisions create a new approved private version while preserving the previous version.
- **Shared lifecycle:** Teachers submit private or branch/organization requests through the existing draft/submission workflow. Shared masters remain approved historical versions; creating a revision creates a draft and requires approval. The backend rejects `publishShared=true` on revision creation, preventing direct replacement of an approved shared master.
- **Approval/security:** Existing controller/service permission checks remain in force. Approval/rejection, ownership, branch/tenant/resource scope and answer-key visibility are audited or access-controlled. No permanent delete endpoint was added.
- **Partial credit:** Multiple-choice, matching and ordering support explicit exact-answer award tables in `markingRules.partialCredit`. Full correct answers receive full marks, exact configured partial responses receive the configured marks, and unspecified answers receive zero. The implementation does not infer proportional or fractional formulas.
- **Web:** The Question Bank page now provides browse/search/filter, detail/version history, create/edit/revision, private/shared status, review queue, approve/reject, archive/restore, topic/difficulty management, CSV/XLSX template preview/confirmation and media upload.
- **Paper integration:** Private approved versions are eligible for paper selection by authorized owners; approved shared versions remain eligible under existing organization/branch sharing. V102 snapshots remain the only paper snapshot mechanism.
- **Validation:** Backend focused command `.\school-os-api\gradlew.bat -p .\school-os-api test --tests '*QuestionBank*Test' --tests '*AssessmentObjectiveMarkingServiceTest' --tests '*AssessmentPaperServiceTest' --tests '*AssessmentAttemptMigrationContractTest' --console=plain` — 40 tests, 38 passed, 0 failed, 0 errors, 2 skipped. The skipped cases are the existing opt-in PostgreSQL repository tests.
- **Frontend:** `npm run typecheck` passed. `npm test -- --run src/features/academics/question-bank/question-bank-page.test.tsx src/features/academics/question-bank/question-bank-model.test.ts` passed 7 tests. These are Vitest/Testing Library component tests, not real-browser end-to-end verification.
- **Database:** No new migration was required. V101 remains unchanged. Dedicated Question Bank PostgreSQL variables are unavailable, so real database migration, fixture, HTTP and rollback verification remains open and is not represented as passed.
- **Mobile:** No mobile Question Bank work was added. `MOBILE_GAP_ANALYSIS.md` records the future integration scope.
- **Status:** Phase 2 remains **PARTIALLY COMPLETE** until dedicated PostgreSQL fixture verification and real-browser acceptance evidence are available. Do not mark Phase 2 complete.
- **Runtime integration update (22 December 2026):** Normal `dev` startup validated all 106 school migrations, applied V104–V106, and initialized both school and admin Hibernate persistence units with schema validation enabled. After the `lower(bytea)` regression, search now binds a non-null, Java-normalized pattern directly to `LIKE`. Added an opt-in PostgreSQL repository integration test with two cases; both executed the Hibernate `searchVisible` query against `school_os_assessment_it_20261222` using the dedicated test role and a read-only connection. Search and combined subject/class/type/difficulty/topic/resource/branch predicates passed, and the live schema reports both search columns as PostgreSQL `text`. No rows were inserted or modified. The authenticated HTTP endpoint and data-bearing visibility assertions still need a populated isolated fixture. The curriculum topic catalog remains an external data dependency.
- **Remaining / fix method:** Obtain an authoritative, school-approved curriculum topic dataset; import it through the existing tenant-scoped topic-management path with source/version metadata and duplicate checks. Do not invent or ship curriculum entries without an approved source. Complete an authenticated HTTP request against the isolated database with test-owned fixtures, including case-insensitive difficulty and branch/resource visibility. Exact database-backed test command: set `SCHOOL_OS_QUESTION_BANK_IT_DB_URL`, `SCHOOL_OS_QUESTION_BANK_IT_DB_USERNAME`, and `SCHOOL_OS_QUESTION_BANK_IT_DB_PASSWORD` to the dedicated isolated test values, then run `.\school-os-api\gradlew.bat -p .\school-os-api test --tests '*QuestionBankQuestionRepositoryPostgresIntegrationTest' --console=plain` (passed).

### Phase 3 — Examination builder and publication [PARTIALLY COMPLETE]
Manual/blueprint/hybrid construction, sections, pools, randomisation, templates, validation, PDF papers/marking schemes and immutable publication.

#### Phase 3 implementation report — PARTIALLY COMPLETE

- **Schema/API:** Added the proposed forward-only `V102__assessment_paper_builder.sql` and backend APIs for manual, blueprint and hybrid paper configuration, validation/preview, organization paper templates, immutable publication snapshots and restricted PDF question papers/marking schemes. V102 is now present in the validated school schema.
- **Construction and snapshots:** Paper validation checks approved question scope, assessment class scope, duplicate selection, pool sizes, build mode, optional-answer mark equivalence, total marks and section timing. Publication snapshots capture question content, answer keys, media references and hashes; randomized candidate variants preserve each candidate's selected questions and option order.
- **Publication and change history:** Published paper snapshots and candidate variants are protected against update/delete. Published assessment versions require reasoned correction versions; session postponement/cancellation records append-only history, validates the revised schedule, and queues notifications to affected invigilators and parents.
- **PDF output:** Added private/no-store PDF responses, safe escaped rich content, tables, media, candidate/sitting details and readable choice/matching/ordering keys. `LatexEquationRenderer` is now wired into PDF generation and renders equation blocks to bounded PNG images; the old note that equations are emitted as escaped source is stale. Keep the PDF regression test covering equation blocks.
- **Validation:** Six focused assessment suites pass, covering builder mark validation, PDF answer-key separation/rendering, resource-scope regressions, session component mapping, schedule validation/cancellation conflicts and correction-version lifecycle. `build -x test` passes. Scoped whitespace checks pass; only existing LF/CRLF warnings were reported.
- **Runtime integration update:** V102 was validated as part of the 106-migration school history, and Hibernate validated the current schema at startup.
- **Implementation update:** Added the authenticated assessment paper builder to the assessment detail page. It supports fixed-question and blueprint pools, section/class selection, template application, topic/difficulty filters, server validation feedback, preview, and saving drafts through the existing APIs. Supporting-data failures are surfaced with retry controls. Paper section responses now include `classId`; without it, re-saving an edited paper would have silently removed its class restriction. Published versions remain view-only; the existing assessment page's publish and new-draft correction flows are reused.
- **Focused browser validation:** Paper-builder tests cover fixed-question selection/save, preserving a saved class restriction, and server validation errors. Assessment-detail browser tests cover confirmed publication and creating a correction draft from a published version. The candidate kiosk, paper-builder and assessment-detail suites pass (9 tests); frontend TypeScript check passes. Focused `AssessmentPaperServiceTest` passes after a clean rerun; existing backend correction-version and snapshot immutability tests remain in the focused assessment suite.
- **Remaining / fix method:** Verify publication through the saved-paper validation path using an isolated writable database, then confirm the persisted published snapshot remains unchanged after a correction version is created. Keep Phase 3 PARTIALLY COMPLETE until this database-backed gate passes.

#### Phase 3 implementation pass — 22 December 2026

- Added a Phase 3 gap-analysis document at `School-OS-Phase-3-Assessment-Builder-Gap-Analysis.md`.
- Corrected correction-draft paper copy to preserve `navigationMode` from the source paper config along with attempt limits, duration, instructions and total marks.
- Corrected fixed-pool resolution so private/branch/tenant unauthorized question selections become paper validation issues rather than an access exception leak.
- Reused V102 snapshot and candidate-variant structures. No new snapshot mechanism or migration was introduced.
- Backend focused paper/lifecycle tests pass. Frontend paper-builder/detail component tests pass and frontend typecheck passes.
- Database-backed publication/snapshot, real-browser publication and persisted media verification remain blocked by unavailable dedicated PostgreSQL variables and no real-browser runner.
- Phase 3 remains **PARTIALLY COMPLETE**. Phase 4 and Phase 5 were not started.

### Phase 4 - Sittings, venues, devices and identity check-in [PARTIALLY COMPLETE]
Candidate/sitting allocations, conflict checks, Gate token-validation reuse, supervised check-in, invigilator dashboard, computer management and temporary access credentials.

#### Phase 4 implementation report — PARTIALLY COMPLETE (backend/API/UI slices delivered; scale verification open)

- **Existing foundation:** An assessment session already represents a scheduled sitting and owns its candidates, venue and invigilators. Existing validation checks student/invigilator/venue overlaps and venue capacity; paper publication already produces candidate-specific variants.
- **Supervised identity check-in:** Added a check-in endpoint for a published, scheduled session. It requires the caller to have assessment invigilator permission and be assigned to that exact session, verifies an active student ID-card token within the assessment tenant and branch without recording Gate arrival/departure, and accepts only included candidates allocated to that session. Resource-scoped session visibility is enforced.
- **Persistence and repeat protection:** New forward-only `V103__assessment_candidate_check_in.sql` records the checking invigilator, active card version and timestamp without storing the raw card token. Candidate row locking and a unique candidate key prevent duplicate check-ins; database triggers make recorded check-ins immutable. The check-in is also written to the existing audit log. V103 has not been applied.
- **Deliberately not issued:** Check-in does not mint a temporary CBT credential or authorize an exam attempt. Device identity/attestation and credential binding are not established yet; issuing a transferable bearer token before that boundary exists would be unsafe.
- **Implementation update:** Subsequent work added school-timezone-aware check-in windows and candidate check-in listings; computer registration/enrollment, authenticated device credentials, candidate/device leases, heartbeats, recovery and release/reassignment endpoints; and authenticated device/operations/kiosk pages. V103–V104 are present in the validated school schema. The old remaining-work sentence above is therefore stale for these implemented capabilities.
- **Dashboard update:** Sitting computer status now batch-loads the latest attempt state for candidates leased to that sitting and displays it alongside lease/device state. `SUBMITTED_PENDING_RELEASE` remains unavailable; submission alone does not release a computer. The attempt lookup is limited to candidate IDs from leases in the selected sitting.
- **Focused regression validation:** `.\school-os-api\gradlew.bat -p .\school-os-api test --tests '*AssessmentDeviceServiceTest' --tests '*AssessmentOperationsServiceTest' --console=plain` passed; `npm test -- src/features/academics/scheduling/assessment-devices-page.test.tsx` passed (1 test); `npm test -- src/features/academics/scheduling/assessment-operations-page.test.tsx` passed (2 tests); `npm run typecheck` passed. The browser tests and typecheck were run from `school-os-frontend`; `git diff --check` passed.
- **Validation:** `AssessmentCandidateCheckIn*`, all assessment service tests, `StudentIdCardServiceTest` and `StudentIdCardControllerAuthorizationTest` pass. Backend `build -x test` and scoped `git diff --check` pass. No migration or database mutation, frontend/mobile change, push or deployment was performed.

#### Backend runtime verification — 21 December 2026

- The backend was started at `http://127.0.0.1:8080` using the `rehearsal,test` profiles. `/actuator/health`, `/actuator/health/liveness` and `/actuator/health/readiness` each returned HTTP 200 / `UP`. It was stopped before Phase 5 began; port 8080 is now closed.
- Both datasources target the isolated School and Admin validation databases, with Hikari read-only connections and PostgreSQL JDBC `default_transaction_read_only=on` connection options. Flyway is disabled; Hibernate uses `ddl-auto=none`. Neither main database was accessed. The rehearsal-copy attempt was rejected before connecting because the test role has no `CONNECT` privilege; no grants were changed.
- Sentry and the announcement, CMS publishing, subscription-expiry and tenant-deletion workers are disabled. SMTP is constrained to `127.0.0.1:1`; no external mail delivery is configured.
- The career reminder scheduler attempted one `SELECT FOR UPDATE`, and the one-time legal seeder attempted an insert. PostgreSQL rejected both in read-only transactions; no write succeeded. These warnings remain visible in the startup log. Application startup does not establish that write endpoints work; they are intentionally blocked by read-only connections.
- Startup log: `C:\Users\Alonsome\.copilot\session-state\019cff1d-5d95-4d92-ba07-01ed830965e7\files\backend-port-8080-cbt-phase4-safe.log`.

- **Remaining / fix method:** Run end-to-end tests for candidate assignment → credential issuance → redemption → attempt → submission → release, including stale heartbeat, disconnect, failed recovery and audited reassignment. Add a load/soak profile for venues with hundreds of devices; availability must remain false until a persisted release or authorized recovery. Standard-browser device attestation and OS lockdown remain explicit platform limitations, not guarantees to claim.

#### Phase 4 implementation pass — 22 December 2026

- Added `School-OS-Phase-4-Assessment-Sittings-Gap-Analysis.md`.
- Reused the existing session/candidate/invigilator/venue/device/check-in implementations and V103/V104 migrations.
- Added candidate eligibility hardening: individual candidates must be active, non-archived, in the assessment academic session and in a class section assigned to the selected sitting.
- Changed invigilator validation so publication requires at least one assigned invigilator; multiple chief invigilators remain invalid.
- Added class-section academic-session validation and candidate session/class/submission scope validation.
- Changed manual card-exception entry to require `ASSESSMENT_MANAGE_INVIGILATORS` and retained the existing invigilator-assignment check in the service.
- Added explicit card check-in visual confirmation in the API and web operations workflow. The backend rejects `visualConfirmed=false` and audit records `visualConfirmed=true`.
- Existing device inventory, heartbeat, lease, recovery and secure-release workflows remain intact and are no longer part of an alternate implementation.
- Validation: the focused Phase 4 backend suite passed 43 tests; frontend operations/detail tests passed 4 tests; frontend typecheck and `git diff --check` passed.
- No migration was added or edited. V103/V104 remain unchanged.
- Phase 4 remains **PARTIALLY COMPLETE** until writable-database lifecycle fixtures, real-browser operations/check-in, secure-release browser verification and load evidence are available.
- Phase 5 was not started.

#### Live Computer Occupancy and Candidate Turnover

Implement the live invigilator computer-monitoring dashboard, including:

- Real-time registered-computer status.
- Current candidate and active examination visibility.
- Candidate submission and secure computer-release workflow.
- Automatic availability updates after verified release.
- Next-candidate allocation support.
- Heartbeat and disconnected-device handling.
- Candidate/device/session binding and mismatch alerts.
- Audited device reassignment and recovery.
- Secure clearing of candidate-specific information between examination sessions.

This functionality must integrate with the existing examination attempt, identity verification, invigilator and audit workflows rather than introduce a separate examination-session system.

### Phase 5 - Web CBT attempt engine [IN PROGRESS — PARTIALLY COMPLETE; PERSISTENCE AND END-TO-END GAPS OPEN]
Candidate exam experience, timing, autosave, navigation, equations/drawing, connectivity recovery, security events and attempt lifecycle.

#### Phase 4–Phase 5 integration readiness assessment — 22 December 2026

- The integration assessment is recorded in `School-OS-Phase-4-5-Integration-Readiness-Assessment.md`.
- Phase 4 and Phase 5 share the same candidate, sitting, computer, lease, attempt and candidate-paper identities.
- Source integration is substantial: check-in precedes assignment/credential issuance; start/resume/save/submit require exact lease/candidate/device/sitting binding; submission creates a result and moves the lease to submitted pending release; secure release moves the lease to released.
- **Readiness verdict: NOT READY for a complete lifecycle completion claim.**
 - **Remediation status: SOURCE REMEDIATION COMPLETE / ACCEPTANCE NOT READY.**
- Genuine implementation gaps found: answer synchronization must reject versions ahead of the server version; start/resume must independently revalidate active/published/scheduled session state; secure release must not become Available until candidate-specific browser cleanup is acknowledged or otherwise gated.
- Existing reset, answer immutability, device lease uniqueness and duplicate submission protections remain source-connected but require real PostgreSQL verification.
- Existing focused backend selectors: 87 discovered, 65 passed, 22 skipped, 0 failed, 0 errors. The 22 skips are the two PostgreSQL suites.
- Existing focused frontend CBT/operations tests: 15 passed.

- **Current slice — PARTIALLY COMPLETE:** Added forward-only `V105__assessment_attempt_answers_and_results.sql` plus attempt, answer, event and result entities/repositories. Candidate-device-bound start, answer sync, security-event, deadline and submission endpoints are implemented; the kiosk UI starts/reconnects an attempt, shows the server deadline, navigates the published candidate paper and autosaves supported objective answers.
- **Server-authoritative timing:** Attempt deadlines are calculated from the published candidate paper duration. The browser clock remains display-only and expired answers/submissions are rejected or auto-submitted by the server.
- **Idempotency and immutability:** Answer sync uses monotonic `syncVersion` conflict handling. Attempt and answer rows are tenant/branch scoped, active-attempt uniqueness is enforced, and submission triggers prevent later answer mutation.
- **Security boundary:** Candidate/device/sitting mismatches remain protected by the Phase 4 candidate credential and device lease boundary. The public attempt routes require both candidate and registered-device cookies and tenant resolution.
- **Validation update:** Backend Phase 5/6 attempt, migration-contract, objective-marking, check-in and device suites pass; frontend typecheck and CBT clock/kiosk tests pass. V105 is now applied and Hibernate validates its schema. Database startup does not prove answer/attempt writes, reconnect behavior or full candidate workflows.
- **Earlier remaining gaps:** Protected reconnect, paper navigation policy, short-lived answer buffering, reviewable technical events, incident-register linkage, answer validation and the staff reset UI were addressed in the continuation below. PostgreSQL persistence, real-browser lifecycle and load-test evidence remain open; the summary below supersedes this earlier gap list.

#### Configurable attempt and retake policy — IMPLEMENTED SLICE; PHASE 5 REMAINS INCOMPLETE

- **Policy location/default:** `assessment_paper_configs.max_attempts` is an assessment-version paper setting, published into the immutable paper snapshot and copied into each candidate paper variant. V107 and legacy snapshots default to one total attempt. No replacement maximum is imposed; additional attempts require a staff reset and remain subject to the published total-attempt limit.
- **Server enforcement/concurrency:** `AssessmentAttemptService.start` enforces the candidate-paper snapshot policy, locks the included candidate row before start/reset, locks any active attempt, and verifies that an existing attempt belongs to the same tenant, branch, candidate, sitting and device lease. The database retains one-active-attempt uniqueness and now enforces only `attempt_number > 0`.
- **Reset authorization/audit:** `POST /assessment-results/{attemptId}/reset` requires the dedicated `ASSESSMENT_ATTEMPT_RESET` permission and a non-empty reason (maximum 500 characters). V107 seeds the permission for the built-in School Owner, School Administrator and Principal roles. Reset rechecks active tenant/branch and candidate visibility, requires a submitted attempt with a matching session/candidate lease and confirmed secure device release, blocks approved/published/corrected results and consumed attempt limits, records actor/time/reason, changes only the original attempt status/metadata, appends an attempt event and audit record, and preserves answers, prior events and result rows. Start/reset and result-state mutations use row locks to serialize competing operations.
- **Answer immutability correction:** Added forward-only `V108__protect_reset_attempt_answers.sql`. It uses `CREATE OR REPLACE FUNCTION` to add `RESET` to the existing guard's protected statuses while retaining `SUBMITTED`, `AUTO_SUBMITTED`, `ABANDONED`, the existing exception, and the existing trigger attachment. V105 and V107 were not modified.
- **Persisted reset lifecycle:** Added `AssessmentAttemptResetLifecyclePostgresIntegrationTest`, which creates and cleans up persisted assessment/version/published snapshot, candidate and variant, registered computer/lease, submitted attempt, answers, attempt events, result, and staff actor/permission records. It exercises permission and reason rejection; unreleased lease rejection; approved/published/corrected result protection; authorized reset and actor/time/reason/audit persistence; unchanged answer/event/result history; no premature computer availability; next-attempt numbering and candidate/device binding; default-one and configured-higher limits; exhausted-limit rejection; tenant/branch isolation; concurrent reset/start; and reset failure rollback/safe state. The test invokes the real reset controller/service and repositories against PostgreSQL; assessment/device boundary collaborators are mocked. No fixture rows remain after cleanup.
- **Persistence bug fixed:** `AssessmentAttemptService` had manually populated IDs on new entities annotated with Hibernate `@UuidGenerator`. Spring Data consequently treated those new entities as existing and attempted merges, causing optimistic-lock failures in real persistence. New attempts, answers, events, results and result marks now leave IDs unset for Hibernate to generate on persist. The persisted reset/start test now exercises that behavior successfully.
- **Exact focused backend regression command:** `.\school-os-api\gradlew.bat -p .\school-os-api test --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentAttemptPolicyTest --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentAttemptPolicyPostgresIntegrationTest --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentAttemptResumeTest --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentAttemptMigrationContractTest --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentAttemptResetLifecyclePostgresIntegrationTest --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentPaperServiceTest --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentDeviceServiceTest --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentOperationsServiceTest --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentCandidateCheckInServiceTest --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentSessionComponentMappingTest --tests com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentValidationServiceTest --tests com.empuci.school_mgt_system.modules.academic.assessment.controller.AssessmentDeviceClientControllerTest --tests com.empuci.school_mgt_system.modules.academic.assessment.controller.AssessmentAttemptResetAuthorizationTest --console=plain` — 89 tests passed, 0 failures, 0 errors, 0 skipped. Both PostgreSQL integration suites were enabled only with the verified isolated-database URL and dedicated test-role environment variables.
- **Isolated PostgreSQL evidence:** Integration tests verified PostgreSQL 18.6 at loopback, database `school_os_assessment_it_20261222`, and non-superuser role `school_os_flyway_test`; the database is at V108. Tests verify V108's function remains bound to the existing trigger; updates and deletes are rejected for `RESET` and all previously protected statuses; inserts/updates remain possible for `IN_PROGRESS`; and a status transition to `RESET` leaves answer JSON unchanged. Lifecycle records verify historical answers, events and result rows survive an authorized reset. Final read-only verification confirmed V108, zero test organizations/attempts/events/reset audit records, and the answer-immutability trigger enabled. No main, staging or production database was used.
- **Frontend validation:** `npm run typecheck` passed; `npm test -- src/lib/permissions/codes.test.ts src/features/academics/scheduling/assessment-paper-builder.test.tsx` passed (11 tests).
- **Remaining acceptance gaps:** No staff reset UI/API workflow exists in the web app, so there is no browser-level staff reset test; do not invent one solely for coverage. Existing web test infrastructure is available for a future UI workflow. Other Phase 5 items (complete answer-type coverage, navigation policy, local buffering, security-event policy, technical-incident integration and any remaining reconnect UI) remain open. Do not mark Phase 5 complete.

#### Phase 5 continuation — completion pass evidence [PARTIALLY COMPLETE]

This continuation adds the remaining implementation slice but does **not** close Phase 5. V105–V108 and their existing reset/retake behavior were left intact.

- **V109 migration:** Added `V109__complete_web_cbt_attempt_lifecycle.sql` for an explicit paper `navigation_mode` (default `FREE`, with `SEQUENTIAL` supported), persisted attempt question position, an index for expired in-progress deadlines, and technical-incident links to devices and source attempt events. This migration has only been checked by source-level migration-contract tests; it has **not** been applied or validated against PostgreSQL in this continuation.
- **Reconnect and timing:** Added server-backed attempt resume data, including saved answers and versions, question position, navigation mode, attempt limits and server-time/deadline values. Same-lease authorization is checked on candidate operations; answer retries are idempotent when they match the immediately persisted version, and stale/conflicting updates are rejected. Added a deadline worker that processes expired attempts in batches of 100; the server remains authoritative for deadline enforcement.
- **Short-lived answer buffer:** Added a 15-minute, 1 MiB maximum `sessionStorage` buffer bound to attempt, candidate, sitting, kiosk and deadline. It contains answer drafts only, not tokens or exam credentials; buffered drafts are reconciled with the server and removed only after a matching server confirmation. Buffer data is purged on submission, release, invalid/expired context and candidate sign-in changes. `sessionStorage` is not encrypted and is accessible to same-origin script; it does not protect against XSS or a compromised browser. It is scoped to the current tab session, not a secure vault.
- **Answer types:** Candidate save validation and focused tests cover all nine configured types: single choice, multiple choice, true/false, short answer, essay, fill-in-the-blank, matching, ordering and numerical. Tests cover tampered IDs/fields, text/serialized-size limits, invalid blank/numerical values, retry idempotency and stale versions. Manual-review responses remain persistable; this does not add Phase 6 marking behavior.
- **Navigation, events and incidents:** Paper configuration and immutable candidate snapshots carry the navigation mode; server navigation and answer writes enforce sequential mode. Candidate event inputs are allowlisted; server event records are scoped to the attempt and include server-side context. Technical disruptions are linked to the existing incident register without automatic misconduct, marking, deadline or attempt penalties. Staff operations expose scoped attempt/event records.
- **Staff reset UI:** Added the permission-gated reset workflow to assessment operations, showing candidate/sitting/paper/attempt/limit/release state, requiring a 10–500 character reason and calling the existing reset endpoint. Vitest/Testing Library coverage verifies the permission gate and reason-confirmed request. This is component-level jsdom coverage, not a real browser run.
- **Backend regression command:** `.\school-os-api\gradlew.bat -p .\school-os-api test --tests '*AssessmentAttemptAnswerValidationTest' --tests '*AssessmentAttemptDeadlineSchedulerTest' --tests '*AssessmentAttemptPolicyTest' --tests '*AssessmentAttemptPolicyPostgresIntegrationTest' --tests '*AssessmentAttemptResumeTest' --tests '*AssessmentAttemptMigrationContractTest' --tests '*AssessmentAttemptResetLifecyclePostgresIntegrationTest' --tests '*AssessmentPaperServiceTest' --tests '*AssessmentDeviceServiceTest' --tests '*AssessmentOperationsServiceTest' --tests '*AssessmentCandidateCheckInServiceTest' --tests '*AssessmentSessionComponentMappingTest' --tests '*AssessmentValidationServiceTest' --tests '*AssessmentDeviceClientControllerTest' --tests '*AssessmentAttemptResetAuthorizationTest' --console=plain` — 99 tests discovered, 77 passed, 22 skipped, 0 failures and 0 errors. The 22 skips are all 11 cases in each of `AssessmentAttemptPolicyPostgresIntegrationTest` and `AssessmentAttemptResetLifecyclePostgresIntegrationTest`.
- **Isolated PostgreSQL boundary:** `SCHOOL_OS_ATTEMPT_POLICY_IT_DB_URL`, `SCHOOL_OS_ATTEMPT_POLICY_IT_DB_USERNAME` and `SCHOOL_OS_ATTEMPT_POLICY_IT_DB_PASSWORD` were unset. Both PostgreSQL suites therefore skipped before connecting; no database identity was available to verify, and no database was accessed or written during this continuation. The prior V108 integration evidence above is not evidence that V109 works. V109 migration, persisted answer/reconnect/event/incident behavior, and persisted rollback still require execution against the specifically named isolated assessment test database with its non-superuser test role.
- **Frontend evidence:** From `school-os-frontend`, `npm run typecheck` passed. `npm test -- --run src/features/academics/cbt/attempt-answer-buffer.test.ts src/features/academics/cbt/attempt-clock.test.ts src/features/academics/scheduling/assessment-device-kiosk-page.test.tsx src/features/academics/scheduling/assessment-operations-page.test.tsx` passed: 15 tests across 4 files. These are Vitest/Testing Library jsdom tests. No Playwright or other real-browser runner is configured; real browser coverage remains open, including all nine input interactions, actual network interruption/refresh, browser storage failure, and browser-level submission/release.
- **Formatting and limits:** `git diff --check` passed. No practical load test was run; support for 500+ concurrent candidates is not established by these unit/component tests. The configured 15-second kiosk heartbeat and batch-100 deadline worker are implementation settings, not load-test evidence.
- **Remaining acceptance work:** Run V109 Flyway migration and Hibernate validation against the isolated non-superuser PostgreSQL test DB; add/run persisted tests for answer-type writes, resume/reconnect, idempotency, events/incidents, rollback and candidate/tenant/branch/device isolation; complete the browser-level candidate lifecycle (or retain the browser gap if no approved infrastructure is available); validate all nine candidate input flows and safe rendering in browser; and perform a safe realistic load test or record it as outstanding. **Phase 5 remains PARTIALLY COMPLETE.**

#### Phase 4–5 critical lifecycle remediation — 23 December 2026

- **Answer synchronization:** `AssessmentAttemptService.saveAnswer` is server-authoritative. `syncVersion` is the client's base server version; exact payload retries are idempotent, future and stale conflicting bases are rejected, and a payload change at the current server version is accepted as the next sequential update. Attempt and answer row locks serialize competing writes. Reconnect/retry behavior remains component-tested only.
- **Session eligibility:** `start` and active-attempt `resume` now recheck the lease session is scheduled, the published assessment version is published and active, and the candidate remains included.
- **Secure release:** Added forward-only `V110__secure_assessment_device_cleanup_release.sql`. Submitted pending release leases now receive hashed cleanup nonce, required/completion timestamps and expiry fields. The kiosk two-step protocol prepares cleanup, clears its candidate/application state and calls the nonce-confirmation endpoint; server confirmation rejects missing candidate cookies, wrong attempt/lease/device/nonce, expired nonce and unrelated concurrent state. Successful confirmation and an equal repeated confirmation remain Available; failed confirmation leaves the lease unavailable.
- **Browser limitation:** The web app cannot prove OS/browser-profile or forensic erasure. V110 verifies application-managed candidate-cookie absence and application cleanup acknowledgement only. Managed-kiosk/native/browser-policy guarantees remain a separate future capability.
- **Test evidence:** The forced remediation backend rerun passed 49 tests, 49 passed, 0 skipped. Focused frontend remediation passed 11 tests across 3 files; frontend typecheck passed. `git diff --check` passed.
- **PostgreSQL:** V110 migration source was added and tested by migration-contract source coverage, but it was not applied or executed against an isolated PostgreSQL database because credentials are unavailable. PostgreSQL suites continue to skip and are not acceptance evidence.
- **Readiness:** The three confirmed integration defects are source-remediated. Phase 5 remains PARTIALLY COMPLETE until persisted and real-browser acceptance evidence is available.

#### V109 PostgreSQL verification pass — BLOCKED BY UNSUPPLIED ISOLATED DATABASE CREDENTIALS

The latest pushed baseline is `dbaffa8b91c67fa8133bbd62b89d71607cce46ff`. The worktree is clean at that commit.

- **Safety stop:** This pass did not connect to or migrate any PostgreSQL database. The required process environment variables `SCHOOL_OS_ATTEMPT_POLICY_IT_DB_URL`, `SCHOOL_OS_ATTEMPT_POLICY_IT_DB_USERNAME`, and `SCHOOL_OS_ATTEMPT_POLICY_IT_DB_PASSWORD` are unavailable.
- **Database identity:** Not verified. No database name, server address, role name, superuser status or Flyway version can be claimed.
- **Password handling:** No password was requested, printed or logged.
- **Migration state:** V109 application, Flyway version-before/after, rerun startup behaviour, Hibernate schema validation and catalog-level V109 constraint/index checks remain unexecuted.
- **Persisted verification:** Existing-policy/reset lifecycle PostgreSQL suites and the V109-specific persisted scenarios remain not executed. A successful local suite that skips these classes is not acceptance evidence.
- **Existing test guard:** `AssessmentAttemptPolicyPostgresIntegrationTest` and `AssessmentAttemptResetLifecyclePostgresIntegrationTest` require the exact loopback URL pattern `jdbc:postgresql://127.0.0.1:5432/school_os_assessment_it_YYYYMMDD` and role `school_os_flyway_test`, and independently reject superusers.
- **Required unblocker:** Supply all three dedicated assessment integration environment variables through the test process. Do not substitute `school_db`, `school_admin_db`, staging, production or any shared/development database.
- **Status:** V109 PostgreSQL verification remains **NOT VERIFIED / BLOCKED**. Phase 5 remains **PARTIALLY COMPLETE**; do not mark the PostgreSQL verification slice or all of Phase 5 complete from this pass.

### Phase 6 — Marking, moderation and result approval [IN PROGRESS — API FOUNDATION; UX AND POLICY GAPS OPEN]
Objective marking, subjective marking, rubrics, moderation, approval, appeals and corrections.

#### Phase 6 implementation pass — 23 December 2026

- Added `V111__assessment_result_marking_governance.sql` for separate marking, moderation, approval, publication and correction permissions plus mark-history and correction-history tables.
- Added marking workspace, manual mark, submit-for-moderation, moderation return, approval, publication and correction APIs.
- Manual mark changes append immutable mark history while preserving current mark state.
- Approved/published/corrected correction operations append correction history and preserve previous status/totals.
- Publication is idempotent for an already PUBLISHED result.
- Assessment operations UI now exposes a permission-gated marking workspace and result lifecycle actions.
- Existing objective marking and snapshot answer keys are reused.
- Existing `StudentScore` and `CbtScoreTransferService` remain unchanged; no Phase 7 transfer implementation was added.
- Focused Phase 6 backend tests passed 30 tests; assessment operations frontend tests passed 4 tests; frontend typecheck and `git diff --check` passed.
- V111 was not applied and no isolated PostgreSQL, real-browser marking/moderation or concurrency verification was executed.
- Targeted append-only remediation added forward-only `V114__assessment_append_only_history_protection.sql`. It protects mark history, correction history and CBT reconciliation history with PostgreSQL `BEFORE UPDATE OR DELETE` triggers. No V111–V114 migration was edited or applied.
- Phase 6 remains **PARTIALLY COMPLETE**.

- **Current slice — PARTIALLY COMPLETE:** Added attempt-linked result and per-question mark persistence. Submission creates a result, auto-marks single-choice, true/false, numerical-tolerance and exact short-answer responses, and sends essays plus unsupported unresolved types to manual review. Manual-mark, approval and publication backend operations have since been added; no full approved-result workflow has been verified against persisted database rows. Numerical answers require exact configured units; unit conversion is not inferred.
- **Validation:** `AssessmentObjectiveMarkingServiceTest` and the Phase 5/6 backend suites pass. Migration contracts verify V105 result/mark structures and submitted-answer immutability.
- **Remaining / fix method:** Build the teacher marking/review UI; add versioned rubrics and explicit moderation state transitions; define and implement appeals and correction history without mutating published results; obtain approved scoring rules for partial credit and negative marks (negative marking stays off by default until configured). Add end-to-end tests that submit, mark, moderate, approve, publish, appeal/correct and verify audit history.

### Phase 7 — Score-register transfer [PARTIALLY COMPLETE — IMPLEMENTATION COMPLETE / END-TO-END WRITE UNVERIFIED]
Idempotent draft transfer to existing `StudentScore` and teacher submission workflow.

- **Implemented:** Added forward-only `V106__assessment_cbt_score_transfer_and_operations.sql`, result approval/publish operations, manual-mark review, and an authenticated staff transfer endpoint.
- **Transfer safety:** Transfer requires an approved or published official result, exact session/class CBT+`SINGLE` component mapping, locked component state, and an eligible student. Practice attempts are rejected.
- **Idempotency/provenance:** `StudentScore` carries attempt/result/transfer-key provenance. A transfer key is unique, repeated transfer returns the existing score, submitted existing scores are rejected, and unrelated existing drafts are not overwritten.
- **Validation update:** Backend transfer, migration-contract, attempt, check-in and objective-marking suites pass; frontend typecheck and CBT kiosk/clock tests pass. V106 is now applied and Hibernate validates the schema. No end-to-end transfer has yet been executed against an approved result and persisted `StudentScore`.
- **Remaining / fix method:** Add a transaction-backed integration test on an isolated writable test database for approved-result transfer, practice rejection, repeated idempotency key, submitted-score rejection and preservation of unrelated drafts. Verify provenance and score-register visibility after commit.

#### Phase 7 implementation pass — 23 December 2026

- Added forward-only `V112__assessment_cbt_transfer_reconciliation.sql` with `ASSESSMENT_CBT_RECONCILE` permission and append-only reconciliation history.
- Attempt/result transfer operations now use the attempt row pessimistic lock and StudentScore lookup uses a pessimistic write lock.
- Added exact organization/branch/academic-session/term/subject/class mapping validation before gradebook transfer.
- Existing transfer plus CORRECTED result is treated as reconciliation-required instead of an implicit overwrite.
- Reconciliation updates only a draft/unsubmitted StudentScore, preserves submitted-score protection, records before/after values and creates an audit record.
- Added transfer status and reconciliation endpoints plus assessment-operations UI status/reconcile controls.
- First-transfer inserts now flush within the transaction and known PostgreSQL uniqueness violations are converted into a controlled concurrent-transfer conflict. The existing `uq_student_assessment` constraint is preserved and unrelated constraint violations are not misclassified.
- Focused CbtScoreTransfer tests passed 5 tests; migration contract test passed; frontend typecheck and diff check passed.
- No V112 migration or PostgreSQL lifecycle verification was executed. Isolated successful/idempotent/concurrent/submitted/reconciliation tests and report-card compatibility remain outstanding.
- Phase 7 remains **PARTIALLY COMPLETE**. Phase 8 was not started.

### Phase 8 — Web experiences, reporting and operations [PARTIALLY COMPLETE — LIVE DATABASE/BROWSER VERIFICATION OPEN]
Teacher/admin/invigilator/student-facing browser experiences, practice mode, analytics, exports, notifications, audit and recovery operations.

- **Implemented:** Added `/academics/assessment-operations`, live sitting summaries, question-level analytics, attendance/incident records, incident resolution and CSV export. The existing authenticated examination-device and kiosk flows remain available.
- **Security:** Operations endpoints require staff assessment permissions; incident candidate/attempt identifiers are validated against the resolved session and tenant/branch. Evidence remains separate and facts remain distinct from allegations.
- **Notifications/audit:** Incident and incident-resolution actions now use the existing internal notification model with tenant-scoped idempotency keys and permission recipients. Result, transfer and marking boundaries remain audited. Live parent/teacher email fan-out remains dependent on the existing notification delivery configuration.
- **Validation update:** Backend practice, operations, migration and CSV contracts pass, plus frontend typecheck and the 6-test kiosk practice suite pass. Practice attempts are excluded from official attempt operations, analytics and score transfer, and are blocked from official marking/result workflows. Live analytics, CSV output and incident persistence remain open until an isolated writable PostgreSQL/browser environment is available.
- **Remaining / fix method:** Complete isolated writable-database and browser verification for attendance, incidents, analytics, CSV download and notification delivery. Preserve the existing practice boundary and dedicated notification idempotency contracts.

#### Planning addendum — candidate access, identity verification and device release — 24 December 2026

**Status: INVESTIGATION AND PLAN UPDATE ONLY.** This addendum reflects the current local working tree, including pre-existing uncommitted changes. It authorizes no source, schema, data or runtime changes. A staff mobile ID-card scan is an invigilator workflow; it does not add a mobile CBT candidate client or change the Phase 9 boundary.

##### A. Short candidate access code

**Current implementation evidence**

- `AssessmentDeviceService.issueCandidateCode` issues a one-time credential only for a checked-in candidate's lease in `RESERVED`, or an expired `CREDENTIAL_ISSUED` lease. It binds the stored hash and expiry to the lease, session, candidate and assigned computer; the code expires after five minutes.
- The source does not currently generate a 32-character candidate code. It calls the shared `newSecret()` helper, which generates 32 random bytes with `SecureRandom` and Base64URL-encodes them without padding: **43 characters**. That helper is also used for device tokens, candidate tokens, enrollment credentials and cleanup nonces, so it must not be shortened or repurposed.
- Candidate codes are currently stored as a plain SHA-256 digest in `assessment_device_leases.access_code_hash`. Redemption requires the registered-device cookie, checks the active lease and checked-in candidate, and atomically clears the one-time code fields while setting `CREDENTIAL_REDEEMED`. The backend then issues a separate 32-byte candidate token. The device and candidate tokens remain the authentication credentials; the candidate token is delivered in the existing Secure, HttpOnly, SameSite=None cookie with the shared tenant-scoped public API path. The re-scope endpoint validates both existing tokens and preserves that cookie contract.
- `AssessmentComputer` already stores `failed_credential_attempts` (bounded to 0–5) and `credential_blocked_until`. The service blocks after five failed redemptions for five minutes and resets the counter after successful redemption. The code itself also expires after five minutes. This is a database-backed per-computer limit, not a separate IP or global rate limiter.

**Proposed design**

- Generate exactly six characters with `SecureRandom` and an unbiased selection method. Support either six digits (including leading zeroes) or uppercase alphanumeric using `23456789ABCDEFGHJKLMNPQRSTUVWXYZ` (32 symbols; excludes O/0 and I/1). Recommend the 32-symbol alphabet as the default because it has materially more search space than six digits; keep numeric-only as an explicit issuance policy rather than silently mixing formats. Confirm whether that policy is school-configurable or deployment-wide before implementation.
- Keep the candidate code a short-lived, single-use *redemption code*, never an API/session credential. Continue requiring the registered device token to redeem it; after redemption issue the existing strong candidate token and preserve all current cookie attributes, scope and sitting-end expiry.
- Replace plain SHA-256 for the low-entropy code with HMAC-SHA-256 using a dedicated required server secret, not the database, the JWT key or a per-request random salt. Keep the existing 64-character digest column and constant-time comparison. Do not fall back to unkeyed hashing if the key is missing. Continue using the current strong-token hash path for device/candidate tokens and cleanup nonces.
- Enforce uniqueness among simultaneously valid issued codes. A collision on another kiosk could otherwise redeem the wrong lease, especially in numeric-only mode. Generate under a cross-instance database transaction lock, check for the same HMAC digest on another unexpired `CREDENTIAL_ISSUED` lease, and regenerate on collision. Add concurrent issuance coverage. A schema-backed registry/index is an alternative only if the transaction-lock approach cannot provide this guarantee; the local migration inventory currently ends at V116, so any required schema addition would be a new forward-only V117, not an edit to V104.
- Retain the five-failure/five-minute per-device block and verify it remains atomic across application instances. Add issuance/redeem throttling or abuse telemetry only through existing infrastructure; never log codes, tokens or hashes. Return generic invalid/expired responses.
- For rollout compatibility, new issuance must always produce six characters. If unredeemed 43-character codes already exist, allow their existing SHA-256 validation only until their recorded five-minute expiry; do not invalidate or reissue them silently. Remove that legacy branch after the compatibility window.

**API, schema and tests**

- Keep the existing credential-issue and `/public/assessment-device-client/redeem` routes; change the response/request contract to six characters, validate the two supported formats, and normalize only safe input differences (for example lowercase-to-uppercase and surrounding whitespace). Do not expose the code in logs or audit details; retain `Cache-Control: no-store` on the one-time response.
- Keep the existing check-in write route `POST /api/v1/assessments/{assessmentId}/sessions/{sessionId}/check-ins`; its confirmation request must carry the card token and `visualConfirmed=true`, and re-run all preview eligibility checks before persisting.
- A six-character format and HMAC digest fit the existing `VARCHAR(64)`/hash/expiry/redeemed fields, so no schema change is otherwise required. Database-backed collision coordination is required if multiple API instances can issue simultaneously.
- Test exact length/alphabet, numeric leading zeroes, uniform generation properties, collision retry under concurrent issuance, correct lease/device/session binding, replay and expiry rejection, wrong-device rejection, the five-failure lock, no code/token/hash leakage, legacy-code cutover, and unchanged strong cookie/token security attributes. Also prove that a six-character code alone cannot authenticate resume, answer or submission endpoints.

##### B. Candidate identification and check-in verification

**Current implementation evidence and remaining verification**

- `AssessmentCandidateCheckInService` verifies an active ID-card token using `StudentIdCardService.verifyActiveCardToken`, checks tenant/branch, active enrollment and candidate inclusion in the selected session, enforces the check-in window and assigned invigilator, then stores an immutable check-in with card version, actor and timestamp. Card check-in requires `visualConfirmed=true`; manual exception check-in requires an allocated candidate and a reason.
- The current local `AssessmentDevicesPage` accepts a manually entered card token, calls a sitting-scoped identity-preview endpoint, displays the returned candidate/student and assessment details (including a session-authorized photo when available), and offers explicit confirmation or rejection. The preview is read-only; confirming sends the card token and visual-confirmation assertion to the existing check-in operation, which revalidates it. The page has not yet been connected to a browser camera or a reusable HID scanner input.
- The backend exposes session-scoped preview, photo and rejection routes protected by assigned-invigilator or assessment-invigilator authorization. Preview/photo responses are `no-store`; the service reuses canonical active-card validation and records identity preview/rejection/check-in audit events. The confirmation path does not invoke Gate movement or pickup operations.
- The KMP assessment scheduling/check-in screen already uses `SchoolOSQrScanner`; its view model normalizes the card QR, calls the assessment preview endpoint, obtains the candidate photo through the sitting-scoped API and presents reject/confirm actions. Android CameraX/ML Kit and iOS AVFoundation actuals currently decode QR only. Gate remains a separate caller with its own movement workflow.
- Do not broaden the general student-photo permission as a shortcut for invigilators; preserve the sitting-bound photo route and its authorization.
- Computer assignment still requires the candidate to be checked in, and the web picker lists checked-in candidates. A seat/device may therefore be absent from the pre-check-in preview. Candidate code issuance remains blocked until check-in.
- Implementation evidence above comes from the current local working tree, which contains pre-existing uncommitted source changes. Live browser/database end-to-end verification remains separate from source-level presence and must not be inferred from this plan update.

**Implemented web/backend flow (local working-tree evidence)**

1. `POST /api/v1/assessments/{assessmentId}/sessions/{sessionId}/check-ins/identity-preview` accepts the card token in the request body and returns a read-only, no-store projection. The service reuses active-card validation and checks the assigned session, tenant/branch, candidate inclusion, enrollment and check-in eligibility. It does not create check-in state, issue candidate access or trigger Gate attendance.
2. The authenticated web panel shows the preview from actual records, including student/card details, sitting details and any available device assignment. It offers explicit confirmation and rejection. The photo endpoint is sitting-authorized and no-store.
3. Check-in confirmation revalidates the card and candidate/session on the server and requires `visualConfirmed=true`. Rejection does not grant access; manual exception check-in remains separately permission-gated, reasoned and audited.
4. Do not expose unrelated student data, card-token contents, candidate credentials or raw payloads in URLs, logs, analytics or persistent browser storage. Keep the existing tenant/branch and assigned-session boundaries.
5. Keep the current truthful “not assigned” state when there is no device lease. Any change to allow pre-check-in device reservation requires a separate explicit decision; do not relax check-in-before-code-issuance.

No persistent identity-challenge table is needed for the current read-only preview and revalidated confirmation design. Existing check-in persistence and audit fields remain authoritative.

**Remaining scanner integration gap:** The assessment web page currently requires manual token entry; the camera loop is Gate-local and no web HID adapter exists. A shared client-side scanner adapter may replace the manual entry while leaving the assessment preview and confirmation contract unchanged. Do not use admission-number-only entry as a bypass; the existing manual exception remains permission-gated, reasoned and audited.

**Mobile QR integration:** KMP already has `SchoolOSQrScanner` with Android CameraX/ML Kit and iOS AVFoundation actuals, and the assessment staff flow already uses it with its own preview/confirmation APIs. `GateViewModel.onQrDetected` separately normalizes the `SCHOOL-OS-ID:` prefix and sends the token through `GateApi.scanCard`; Gate may then record arrival/departure or enter pickup handling. Keep those workflows separate. Send the assessment token only to its sitting-scoped endpoint; never call Gate arrival/departure/pickup methods from assessment check-in. The card token remains distinct from the candidate access code and device/candidate authentication cookies.

**Tests and acceptance**

- Preview returns only the included candidate for the assigned tenant/branch/session; rejects invalid, revoked, replaced, wrong-branch cards, non-candidates, excluded candidates, inactive/archived students and closed/unpublished sessions without writing check-in state.
- Verify photo-present/photo-absent behavior and denial of unrelated student-photo access. Assert no Gate arrival/departure/pickup side effects.
- UI shows the requested safe fields, requires explicit confirmation, cancels/rejects without check-in, revalidates on confirmation, and does not issue access before check-in. Test manual exception permission/reason and preassignment policy if approved.
- Mobile Android/iOS scanner sends the QR token directly to the assessment-specific endpoint, shows the same preview/confirmation, and never invokes Gate movement APIs. Preserve camera permission, duplicate-scan suppression and error/retry behavior.

##### C. Administrative device-release interface

**Current implementation evidence and gap**

- The existing session-status API already returns device name/code, venue/seat, live and operational status, lease ID/status, candidate name/admission ID, assessment name, attempt status and last heartbeat. `attemptStatus == null` is currently ambiguous; expose an explicit attempt-exists value and derive the attempt by the exact `device_lease_id` for release eligibility.
- The web devices page already lists these status fields and offers assignment, credential issuance, device-status changes and a recovery/reassignment workflow. It has no ordinary release-only action.
- Candidate-side release after a submitted attempt is a two-step server-confirmed cleanup protocol (`prepareSecureRelease` / `confirmSecureRelease`). It validates the submitted attempt, device, cleanup nonce and absence of the candidate cookie before marking the lease `RELEASED`.
- `recoverAssignment` is not a release-only substitute: it requires the candidate's active ID card, a replacement computer and a reason; the first active-attempt call moves the lease to `RECOVERY_REQUIRED` and invalidates the candidate token, and a later call releases the old lease and assigns a replacement. Attempts retain their original `device_lease_id`, and resume requires that same lease. Do not expose this two-step reassignment as a routine release button or use it to release an active attempt.

**Proposed interface and service boundary**

- Reuse the session-status endpoint for a release review card showing device name/code, venue/seat, candidate name/admission ID, assessment type/name, academic session/term, sitting, lease state, explicit attempt existence/status and last heartbeat/connectivity. Do not show codes, hashes, tokens or answers.
- Add an explicit **Release assignment** action with a confirmation dialog and mandatory 1–500 character reason. Show backend-returned eligibility/rejection text and refresh status only after the transaction succeeds.
- Add `POST /api/v1/assessments/{assessmentId}/sessions/{sessionId}/device-leases/{leaseId}/release` with a mandatory reason. The backend service must lock the exact lease and attempt, validate active tenant/branch/session and candidate/computer relationship, check the exact lease's attempt history, and recheck authorization; mismatched path relationships fail closed. Reuse existing lease transitions, device events and `AuditService`; do not delete or rewrite attempt, answer, event, result or mark records. Return a conflict with an explicit eligibility reason (for example HTTP 409) when release is not safe.
- Reuse current `ASSESSMENT_MANAGE_VENUES` plus `ASSESSMENT_MANAGE_INVIGILATORS` authorization for destructive administrative release unless implementation review proves a narrower existing permission is preferable. `AuthorizationService` grants `SCHOOL_OWNER` school permissions only inside that owner's organization; retain that behavior and add own-tenant success plus foreign-tenant denial tests.
- Safe eligibility must be server-owned: a truly unused `RESERVED` or `CREDENTIAL_ISSUED` lease with no attempt can be released with a reason and its issued code invalidated. For `CREDENTIAL_REDEEMED` with no attempt, invalidate the server credential and require the kiosk cleanup acknowledgement before reporting the computer available; if disconnected, keep it unavailable/`RECOVERY_REQUIRED` for documented in-person recovery. Do not equate heartbeat timeout with release.
- Reject ordinary release for an `IN_USE`/`IN_PROGRESS` attempt. `SUBMITTED_PENDING_RELEASE` must use the existing nonce-based secure cleanup. Completed attempts or any other attempt-bearing lease must remain distinguishable and preserve their original lease/history; exceptional recovery requires a separate, audited decision and a recovery implementation that preserves or explicitly reconciles the attempt-to-lease relationship. If that relationship cannot be preserved safely, keep the computer unavailable and escalate rather than reassigning.
- Persist actor, candidate, device, session, timestamp and mandatory reason in the existing lease release metadata plus immutable device event and audit record. Never mark the UI available optimistically; display the committed backend state.

No separate release table is needed if the existing lease fields/events can represent the chosen transitions. A new migration is justified only if a distinct cleanup-pending state or additional durable audit/eligibility fields are required. Before coding, confirm that status constraints and the current secure-release nonce fields can represent this safely; do not alter historical migrations.

**Release tests and acceptance**

- Allowed: unused reservation/code-issued lease, correct reason, exact tenant/branch and actor; active code/token invalidation; release event/audit identity and timestamp.
- Rejected: missing reason, wrong tenant/branch/session/candidate/device, active attempt, attempt associated with a different lease, completed/pending-submission state through the ordinary action, stale/concurrent release, or unavailable kiosk without cleanup acknowledgement.
- Verify `SCHOOL_OWNER` can release within their own organization, ordinary staff require the approved permission combination, and cross-tenant requests fail closed.
- Compare attempt, answer, event, result and mark rows before/after each release/recovery case; prove no destructive changes and no availability before cleanup confirmation.
- Browser acceptance covers review, confirmation/cancel, mandatory reason, clear rejection text and status refresh. PostgreSQL integration tests cover row locking, competing release/start, rollback and immutable records.

##### D. Separate tracked defect — Chioma's redeemed lease with no attempt

This defect is independent of the three UX improvements above and must remain a separate remediation/acceptance item.

- The sanitized local logs show candidate-code redemption HTTP 200, subsequent re-scope HTTP 204, and `GET /public/assessment-attempts/resume` HTTP 404. The resume service authenticates first, then throws “No active examination attempt to resume” when it finds neither an `IN_PROGRESS` attempt nor a latest `SUBMITTED`/`AUTO_SUBMITTED` attempt.
- The read-only local `school_db` query found Chioma's lease in `CREDENTIAL_REDEEMED`, with the code redeemed, and no attempt row, answer rows or result row for that candidate/session/lease. The lease's sitting in that local record was 17:00–20:30 Lagos; it is not the separate 15:05–15:30 sitting previously discussed.
- Logs also contain an official-start HTTP 200, followed by another start HTTP 401. The sanitized access log does not identify candidate/lease, so the 200 cannot be conclusively attributed to Chioma. Do not claim that an attempt was created or lost; the authoritative queried DB state has no attempt for her.
- Kiosk state `activeCandidate`, `attempt` and `freshStartPending` is in React memory and is lost on reload/remount. Heartbeat maps `CREDENTIAL_REDEEMED` and `IN_USE` to the same UI status `IN_USE`; when in-memory candidate/attempt state is absent, the frontend therefore enables resume even when start never created an attempt. A retry then repeats resume and returns the same 404.

**Proposed correction, not authorization to implement:** distinguish `CREDENTIAL_REDEEMED` from `IN_USE` with an existing attempt. A redeemed lease with no attempt must continue through the existing idempotent start path for the original session/lease after revalidating its existing cookies; an in-progress attempt on the same lease must resume. Never require a second access code, create a duplicate attempt, alter the original deadline, or delete answers/results. Start/resume must keep exact lease binding and existing attempt-limit, session-eligibility and practice/official-mode checks. Confirm the intended practice-versus-official mode explicitly; the observed request was to the official-start route despite the assessment's “Practice” display name. Replace endless “Retry restore” behavior for a no-attempt lease with a clear, actionable start-required/invigilator message. Keep this remediation separate from access-code length, identity-panel and administrative-release work.

##### E. Recommended implementation order and phase gates

1. **Resolve and test the Chioma state-machine defect first as a separate slice.** Confirm the request-to-lease correlation in an isolated writable database; cover redeemed/no-attempt, successful same-lease start, reload, active-attempt resume, duplicate start, 401 re-scope, deadline preservation and both practice/official modes.
2. **Implement short codes** with keyed digest, six-character format validation, collision protection, bounded failure/issuance behavior and legacy-code expiry handling. Preserve strong cookie authentication.
3. **Implement check-in preview and confirmation** using the existing card-validation and check-in services; decide pre-check-in device reservation before changing the current assignment gate.
4. **Add mobile staff QR integration** against the approved assessment-specific preview/confirmation API; do not reuse Gate movement side effects.
5. **Add the release-only administrative service and interface** after exact-lease attempt eligibility and cleanup/recovery transitions are covered by database tests.
6. **Complete isolated PostgreSQL, browser and mobile tests**, including concurrency and 500+ device load verification where applicable. Keep Phase 4 and Phase 8 PARTIALLY COMPLETE until their persistence/browser/scale gates pass.

No new candidate, device or student identity model should be introduced. Reuse `AssessmentDeviceLease`, `AssessmentCandidateCheckIn`, `AssessmentCandidate`, `AssessmentSession`, `StudentProfile`, `AssessmentAttempt`, `AssessmentAttemptAnswer`, `AssessmentAttemptResult`, the existing device-event/audit services, Gate's canonical card-token verification, current permission evaluation and existing KMP scanner. No application source, schema, database or runtime state was changed in this planning pass.

### Phase 9 — Mobile or desktop extensions [COMPLETE — APPROVED SCOPE BOUNDARY]
No mobile CBT or Windows desktop CBT is part of the initial product scope. Phase 9 is complete as a compatibility, build and boundary decision: continue the existing Android/iOS applications and keep Windows desktop managed-kiosk delivery as a separately approved future project.

- **Verified project graph:** `gradlew projects --console=plain` succeeded and confirmed only `:androidApp` and `:shared`.
- **Verified endpoint contract:** `:shared:checkEndpointContract` passed with 354 mobile endpoint-access rules matching the backend OpenAPI contract.
- **Verified Android shared source:** `:shared:compileAndroidMain` and `:shared:testAndroidHostTest` passed.
- **Verified scope:** `shared` targets Android plus iOS arm64/simulator only. There is no `jvm()` target, `jvmMain` source set or desktop application module.
- **Compatibility boundary:** The shared module has platform-specific HTTP, secure storage, camera/QR, photo, print/PDF, WebView, system UI, localization and offline-storage hooks with no Windows/JVM implementations.
- **Decision:** Do not claim ordinary Android/iOS or standard browser delivery provides Windows desktop kiosk lockdown. Desktop delivery requires a separate Compose Desktop/JVM prototype, secure Windows credential-store design, platform actual implementations and managed-kiosk security review.
- **Preserved work:** Existing Android/iOS mobile changes and unrelated worktree edits were not reverted or incorporated into the Assessment CBT commit.

### Future enhancement — OMR
Separate future project for scanning and automated marking of paper answer sheets.

Every implementation phase must end with:
- Files changed.
- Migrations/schema changes.
- APIs and permission changes.
- Tests run and actual results.
- Security implications.
- Regression results.
- Open issues and deferred decisions.

Do not proceed to the next implementation phase without explicit approval.

---


## 15. Required test matrix (aligned to confirmed scope)

At minimum:

### Assessment and question integrity

-   tenant and branch isolation;
-   class-section and subject resource scope;
-   draft, validation, publication and immutable version snapshots;
-   question edit after publication;
-   answer-key exclusion from candidate responses;
-   category independent from delivery mode;
-   paper-based assessments operate without CBT setup.

### Candidate and Gate integration

-   valid card and eligible candidate;
-   valid card but not a candidate;
-   invalid, revoked, replaced or wrong-branch card;
-   archived or inactive student;
-   duplicate check-in;
-   manual exception permission and audit;
-   invigilator cannot check in candidates outside assigned scope;
-   exam scan does not create Gate arrival/departure events or alter
    pickup records.

### Accountless access and attempts

-   student ID alone is rejected;
-   one candidate's credential cannot access another candidate or
    another assessment;
-   expired/revoked credential rejected;
-   brute-force rate limiting;
-   no student user account/session is created;
-   supervised check-in required before access/attempt start; check-in, identity verification, access authorisation and attempt initiation recorded as distinct auditable events;
-   short-lived single-use exam-specific credential bound to verified student+sitting; no student account/session created;
-   attempt limit, server-authoritative timer, deadline, late-arrival rules and concurrent start enforced;
-   autosave idempotency, reconnect, recovery, duplicate-submission prevention and conflict-safe sync;
-   answer and attempt data isolated to one candidate; supports 500+ simultaneous candidates (load/performance verified before rollout).

### Marking and gradebook

-   objective marking correctness;
-   partial marks and manual marking;
-   moderation and approval scope;
-   no score transfer before required marking/approval is complete;
-   exact mapped subject/config/term/class/session/branch validation;
-   score maximum and explicit aggregation/scaling rules (no silent aggregation);
-   duplicate transfer prevented (idempotent) with attempt/result-to-score provenance;
-   draft/unsubmitted score populated in existing score register; teacher submits via existing workflow;
-   submitted/locked score is never silently overwritten; corrections follow authorised override flow;
-   existing grading weights and report cards remain correct.

### Question bank, construction and scheduling

-   question import validation, row-level errors and duplicate detection (no silent overwrite);
-   question versioning/approval: edit approved shared question creates new pending version; old approved version remains;
-   published-exam snapshot immutability after question-bank edits;
-   manual/blueprint/hybrid paper construction, section rules, totals and compulsory/optional validation;
-   randomisation/pools preserve per-candidate selected questions and option order for reconstruction;
-   multiple sittings, venue/computer capacity, and timetable conflict detection/authorised override with reason.

### Candidate experience, operations and audit

-   server-authoritative timer, late arrival/extra time and accommodation handling;
-   autosave idempotency, reconnect/recovery and conflict-safe sync (no silent overwrite of submitted answers);
-   no unrestricted full-offline mode unless separately designed/approved;
-   exam attendance states separate from daily attendance; incident records (facts vs allegations) and audit trail;
-   sensitive exports/answer keys/incident records permission-scoped and audit logged;
-   backup/recovery retains published papers, attempts, answers, marks and approvals without silent overwrite.

### Regression

-   existing paper assessment scheduling;
-   candidate and invigilator management;
-   existing Gate arrival/departure and pickup workflows;
-   existing student card issue/revoke/scan/reprint;
-   existing manual subject score entry and submission;
-   report-card generation;
-   frontend and existing mobile build/tests (no mobile CBT in initial scope; do not disrupt KMP mobile work).

------------------------------------------------------------------------

## 16. API and integration areas to investigate (Phase 0 input)

Do not settle final endpoint names until the local code audit and API
conventions are reviewed.

Likely API groups:

1.  Existing `/assessments` --- extend schedule/version/session
    configuration with delivery metadata and mapping.
2.  Question bank --- author, search, version, preview and publish
    questions.
3.  Assessment builder --- select/snapshot questions, validate and
    publish CBT content.
4.  Exam check-in --- validate card, verify candidate eligibility,
    confirm identity, record attendance, manual exception and roster.
5.  Candidate access --- issue/revoke/validate session-specific
    credentials and create restricted attempt session.
6.  Attempts --- start, fetch own attempt, save answers, resume, submit
    and retrieve permitted status.
7.  Marking --- queues, mark responses, rubric, moderation, approval and
    release.
8.  Result transfer --- internal service/event or protected operation to
    transfer approved CBT result to existing grading records.
9.  Existing `/grading/scores` --- keep current register/list/submit
    semantics; add only necessary integration support.

All student-facing endpoints must use a narrowly scoped attempt
credential and return only the current candidate's permitted data.

------------------------------------------------------------------------

Additional API/integration areas confirmed by the consolidated scope (verify names against local conventions):
- question-bank import/preview/duplicate-detection and topic/difficulty/media management;
- blueprint/paper-template/PDF generation and marking-scheme export (restricted);
- sitting/venue/computer allocation and conflict-check endpoints/services;
- exam check-in (card validation + identity confirmation + manual exception) and supervised credential issue/redeem/revoke;
- attempt autosave/sync/recovery with idempotency and conflict handling;
- incident/accommodation/attendance recording;
- analytics/reporting/export endpoints with scoped permissions and audit logging;
- notification hooks using existing School OS notification infrastructure.

## 17. Non-negotiable engineering and collaboration rules

- Work one step at a time.
- Explain actions in plain language.
- Provide complete, copy-and-paste-ready commands/configuration when commands are needed.
- Wait for confirmation before moving to the next infrastructure or implementation step.
- Never claim a command or operation succeeded without verification.
- Preserve uncommitted work.
- No destructive Git operations.
- No unapproved commits, pushes, deployments or runtime database changes.
- Do not use implementation-agent directives as a substitute for verified code, tests or approval.
- Use existing School OS architecture and naming conventions where appropriate.
- Avoid duplicate domain models, grading engines, report-card calculations, student identities or notification systems.
- Enforce security on the server, not just in the UI.
- Keep staging and production separate.
- Document every material decision and unresolved technical choice.

---

## 18. Open technical decisions to resolve during Phase 0/design (not new product questions)

The product direction above is accepted. The following are engineering details to discover and specify from the real codebase rather than asking the user to re-answer product questions:

- Exact relationship between current `Assessment`, `AssessmentVersion`, `AssessmentType` and grading `AssessmentConfig`.
- Whether a component can support multiple CBT activities and the exact aggregation policy options.
- Safe idempotency and conflict behaviour for score transfer and correction.
- Existing permission codes that can be reused versus genuinely new codes required.
- Shared card-token validation extraction point without changing Gate behaviour.
- Secure temporary credential format, lifetime, revocation and one-time redemption.
- Trustworthy computer/device registration and device-bound session design.
- Browser local-answer protection and conflict-free sync protocol.
- Media storage limits, accepted formats and secure delivery.
- Question/attempt snapshot storage strategy and migration design.
- Retention implementation and alignment with school policy.
- Exact analytics query strategy and export permissions.
- Notification channel/event reuse.
- Whether existing audit infrastructure meets tamper-resistance requirements.
- Actual KMP target/platform readiness for a future Windows desktop client.
- Load/performance design and testing for 500+ concurrent candidates.

These details must be resolved with evidence from the repository, current schema, tests and architecture. Do not invent current capabilities.

---

## 19. Definition of success

The feature is successful when a school can configure a paper or CBT assessment component, build and publish an immutable examination, allocate candidates and sittings, verify candidates using their official ID cards and invigilator confirmation, run a supervised web CBT session at scale, recover safely from temporary interruptions, mark and approve results, and transfer approved CBT marks into the existing score register as draft scores for teacher submission.

The system must preserve the integrity of published papers, candidate answers, attempts, marks, official results and audit history; respect School OS organisation/branch/permission boundaries; and avoid creating student accounts or a duplicate grading/report-card system.

### Acceptance criteria

- Invigilators can see the current status of every registered examination computer in their assigned venue.
- The dashboard identifies which candidate is using each computer.
- A computer becomes available for the next candidate only after the previous candidate's submission and secure release have been confirmed.
- A disconnected computer is never incorrectly presented as available.
- A candidate cannot use another candidate's credential to start or continue an examination.
- Active attempts cannot be transferred to another computer without authorised recovery and identity re-verification.
- Device status changes, candidate allocations, releases and recovery actions are auditable.
- The dashboard can handle the expected examination scale, including venues with hundreds of computers.

---

## Gap-closure and completion rules

The following items remain open; the proposed fix method is recorded in each phase's **Remaining / fix method** entry. They are not marked complete until the evidence gates below pass:

| Area | Proposed fix | Completion evidence |
|---|---|---|
| Phase 2 curriculum catalog | Import only an authoritative, owner-approved topic dataset through tenant-scoped topic management; retain source/version metadata and reject duplicates. | Approved dataset/source, import test, and Question Bank list/filter/resource-scope tests against the validated schema. |
| Phase 3 authoring | Build an authenticated paper-authoring interface on the existing paper and Question Bank APIs, including preview, validation and immutable publication/correction flow. | UI tests for manual/blueprint/hybrid authoring, validation, publication and correction; PDF equation regression passes. |
| Phase 4 device security and scale | Exercise credential, lease, heartbeat, disconnect, recovery, release and reassignment lifecycle; add a large-venue load/soak profile. | End-to-end lifecycle evidence, audit assertions, and successful load/soak results; do not claim browser/OS lockdown guarantees. |
| Phase 5 attempts | Complete protected reconnect/resume, supported answer-type coverage, technical-incident linkage, event policy and audited retake/reset. | Service/controller/browser tests and isolated writable-database integration tests covering normal, reconnect and failure paths. |
| Phase 6 marking | Add marking UI, versioned rubrics, moderation, approval/publication, appeals/corrections and explicitly approved scoring policies. | Full result lifecycle and audit-history tests; partial/negative-marking behavior must follow documented school policy. |
| Phase 7 score transfer | Verify transactional transfer, provenance, practice rejection and idempotency against an isolated writable database. | Repeat-transfer and failure-rollback integration tests plus score-register/provenance assertions. |
| Phase 8 operations | Implement isolated practice mode and dedicated, scoped CBT notifications; verify operations/analytics/export persistence. | Practice results excluded from official transfer/analytics; notification recipient/idempotency tests; DB-backed incident/export tests. |
| Phase 9 | Keep mobile CBT and managed Windows desktop out of the initial scope unless separately approved. | Existing compatibility/build boundary remains passing. |

Database startup with Flyway and Hibernate validation confirms migration/schema compatibility only. It does not substitute for API-level or transactional end-to-end verification. Do not mark an entire phase complete while any in-scope acceptance item or external dependency remains unresolved.

---

## Appendix A — Detailed repo-review evidence (carryover, verify locally)

> Carryover from the 19 Dec 2026 plan. This was based on a GitHub `main` snapshot (`b685ae9595201834c6df46116ddb40c85914eaa9`) and is **not** a substitute for the required Phase 0 local working-tree audit.

### A.1 Repository review (what already existed / reuse evidence)

The review was performed against the GitHub `main` snapshot named above.
It is not a claim that this snapshot contains the user's latest local
uncommitted changes. Before implementation, the coding agent must
inspect the actual local working tree, current branch, generated API
clients and uncommitted changes. The findings below are concrete
repository evidence, not a substitute for that final local audit.

#### A.1.1 Existing assessment scheduling and candidate allocation

Backend package:

`school-os-api/src/main/java/com/empuci/school_mgt_system/modules/academic/assessment/`

Reviewed classes include:

-   `AssessmentController`
-   `Assessment`
-   `AssessmentVersion`
-   `AssessmentCandidate`
-   `AssessmentCandidateService`
-   `AssessmentSessionService`
-   `AssessmentInvigilatorService`
-   Related repositories, DTOs, validation and access services.

Existing model capabilities evidenced in the source:

-   `Assessment` is scoped to organization, branch, academic session and
    term.
-   Assessment has a name, `AssessmentType`, date range and
    class-section associations.
-   `AssessmentVersion` already has version number, `DRAFT` status,
    validation/publication timestamps, publisher and supersession
    timestamp.
-   `AssessmentCandidate` already links a session to a real
    `StudentProfile`, tracks candidate source and inclusion state.
-   Frontend assessment scheduling already creates assessments with
    type, session, term, dates and participating class sections.
-   Candidate management supports deriving candidates from class
    sections and adding individual students, with candidate history
    retained in the version.

**Reuse:** existing assessment, version, session, candidate and
invigilator structures as the scheduled examination and
eligible-candidate foundation. Extend them carefully for delivery
settings and CBT-specific state; do not build a competing examination
schedule/candidate roster.

#### A.1.2 Existing Gate and student ID-card scanner

Relevant backend:

-   `modules/gate/controller/StudentIdCardController.java`
-   `modules/gate/service/StudentIdCardService.java`
-   `modules/gate` entities, repositories and DTOs.

Existing endpoints include:

-   `POST /gate/student-cards/scan`
-   Card issue, active-card view, revoke and status operations.

The scan endpoint is protected by existing Gate arrival/departure
permissions. The service:

-   hashes the supplied card token and looks up an active card scoped to
    organization and branch;
-   rejects invalid/replaced cards;
-   resolves the associated student profile;
-   rejects archived or non-active students;
-   returns student identity information including profile ID, name,
    admission number, branch, class section and photo URL;
-   also returns campus-presence and pickup-verification information.

The frontend has an existing Gate page with a scanner tab. The mobile
app has `GateScreen.kt` and `GateViewModel.kt`; the view model accepts
QR scans, validates the card token through the Gate API, displays the
student, and then records arrival/departure according to the selected
Gate mode. The scanner also has a legacy `GATE:<studentId>` handling
path. The official card QR is a token, not merely the student ID.

The student documentation explicitly distinguishes the student ID-card
QR from a pickup credential.

**Important integration warning:** the existing Gate scanner workflow is
not safe to call unchanged as an exam check-in operation. Its current
purpose is campus movement. The scan service returns student
information, while the Gate UI/view model can then record an arrival or
departure. An exam-hall scan must NOT create a Gate arrival/departure
event, alter campus-presence state, or invoke pickup logic.

**Reuse:** the existing QR camera/scanning UI patterns, card-token
format and validation logic, student-card lookup, active-card/revocation
checks, branch scoping and identity response patterns.

**Required extension:** create an exam-purpose card
verification/check-in operation that reuses the card validation logic
but records an examination attendance event, not a Gate movement. Prefer
extracting a shared internal card-token validation method/service so
both Gate and exam check-in use the same canonical card validation
rules. Keep the existing Gate endpoints and semantics unchanged.

A student card scan confirms that the scanned card is valid and
identifies the linked student record. It does not prove that the person
holding the card is its rightful owner. For supervised exams, the
invigilator must visually verify the candidate against the student
photo/official roster before confirming admission. A manual exception
workflow is needed for forgotten, damaged or revoked cards, with scoped
permission, reason and audit trail.

#### A.1.3 Existing grading and subject assessment configuration

Backend package:

`modules/grading/`

Reviewed classes include:

-   `AssessmentConfig`
-   `AssessmentConfigService`
-   `AssessmentConfigController`
-   `StudentScore`
-   `StudentScoreRepository`
-   `ScoreLifecycleController`
-   `ScoreLifecycleService`
-   `GradingService`
-   `ReportCardService`

`AssessmentConfig` already represents the subject-score component and
includes:

-   name (for example CA 1, CA 2, Exam);
-   weight percentage;
-   maximum score;
-   sequence;
-   lock state;
-   term;
-   subject;
-   class;
-   branch;
-   organization;
-   academic session.

The grading setup UI already allows the school to configure assessment
components, their maximum scores and weights, with weights validated to
total 100%. The UI has lock/unlock controls. The service protects locked
configuration fields from edits.

`StudentScore` is the existing persisted student score record, linked to
a student, an assessment config and a class section. It stores score
earned, who recorded it, timestamps and whether it has been submitted.

`ScoreLifecycleService` already supports:

-   reading score registers;
-   creating a score;
-   entering/upserting one student's subject scores across configured
    assessment components;
-   listing existing subject scores;
-   batch subject score entry;
-   score submission;
-   tenant/branch/class-section/student checks;
-   resource-level permissions;
-   score maximum validation;
-   rejecting changes to submitted scores;
-   requiring an active term and eligible locked assessment
    configurations for subject score entry.

The existing grading/report-card pipeline consumes the score records and
configured assessment weights. It must remain the only official grading
and report-card calculation pipeline.

**Reuse:** `AssessmentConfig` is the authoritative destination for a CBT
result. `StudentScore` is the official score-register record.
`ScoreLifecycleService` and the existing grading pipeline remain
authoritative for validation, draft/submitted lifecycle, weighted totals
and report cards.

**Required extension:** provide a secure, idempotent internal
result-transfer operation that maps an approved CBT result to the exact
existing `AssessmentConfig` and creates or updates the corresponding
unsubmitted/draft `StudentScore`, subject to the same
student/class/branch/term/max-score/lock/submission rules. Do not create
a parallel CBT gradebook or second report-card calculator.

#### A.1.4 Existing frontend

Relevant existing areas include:

-   `src/features/academics/scheduling/assessments-page.tsx`
-   `src/features/academics/scheduling/assessment-detail-page.tsx`
-   `src/features/academics/scheduling/assessment-calendar-page.tsx`
-   `src/features/grading/setup-tab.tsx`
-   `src/features/grading/scores-tab.tsx`
-   `src/features/gate/gate-page.tsx`
-   generated API client and existing API hooks.

Reuse the current navigation, components, forms, tables, permission
hooks, API client conventions and existing pages. Extend assessment
details into a delivery-aware builder and add
CBT/question-bank/attempt/marking experiences without duplicating score
setup or score-register screens.

#### A.1.5 Existing mobile app

Relevant existing areas include:

-   `feature/gate/presentation/GateScreen.kt`
-   `feature/gate/presentation/GateViewModel.kt`
-   Gate API/data classes and scanner implementation;
-   assessment API, DTO, repository, validation, screen and view-model
    files;
-   teacher score/markbook screens.

Reuse the existing QR scanner and KMP architecture rather than
introducing another camera/scanning stack. Add exam-specific check-in
behaviour without invoking Gate movement methods. Reuse the existing
assessment and score patterns for mobile delivery.

#### A.1.6 Assignments

The existing `modules/assignment/` and frontend assignment feature
already provide assignment workflows. Extend that module for
homework/classwork submissions and teacher feedback if included in the
final agreed scope. Keep assignment submissions distinct from timed CBT
attempts.

------------------------------------------------------------------------

---

## Appendix B — Approval/execution guardrail (carryover)

This document is a planning baseline, not permission to implement.

The next action is to discuss and resolve the open product decisions.
Then revise this plan as needed and use one consolidated version as the
sole implementation brief for the coding agent.

When the user explicitly approves Phase 0, the agent may perform the
read-only local audit only. Implementation begins only after the audit
findings and design are reviewed and the user explicitly authorizes the
next phase.

------------------------------------------------------------------------

## 20. Platform-wide student QR/barcode scanning

**Status: PHASES 1-6 IMPLEMENTED LOCALLY; PHASE 7 PHYSICAL ACCEPTANCE PENDING.**
This is a shared platform capability, not an
examination-only feature. The shared foundation handles scan contracts
and in-memory input processing; Phases 3-5 connect it to the explicitly
authorized Gate, attendance and examination workflows. This status does
not authorize later phases or expand the Phase 9 boundary for a mobile
CBT candidate client.

### 20.1 Confirmed product scope

School OS should provide a consistent way to acquire student-card codes
from:

- Android phone cameras;
- iOS phone cameras;
- USB handheld scanners;
- Bluetooth handheld scanners;
- USB/Bluetooth scanners that act as HID keyboards.

Preserve the existing School OS student ID QR/token format and existing
issued codes; do not redesign or regenerate them. QR remains the
supported student-card symbology. Handheld scanner recommendations must
specify a **2D QR-capable** device. Adding another printed symbology
requires a separate approval.

The same scanning capability should be available to separately
authorized workflows such as Gate operations, daily student attendance,
examination candidate identity check-in, library operations and future
student-identification workflows. A scan is an input method only: each
module remains responsible for its own business action, permissions,
confirmation, audit trail and tenant/branch checks.

### 20.2 Current local architecture and findings

**Shared scan foundation**

- `school-os-frontend/src/lib/scanning/scan-coordinator.ts` and
  `school-os-mobile-app/shared/src/commonMain/kotlin/com/empuci/schoolmgt/core/scanning/ScanCoordinator.kt`
  implement per-client framing, bounded input, source metadata,
  duplicate/in-flight protection, rearm, retry/reset and disposal.
- `school-os-frontend/src/lib/scanning/hid-scan-input.tsx` and
  `school-os-mobile-app/shared/src/commonMain/kotlin/com/empuci/schoolmgt/core/ui/components/HidScanInput.kt`
  provide visible focused HID controls. Web capture is field-scoped,
  with partial input cleared on focus loss; neither implementation
  globally intercepts keyboard events or proves physical scanner
  identity.
- Both shared coordinators support Enter/CR/LF, Tab and no-suffix
  framing. Current inspected module integrations select Enter; no
  operator-facing per-workflow suffix selector was found. See the Phase
  7 acceptance plan before testing Tab/no-suffix hardware.

**Web integrations**

- Gate web retains its QR camera and integrates HID into its Gate scan
  path. Existing movement validation/actions remain separate from
  pickup; legacy `GATE:<studentId>` is a lookup/reference path, not
  official card-token proof.
- Attendance web uses HID to call its validation-only student resolver
  and highlight the matching selected-roster student. Scanning does not
  mark or save attendance. No web camera input is present on this page.
- Examination web uses HID/manual input for sitting-scoped identity
  preview. Invigilator confirmation/rejection and the separate
  one-time candidate code remain required. No web camera input is
  present on this page.
- Library web camera/HID input resolves and selects a borrower; issuing
  or returning remains a separate explicit action.

**Mobile integrations**

- Gate, attendance, examination and Library each retain their own
  camera/HID adapters and module processing path. Android CameraX/ML
  Kit and iOS AVFoundation implementations remain QR camera inputs;
  HID remains keyboard input, not a camera or vendor scanner SDK.
- Attendance scanning only resolves/highlights a student and does not
  change marks or submit the register. Examination remains
  sitting-scoped, with explicit invigilator confirmation/rejection and
  separate one-time code. Library scanning selects a borrower but does
  not issue/return. Gate movement and pickup stay separate.
- Workflow screens and ViewModels own focus, context reset/cancellation
  and transient scan state. Actual external-keyboard focus, reconnect
  and OS keyboard behavior still require device verification.

**Validation boundary**

- The existing active-card validator, authenticated tenant/branch
  context, module permissions and eligibility checks remain
  authoritative. Identifiers and scan-source metadata do not
  authenticate a student. Backend validation and each module's
  explicit business action remain separate.
- Student ID-card generation remains QR-based; no student-card 1D
  symbology was added. A generic product described as a “barcode
  scanner” is not sufficient evidence of QR support.

### 20.3 Reuse before adding new components

Reuse:

1. `StudentIdCardService.verifyActiveCardToken` as the canonical
   server-side active-card validator and the existing student-card QR
   token/generation lifecycle. Keep Gate and assessment actions
   independent.
2. The KMP `SchoolOSQrScanner` expect/actual implementation for mobile
   camera QR capture, camera permission UI and existing
   scan-processing/error patterns. Generalize only after the intended
   formats and module contract are agreed.
3. The Gate browser camera implementation as implementation evidence
   and a candidate for extraction into a single web camera adapter;
   do not reuse Gate’s workflow side effects.
4. Existing attendance, assessment, Gate and library APIs, permissions,
   resource scopes, audit/idempotency and offline queue rules for their
   respective actions.
5. Existing webapp design-system controls and mobile Compose patterns.

There is no single source-level UI component shared between React/TypeScript
and Kotlin Multiplatform. The recommended sharing boundary is a
transport-neutral scan-result contract and common behavioral rules,
implemented with a web adapter for the React app and platform actuals
for KMP. Share scan coordination, input normalization, duplicate
protection and error handling within each client architecture, while
keeping the web and KMP camera/HID adapters appropriate to their
platforms. Preserve the existing working Android/iOS camera
implementations; do not rewrite them merely to fit the abstraction.
No new generic backend endpoint is needed merely to turn camera frames
or keystrokes into text.

### 20.4 Proposed acquisition architecture

Keep **acquisition**, **interpretation/validation** and **business
action** separate:

1. **Input adapters** acquire a candidate payload from a camera or a
   focused HID keyboard-capture control. Each adapter emits one
   transient scan event (raw payload, optional reported symbology,
   input source and capture time). Adapter-supplied source/symbology is
   diagnostic metadata, never trusted authorization data.
2. **Shared per-client scan coordinator** handles scan framing,
   normalization allowed by the card format, incomplete input,
   duplicate suppression, processing locks, cancellation and
   recoverable errors. Keep platform-specific camera/HID mechanics
   outside module pages.
3. **Workflow adapters** pass the payload to the existing or
   appropriately scoped module operation. Gate, attendance,
   assessment and library do not share business side effects or
   authorize one another.
4. **Backend services** validate tokens and current user permissions,
   tenant/branch, student status and workflow-specific eligibility.
   The frontend never decides that a student is authenticated merely
   because a scan was decoded.

The scan event should be short-lived in memory. Do not persist or log
raw card tokens, HID keystroke buffers, candidate credentials or
unnecessary scan payloads. Clear the event on success, cancel, timeout
and workflow change.

### 20.5 USB/Bluetooth HID keyboard integration

For a scanner configured in HID keyboard mode, the operating system
usually presents the scanner as a keyboard. USB versus Bluetooth is a
transport/pairing distinction; after pairing/connection, the app
receives key events and text in the focused field. Standard HID mode
should not require a vendor SDK, direct USB access or browser Bluetooth
APIs. Device pairing and USB host/adapter support remain operating
system/device responsibilities.

Provide an explicit, accessible scan control with a dedicated focused
capture field. Capture only while that workflow control is enabled and
focused; do not globally intercept keyboard input or steal keystrokes
from forms, assistive technology or normal navigation. Consume the
configured scan terminator within that focused control so Enter/Tab
cannot accidentally submit an unrelated form or trigger navigation.
Support the approved suffix choices: Enter (including its CR/LF key
representations), Tab, or no suffix; for no suffix, finish a frame after
a bounded idle timeout. Handle optional prefix framing only as local
input configuration, not as a security check.

A HID keyboard does not prove that input came from a scanner. Timing
between characters, expected length and a configured terminator can
help classify fast scanner-like input, but they cannot reliably
distinguish a scanner from a person, paste operation or automation.
Treat these as usability/framing heuristics only; malformed or
scanner-like input still goes through the same backend validation.
On focus loss, route change, timeout or partial terminator, discard or
explicitly report the incomplete buffer and let staff retry. Lock out
duplicate in-flight submissions and briefly suppress repeat delivery
of the same scan without blocking a legitimate later rescan.

### 20.6 Approved student ID format and scanner capability

QR is a **2D** symbol. Common linear formats such as Code 128 or EAN are
**1D** barcodes. A scanner marketed as a barcode reader may decode only
1D formats; USB or Bluetooth HID support does not imply QR decoding.
The current mobile camera actuals, Gate web camera and student ID-card
generator are QR-only.

The approved initial implementation preserves the existing student ID
QR/token format without redesigning cards or regenerating existing
codes. Require a **2D imager that explicitly supports QR Code** for
handheld scanner acceptance and purchasing recommendations. Do not add a
1D card symbol in this phase. Any future 1D/other card format requires a
separate approval and must not replace the revocable high-entropy token
with a student UUID, admission number or other public identifier.

### 20.7 Module integration and security rules

- **Gate:** use the official student-card token for card verification;
  then run the separately authorized arrival/departure or pickup
  workflow. A student card is not a pickup credential. Preserve the
  legacy `GATE:<studentId>` format for existing cards and workflows
  during the shared-scanning transition, but treat the value only as a
  student lookup/reference, never as an authentication credential.
  Resolve it through the existing backend with tenant, school and
  branch isolation, and preserve the applicable Gate permissions and
  audit requirements. It must not bypass official QR-token validation
  or identity verification, and must never count as examination
  identity proof. Any future deprecation or replacement requires a
  separate migration plan and approval.
- **Daily attendance:** after server validation and selected
  class/date/subject context checks, let the authorized staff member
  confirm the attendance action through existing attendance APIs. Do
  not silently mark attendance just because a code decoded. Do not
  queue raw card tokens for offline attendance. Offline token
  validation/marking is not part of the initial implementation. Preserve
  existing backend card validation; when connectivity is unavailable,
  show a clear error and allow a safe retry. Any future offline-token
  trust/authentication mechanism requires a separate security design
  and explicit approval. The current offline attendance queue does not
  itself establish card validity.
- **Examination check-in:** keep the existing sitting-scoped preview,
  eligibility checks, photo/roster comparison, explicit invigilator
  confirmation/rejection, check-in audit and candidate credential
  lifecycle. A scanner must not bypass or automatically confirm any
  step, trigger Gate attendance, or authenticate the candidate.
- **Library and future uses:** bind student resolution to the active
  organization/branch and the library operation's own permissions and
  audit. Scanning identifies a possible student record; it does not
  automatically issue/return a loan or expose unrelated student data.
- For all modules, an ID or admission number is not an authentication
  factor. An official card token is still a revocable bearer value and
  does not prove the holder is the student. Require workflow-specific
  confirmation where identity assurance is needed.
- Preserve `AuthorizationEvaluator`, resource scopes, assigned-session
  checks, tenant/branch filters, audit events and no-store handling for
  sensitive preview responses. Return only the minimum identity fields
  required for the selected operation. Never broaden Gate or student
  directory permissions for convenience.

### 20.8 Desktop, Android and iOS behavior and available equipment

- **Desktop web (including the current Windows development environment):**
  use an explicit focused HID field for USB/Bluetooth keyboard-wedge
  scanners. Browser camera access requires a secure context, permission
  and supported browser APIs; `BarcodeDetector` support varies and the
  existing Gate fallback should remain understandable. A normal
  keyboard can simulate the HID keystroke sequence for software tests,
  but is not physical scanner compatibility evidence.
- **Android mobile app:** keep CameraX/ML Kit for phone-camera QR scans.
  A paired Bluetooth HID scanner should type into the active scan
  field. USB HID use depends on the phone's USB-host/OTG and adapter
  support. Verify actual focus/key behavior and camera permissions on
  the target phone.
- **iOS mobile app:** keep AVFoundation for phone-camera QR scans.
  Bluetooth HID keyboards are paired through iOS settings; wired USB
  scanner support depends on the iPhone/iPad, connector/adapter and
  OS keyboard behavior. Validate on a real device before claiming
  support.
- No claim of physical USB/Bluetooth scanner compatibility is made by
  this inspection. No physical scanner model/firmware/host combination
  was tested or recorded in this preparation. See
  `School-OS-Scanner-Phase-7-Acceptance-Test-Plan.md`; all hardware
  cases start as NOT TESTED.

### 20.9 Test and acceptance strategy

**Available now; no handheld scanner hardware**

- Unit-test the scan coordinator/parser for exact payload handling,
  allowed prefix normalization, Enter/CR/LF/Tab suffixes, no-suffix
  timeout, incomplete frames, focus acquisition/loss, no accidental
  submission from ordinary form fields, invalid characters/length,
  rapid consecutive scans, duplicate bursts, duplicate in-flight
  requests, cancellation and recoverable API errors.
- In web UI tests, dispatch ordinary keyboard events into the explicitly
  focused scan field at scanner-like speed, with supported suffixes.
  Verify that ordinary typing/form submission elsewhere is untouched,
  focus loss clears or safely reports a partial scan, simulated HID
  input is not mistaken for card authorization, and retries clear
  incomplete/error state. A Windows keyboard is available for this
  **simulated HID input only**.
- Mock browser `getUserMedia`/`BarcodeDetector` for web camera-flow
  tests; do not represent mocks as camera-device tests.
- Run backend tests for valid, malformed, revoked/replaced, inactive,
  wrong-organization/branch and wrong-workflow card tokens; candidate
  eligibility; permission denials; visual-confirmation requirement;
  auditing; minimal projections; and absence of cross-module side
  effects.
- When a target Android phone is available, manually test camera
  permission grant/denial, a real printed active student ID QR, invalid
  and revoked cards, repeat scans, low-light/retry behavior, and the
  Gate and examination confirmation paths. This verifies only that
  phone's camera, not an external handheld scanner. Test iOS camera
  behavior on an actual target iOS device.
- Test the mobile attendance flows to ensure adding a scan path does not
  bypass current attendance permissions, resource scope or offline
  queue rules. Do not assert offline QR-token verification without a
  separately approved secure design.

**Later, when physical devices are available**

- Maintain a compatibility matrix with scanner make/model, firmware,
  1D/2D capability and supported symbologies, USB/Bluetooth transport,
  suffix configuration, host device/OS, browser or app version and
  observed result.
- Test at least one USB and one Bluetooth **2D QR-capable HID** scanner
  on supported desktop/browser and phone configurations. Include
  suffix Enter and Tab, no suffix/idle termination, rapid duplicate
  output, focus changes, keyboard layouts, reconnect/pairing and
  low-light/print-quality camera cases. If 1D support is approved, test
  the selected symbology and card print separately.
- Current module integrations use Enter and do not expose an
  operator-facing suffix selector. Tab/no-suffix physical cases require
  a matching application configuration; do not mark them accepted based
  only on shared-coordinator unit tests.
- Record physical scanner checks as hardware acceptance evidence,
  distinct from unit tests, simulated keyboard input and phone-camera
  tests. Do not claim a model/transport is compatible before it passes
  the matrix in `School-OS-Scanner-Phase-7-Acceptance-Test-Plan.md`.

### 20.10 Approved implementation rollout order and dependencies

The following order is approved for planning. It does not itself
authorize implementation:

1. **Shared scanning contracts and coordination:** define scan events,
   input coordination, normalization, duplicate protection, incomplete
   scan/focus/error behavior and testable scan-processing logic.
2. **Web USB/Bluetooth HID input:** add the explicitly focused,
   accessible keyboard-wedge capture field with configurable Enter,
   Tab or no-suffix framing. Do not add vendor-specific software or
   proprietary drivers for standard HID scanners.
3. **Gate integration:** connect the shared behavior to the existing
   Gate web and mobile workflows, adding platform HID capture where
   needed while preserving the existing camera paths. Do not merge or
   change Gate's business actions, token validation or legacy
   manual-student path.
4. **Attendance integration:** connect scanning to the existing
   attendance workflow and its selected class/date/subject context,
   permissions, audit and offline-sync rules.
5. **Examination check-in integration:** connect scanner input to the
   existing sitting-scoped identity preview and visual
   confirmation/rejection flow without changing candidate identity or
   credential security.
6. **Library and other relevant workflows:** reuse the scan foundation
   while keeping each workflow's own resolution, permissions,
   confirmation, audit and domain actions.
7. **Physical USB/Bluetooth acceptance:** when hardware is available,
   execute and publish the model/OS/browser/app compatibility matrix.

**Phase 1 implementation status:** the web and Kotlin Multiplatform
processing cores are implemented at
`school-os-frontend/src/lib/scanning/scan-coordinator.ts` and
`school-os-mobile-app/shared/src/commonMain/kotlin/com/empuci/schoolmgt/core/scanning/ScanCoordinator.kt`.
They define normalized scan results, advisory input-source metadata,
Enter/Tab/no-suffix framing, bounded input/event processing, explicit
backpressure, exact duplicate retention, malformed-frame recovery,
explicit rearm after malformed, changed-source or incomplete suffix scans,
retry/reset and disposal.
The Kotlin core enforces serialized access with a fail-fast mutex guard;
consumers remain responsible for cancellation of their own asynchronous
validation.

**Phase 2 implementation status:** the reusable React adapter at
`school-os-frontend/src/lib/scanning/hid-scan-input.tsx` provides a
visible, labeled, explicitly focused keyboard-wedge field. A module
creates/disposes it through normal component lifecycle and supplies an
`onScan` callback; the callback receives an `AbortSignal` and
`ScanResult`. USB-versus-Bluetooth source metadata is configured by the
caller or left `unknown`; browsers cannot prove which physical keyboard
produced the keystrokes. No WebUSB/Web Bluetooth permissions, pairing
APIs, global keyboard listeners or hidden input interception are used.

Example component usage:

```tsx
<HidScanInput
  id="student-scan"
  label="Student ID scanner"
  suffix="enter"
  source="unknown"
  onScan={(scan, signal) =>
    existingWorkflowValidation({ token: scan.payload, signal })
  }
/>
```

`ScanResult.toJSON()` intentionally redacts its payload; do not pass the
result object directly as an API body. Map `scan.payload` explicitly to
the consuming workflow's existing request field and never log it. The
backend remains authoritative for token, tenant, branch, permission and
workflow validation.

Focused TypeScript coordinator/HID tests and KMP coordinator tests cover
framing, malformed input, rearm, bounded processing/backpressure,
duplicate/cache pressure, focus behavior, ordinary form isolation and
lifecycle cancellation. These are software tests and simulated keyboard
input, not physical scanner acceptance evidence. A Tab suffix is consumed
only when the scan field has content; with an empty field, Tab remains
available for keyboard navigation. Escape clears a partial frame.

**Phase 3 implementation status — Gate integration:** web camera,
manual-reference and HID submissions share the existing Gate processing
path; mobile camera and visible HID input share the existing Gate
processing path. Arrival remains an independent movement action.
Departure now uses the student-dismissal preview and confirmation
contracts documented in section 21. Legacy `GATE:<studentId>` remains
lookup/reference-only and cannot confirm departure. Pickup operations
remain separate. The Gate backend was extended; the existing camera
decoder was retained.

**Phase 4 implementation status — attendance integration:** web and
mobile camera/HID input use the shared scan coordination and call the
additive `POST /attendance/student-card/scan` resolver. The endpoint
validates the active card token and selected section against the
authenticated user's organization, active branch and attendance
resource permissions, then returns only the student profile ID. The
clients match and highlight that student in the selected roster; a scan
does not create or alter attendance marks and does not enqueue a raw
token for offline processing. Existing mark/save controls and rules
remain authoritative.

**Phase 5 implementation status — examination candidate check-in:**
web HID and mobile camera/HID input feed the existing sitting-scoped
identity-preview flow. The current candidate eligibility checks,
identity preview, photo/roster comparison, explicit invigilator
confirmation or rejection, audit and separate access-code workflow
remain in place. A scan does not automatically confirm a candidate or
invoke Gate operations. No student account, authentication mechanism,
token format or offline trust was introduced.

Phases 3-6 have focused automated verification, not physical camera or
handheld-scanner acceptance. The Android/iOS camera decoder
implementations were not rewritten; mobile workflow screens submit
decoded results through the shared coordinator.

**Gate web camera lifecycle correction:** the preview element was
conditionally rendered only when `cameraActive` was true, but camera
startup dereferenced the video ref and called `play()` before setting
that state. The video was therefore not mounted; the startup catch
stopped the stream and reported failure before QR decoding or the shared
coordinator could receive a scan. This was a React lifecycle ordering
defect, not a camera mock or coordinator defect. Media acquisition and
playback now run in an effect after the preview mounts, and decoding
starts only after playback succeeds. A single stream-release path handles
startup failure, stop, successful scan and late permission results after
unmount. No camera decoder or backend Gate behavior changed.

Gate regression coverage in
`school-os-frontend/src/features/gate/gate-page.test.tsx` verifies
successful camera delivery, permission failure and retry, preview
playback failure and retry, explicit stop/cancel cleanup and unmount
during a pending permission request. The browser camera is mocked;
these tests are not physical camera acceptance.

Examination security regressions add
`AssessmentDeviceServiceTest.studentCardQrTokenCannotRedeemTheOneTimeCandidateAccessCode`
and the frontend test
`assessment-devices-page.test.tsx` / “keeps examination identity
confirmation isolated from Gate movement and pickup actions.” Existing
`assessment-devices-page.test.tsx` coverage retains sitting-scoped
preview and explicit confirm/reject; backend check-in tests retain
assigned-invigilator and visual-confirmation checks; and
`assessment-device-kiosk-page.test.tsx` verifies separate one-time
candidate-code redemption.

**Phase 6 — Library student identification:** the existing borrower
selection/issue flow now accepts an active student-card scan through the
shared scan coordinator on web and mobile. Camera and HID input resolve
through the same Library borrower-selection path. Backend resolution
uses `POST /library/student-scan` with the existing Library entitlement
and both `BOOK_ISSUE` and `STUDENT_VIEW` permissions, authenticated tenant
context and active-branch scope. It validates `SCHOOL-OS-ID:<token>` with
the active-card validator; accepts `GATE:<student-uuid>` only as a
lookup/reference; and permits exact branch-scoped admission-number
lookup. Resolved students must be active, unarchived, organization
matched and in branch scope. The response is limited to
`studentProfileId`, `firstName`, `lastName`, `admissionNumber` and
`classSectionName`. Invalid/revoked card tokens, unknown identifiers and
out-of-scope students do not select a borrower. None of these identifiers
authenticates a student. A scan only selects the borrower. Issue and
return remain explicit Library actions and do not reuse Gate movement or
examination check-in behavior.

Relevant files include Library controller/service scan resolution,
`LibraryStudentScanRequest`/`LibraryStudentScanResponse`, web
`issue-dialog.tsx` and `library-model.ts`, and mobile
`LibraryScreen.kt`, `LibraryViewModel.kt` and `LibraryData.kt`.
Regression coverage includes web `library-model.test.ts`, backend
`LibraryStudentScanServiceTest` plus the existing Library tenant
isolation test, and mobile
`LibraryScanViewModelTest`. No other existing module was added to Phase
6; other student-identification candidates remain deferred until a
specific existing workflow and its authorization needs are approved.

Phase 7 physical acceptance remains pending access to actual USB and
Bluetooth **2D QR-capable HID scanners**. Simulated keyboard input and
mocked camera tests do not establish hardware compatibility.

Preserve existing Android/iOS phone-camera scanning throughout the
rollout. Add automated and device checks around those implementations;
do not rewrite working camera code just to fit the new abstraction.
Camera decoding and HID keyboard input remain separate adapters.

Dependencies include the canonical card-token contract, session/branch
context selection, workflow-specific permission and audit paths, web
and KMP automated test seams, and online access to the existing backend
validation. No scanner adapter owns student authorization.

### 20.12 Phase 7 acceptance preparation

The practical hardware requirements, 1D/2D/HID/proprietary-scanner
distinctions, web/Android/iOS readiness limitations, execution
procedure, security/reliability criteria and per-case acceptance matrix
are maintained in
`School-OS-Scanner-Phase-7-Acceptance-Test-Plan.md`. Every USB,
Bluetooth and camera-comparison case is initially **NOT TESTED** and
must be repeated for each actual host/OS/browser-or-app/scanner/
firmware/suffix combination. Preparation is complete; physical
acceptance remains pending acquisition and testing of actual scanners.

### 20.11 Approved decisions — architecture closed

**Approved and recorded**

- Preserve the existing School OS student ID QR/token format and issued
  codes; QR is the only approved student-card symbology for this scope,
  and physical handheld readers must be 2D QR-capable.
- Support standard USB and Bluetooth HID keyboard-mode scanners without
  proprietary drivers/vendor software, plus Android/iOS phone cameras.
- Provide configurable Enter, Tab or no-suffix framing; use an
  explicitly focused scanner field and robust focus, incomplete-scan,
  rapid-scan and duplicate handling. Scanner-speed detection remains a
  heuristic only.
- Preserve backend token validation and do not add offline student-token
  trust/authentication in the initial implementation. Connectivity
  errors must allow safe retry; any offline validation requires a
  separate approved security design.
- Use a reusable scanning foundation/adapters while preserving
  per-module APIs, permissions, audit and workflows.
- Follow the seven-phase rollout order above; preserve working Android
  and iOS camera implementations.

- **Approved — legacy Gate ID compatibility:** preserve
  `GATE:<studentId>` support during transition as a lookup/reference
  only, with backend tenant/school/branch validation and existing
  permissions and audit. It is not authentication, QR-token validation
  or identity verification. Future deprecation or replacement requires
  a separate migration plan and approval.

All scanner architecture decisions in this section are approved; no
outstanding scanner architecture decision remains.

Phases 1-6 changed the shared web/KMP scan foundation and adapters,
Gate/attendance/examination client integration, the attendance
validation-only API, Library borrower resolution, focused tests and this
documentation. No database schema, migration, database data, runtime
configuration, Azure, staging or production changes were made. Existing
Android/iOS camera decoder implementations were preserved. Phase 7
physical scanner acceptance remains pending real USB/Bluetooth scanner
hardware.

##### Credential length controls and pickup presentation

The local implementation now issues Gate pickup codes using the existing
exam-code-style uppercase alphabet (excluding visually ambiguous characters)
and a decimal-only one-time secret. Both default to six characters/digits;
branch Gate settings allow each length to be configured from 6 through 12.
Parents see separately labeled code and secret, a visibility toggle, and a
combined `PICKUP:<code>:<secret>` QR. New low-entropy secrets use a
server-secret HMAC digest; existing SHA-256 credentials remain verifiable
until their normal expiry. Gate settings and this credential format use
forward-only migration V119.

Candidate examination access-code length is school-configurable from 6
through 12 with a six-character default. The issued lease stores its
original code length so changing policy does not invalidate already-issued
codes. Migration V120 adds the setting and lease metadata. Both migrations
are source-only in the current worktree and have not been executed against
any database. Security, sitting/tenant scope and one-time redemption
requirements remain unchanged.

## 21. Gate student-level self-dismissal and unified QR workflow

This extension is separate from CBT and preserves Gate arrival/departure
recording, existing pickup verification and the shared camera/HID
scanning architecture. A student ID card is an identifier only. Pickup
authorization remains a distinct collector workflow and still requires
staff verification and explicit release confirmation.

### 21.1 Authorization and precedence

- Branch Gate policy must explicitly enable self-dismissal and the
  relevant authorization method. Existing students receive no implicit
  authorization when the feature is introduced.
- When branch-wide pickup verification is disabled and the student-level
  self-dismissal feature is also disabled, preserve the existing standard
  Gate departure path: scan a valid active student card, then require
  authenticated staff to explicitly confirm departure. This is not a
  student-level self-dismissal grant. When pickup verification or the
  self-dismissal feature is enabled, require the applicable student-level
  authorization. Any explicit student-level restriction or suspension
  remains enforceable and cannot be bypassed by the standard branch mode.
- Parent/guardian enablement is an affirmative consent decision and does
  not require a second school approval. A linked parent/guardian may
  disable that consent. Parent access requires both the parent-portal
  permission and a verified student relationship.
- School staff with the resource-scoped
  `GATE_STUDENT_DISMISSAL_MANAGE` permission may approve, disable,
  revoke, suspend and reinstate a student's authorization. A later
  explicit school grant may supersede an earlier parent disable, but
  school restrictions and active suspension remain authoritative.
- An independent departure requires the branch policy, a current
  applicable authorization, student age/class eligibility, effective
  date, permitted weekday and local dismissal time window all to allow
  it. Expired or suspended authorization, disabled branch self-dismissal
  policy, missing consent/approval, invalid student/card, or the student
  not being on campus denies independent departure. The standard
  branch-wide no-pickup mode described above remains subject to explicit
  student restrictions, active-card validation, campus presence and
  staff confirmation. The backend makes the decision on final
  confirmation; a preview is informational only.
- Policy windows use the branch timezone, weekday numbers Monday=1
  through Sunday=7, inclusive effective end dates, and same-day windows
  whose start is inclusive and end is exclusive. Overlapping windows are
  rejected. Branch-local time is the policy clock; invalid schedule or
  timezone data fails closed.

### 21.2 Scan contracts and security boundary

The shared Gate scan workflow distinguishes:

1. **Active student-card token:** backend validates the opaque token,
   current organization/branch, card revocation state and active student
   membership; then returns student identity/photo and the current
   dismissal preview. Only an allowed preview can proceed to explicit
   staff confirmation, which revalidates the policy and records the
   departure.
2. **Legacy `GATE:<studentId>` reference:** lookup-only for compatibility.
   It may identify an in-scope student but returns
   `STUDENT_CARD_REQUIRED` and can never authorize confirmation.
3. **Pickup QR:** recognized as the existing `PICKUP:<code>:<secret>`
   contract and passed through existing pickup credential validation.
   It identifies the associated student/collector but does not release
   the student by itself. Existing verification and explicit release
   confirmation remain required.

The response must show student name, class/grade, profile photo, scan
type and a clear decision/explanation. Unknown or invalid identifiers
must not expose any student profile. Raw card tokens and one-time pickup
secrets must not appear in logs, decision snapshots or audit messages.
Tenant/branch isolation and staff permissions are enforced server-side.

Final dismissal confirmation locks/revalidates the branch policy,
student, card and authorization state before writing the movement.
Card lookup and lock ordering must remain compatible with card issuance
to prevent stale-card acceptance and lock-order deadlocks. Duplicate or
rapid scans must not create repeated departures; audit snapshots retain
the decision context without retaining credentials.

### 21.3 API and persistence

The Gate API includes preview and final confirmation endpoints,
student-photo retrieval, parent authorization read/update, staff
authorization read/update, suspension/reinstatement/history, and
branch dismissal-policy read/update:

- `POST /gate/dismissals/preview`
- `POST /gate/dismissals/confirm`
- `GET /gate/dismissals/students/{studentId}/photo`
- `GET/PUT /parents/me/gate/children/{studentId}/dismissal-authorization`
- `GET/PUT /gate/students/{studentId}/dismissal-authorization`
- `POST /gate/students/{studentId}/dismissal-authorization/suspend`
- `POST /gate/students/{studentId}/dismissal-authorization/reinstate`
- `GET/PUT /gate/settings/{branchId}/dismissal-policy`

Preview accepts an untrusted scan payload and returns the classified QR
type, scoped student identity/photo when lookup succeeds, and the current
typed policy decision. Confirmation accepts only a valid opaque active
student-card token and returns the final decision/recorded movement
status. Neither response contains a pickup secret or raw card credential.
Parent authorization state includes parent consent, school decision,
suspension, branch policy/timezone, whether branch pickup verification
is required, effective decision and audit history; staff reads use the
same effective state and resource-scoped authorization.
Pickup QR continues to use the existing pickup verification contract and
must not be treated as a self-dismissal confirmation.

Dismissal policy, authorization, decision and suspension records are
separate from pickup credentials and CBT assessment data. V122 creates
the safe-off policy/domain tables; V123 adds management permission and
Gate movement decision linkage/constraints. Both migrations are
source-only and must be applied only through the separately approved
deployment process. Existing Gate departure APIs fail closed rather
than bypassing the explicit new decision/confirmation path. Arrival
behavior and pickup release remain separate. Schedule-window overlap is
rejected both by service validation and a database exclusion constraint;
the composite organization/branch authorization key supports a scoped
Gate-event foreign key. Its authorization reference is nullable for a
standard staff-confirmed departure under the branch's no-pickup policy;
that event still records the backend decision snapshot.

### 21.4 Implementation evidence and remaining gates

The backend Gate/dismissal package tests pass after the latest policy
and compatibility changes. Web Gate, student-safety and parent child
safety tests pass (39 tests); frontend typecheck and production build
pass. Mobile Android host tests pass, and
`:androidApp:assembleDebug` compiles the changed Compose screens.
`:shared:checkEndpointContract` passes 368 rules with a pending-contract
allowlist for routes omitted from the static OpenAPI snapshots. The
derived `openapi.json`/`openapi.yaml` still need a separately verified
refresh; the allowlist is not evidence that those snapshots are current.
Web and mobile retain the existing scanner coordinator and camera/HID
adapters; platform-specific camera implementations are retained. The
Gate scanner acceptance plan contains the new policy and unified-QR
cases.

Do not treat passing automated tests as physical scanner acceptance.
USB/Bluetooth HID tests remain **NOT TESTED** until run on recorded
devices, operating systems, app/browser versions and scanner firmware.
No database migration has been executed by this implementation work.

### 21.5 Implementation touchpoints

Backend workflow and security changes are centered in:

- `modules/gate/service/StudentDismissalService.java` and
  `StudentDismissalPolicyEvaluator.java`;
- `modules/gate/service/StudentIdCardService.java`,
  `modules/gate/service/GateService.java` and the lock-aware Gate/card
  repositories;
- `modules/gate/controller/GateController.java` and
  `ParentGateController.java`, with request/response DTOs under
  `modules/gate/dto/`;
- the existing common `AuthorizationService.java` for the resource-scoped
  management permission;
- `db/migration/V122__student_level_dismissal_policy.sql` and
  `V123__gate_student_dismissal_workflows.sql`.

Web workflow integration uses
`school-os-frontend/src/features/gate/gate-page.tsx`,
`school-os-frontend/src/features/gate/student-safety-page.tsx`,
`school-os-frontend/src/features/parents/child-safety-page.tsx`, the
Gate API client and existing shared scanning controls. Mobile integration
remains in the existing Gate screen/ViewModel/API and camera/HID
adapters; no second scanner architecture is introduced. Focused backend,
web, mobile and migration-contract tests are kept with their respective
modules, while Section 6 of the scanner acceptance plan records physical
and cross-platform functional cases.
