# Contract sync (School_MGT_OpenAPI_V8)

`openapi/openapi.yaml` is now `School_MGT_OpenAPI.yaml`. Only school endpoints (`/{schoolSlug}/api/v1/...`) are generated.
Platform-admin paths (`/api/v1/admin/**`) are skipped by `scripts/prepare-openapi.mjs` until their own client is built.

## What changed in the contract, and what was done
| Change | Frontend fix |
|---|---|
| Pages are `{ content, page: { size, number, totalElements, totalPages } }` (backend uses VIA_DTO) | `Pagination` takes `meta={data.page}`; 4 list screens updated. Old flat reads were wrong at runtime too. |
| `ClassSectionSubjectResponse` is flat (`subjectName`, `teacherName`, no code) | Section "Subjects & teachers" dialog rewritten. |
| `OrganizationRegistrationRequest.schoolSlug` is required (and `ownerOtherNames`) | Register form has a school address field (suggested from the name, 409 shown on the field). |
| `ReportCardResponse.classSection` is `{ id }` only, `studentProfile` has no `otherNames` | Class name is resolved from the sections list; PDF no longer reads `classSection.name`. |
| `/grading/scores/upload` and `/grading/scores/subject/upload` are labelled JSON but are multipart | Corrected in the derived spec (self-disabling). |
| New operations not yet in screens | See "Still to wire" below. |

## Needs a backend change
- `ReportCardResponse.ClassSectionSummary` should carry the class and section name. Parents cannot list sections, so their report card has no class line until it does.
- Not in the backend zip or the spec yet: `POST .../reactivate` (classes, sections, subjects, sessions), `includeArchived` on those lists, and the term/result status rules from `decisions_backend*.py`. The frontend does not call them.
- Spec lists `GET /notifications/template-variables`, `GET /notifications/broadcasts`, `GET /notifications/broadcasts/{id}` but the backend zip has no such controller methods.


## V2 additions
- `GET /public/config` returns `{ recaptchaEnabled, recaptchaSiteKey }`. `src/lib/recaptcha.ts` reads it once per school (and once before any school exists, for registration), loads reCAPTCHA v3, and makes a fresh token per attempt for login, registration and forgot-password.
- Register and forgot-password declare `recaptchaToken` as required (min length 1). When the backend says the check is off, the app sends the placeholder `recaptcha-not-required`. **Verify the backend accepts that.**
- New forgot-password and reset-password screens (`/{school}/forgot-password`, `/{school}/reset-password?token=`).
- Grade scales: list, create, edit and delete under Scores & grading, gated on `GRADE_SCALE_VIEW` / `GRADE_SCALE_MANAGE` (listed in `reference/extra-permissions.json` until their migration is copied into `reference/`).

## Stable operation names
Springdoc numbers duplicate operation names in code order, so adding one endpoint renamed unrelated hooks. `scripts/prepare-openapi.mjs` now names every shared operation after its controller (`updateRole`, `deleteAttendance`). Existing imports were rewritten once.

## Bug fixed: branch header lost on navigation
`scope.setSlug()` cleared the branch on every route change, so the first request on a new page went out with no `X-Active-Branch`. Users and Parents (branch-only endpoints) failed, and class sections came back empty. Re-applying the same school no longer touches the branch.

## Phase 3 screens
Attendance, Scores & grading (enter scores, assessment setup, grade scale), Fees, Bills, Payments & receipts, Financial reports, Announcements, Messages, Notifications.

## Spec vs runtime differences handled in the derived spec
- `SubjectAssessmentsResponse.assessments` items are `{ id, name, maxScore, weightPercentage, sequence }` (the export merged them with the request-side `Item`).
- `AssessmentConfigResponse` carries `termName`, `subjectName`, `className`.
- Both Excel score uploads are `multipart/form-data`.

## Still open / to confirm on the backend
- Payments: reverse and refund take the transaction id (the same id the transactions list returns).
- Messages only reach a user whose *first* role matches the audience role.
- Announcement and message lists are not filtered by status or audience server-side.
- `GET /notifications/template-variables`, `/broadcasts`, `/broadcasts/{id}` and the two notification delete endpoints are in the spec but not in the backend zip. Broadcast history hides itself if the call fails.
- Not yet in the UI: `POST /grading/scores` (single score) and `DELETE /grading/scores/{id}` (the grid covers entry), `/attendance/sync` (offline queue), the library and reports modules (Phase 4).


## V3 to V8 (this round)
- **Missed attendance** uses `MissedAttendanceResponse` (student name, admission number, class section name).
- **Report cards** read `classSection.className` and `sectionName` from the response, so parents get a class line without needing permission to list sections.
- **Alerts**: the server now decides which alerts are yours from your own roles. The app no longer sends `role`, and the "Alerts for" picker is gone. (The cause of "Notification access denied" was the list using a client-chosen role while mark-read used your real roles. Fixed in the backend patch.)
- **News** is the old Announcements screen (`/communication/news`), matching the mobile app. The API path is still `/communication/announcements`.
- **Announcements** (`/communication/broadcasts`) is the new screen for the backend's broadcasts: drafts, send now, schedule, queued delivery, per-recipient report, retry, attachments, placeholders. It follows `PENDING`/`PROCESSING` every 5 seconds and stops on any final status.
- Operation names are generated stably, and the two derived-spec corrections that the backend now makes itself (`AssessmentItemResponse`, config names) switch themselves off.

## Announcements: how recipients are built
The server matches `ROLE:<role>:EMAIL|PHONE|IN_APP`, `ROLE:ALL_<kind>`, `USER_ID_EMAIL|PHONE:<id>`, a raw email or a raw phone. The suffix must fit the channel, so the form builds tokens from the chosen channel and never lets anyone type them. `src/features/communication/broadcast-model.ts` holds this and is unit tested.

## Backend patch (adopted in V10)
Archive and reactivate (classes, sections, subjects, sessions, `includeArchived`) are in the V10 contract and wired, see "V10, Phase 1" below.

## Not built yet
Support tickets (`/support/tickets`), library, reports and audit logs (Phase 4), single-score create/delete, offline attendance sync.


## V10, Phase 1: archive and reactivate
`openapi/openapi.yaml` is `School_MGT_OpenAPI_V10` (215 school and public operations, admin skipped).
- **Signature change:** `useListClasses`, `useListSections`, `useListSubjects`, `useListSessions` and `useListTerms` take `params` (`{ includeArchived }`) before `options`. `useListTerms(sessionId, params, options)`.
- **Show archived:** a switch on Classes & sections, Subjects and Sessions & terms (it also applies to the terms list). Off by default, so pickers and every other screen see active items only.
- **Reactivate:** `POST .../reactivate` for classes, sections, subjects and sessions, as a row action on archived rows. Sessions ask for confirmation.
- **Delete term:** `DELETE /academic-sessions/terms/{id}`, needs `TERM_DELETE`, with a confirmation.
- **Permission for reactivate:** the contract names none; the action is offered with the update permission of that item. Confirm against the backend.
- **Permission catalogue:** `scripts/generate-permissions.mjs` reads only `INSERT INTO permissions` statements. Before this, look-alike tuples in other tables (`CHECK (priority IN ('LOW', ...))`) became fake permissions.
- **Renamed operation:** support ticket attachment upload is `uploadSupportTicket` (it shared `upload` with the assets controller).
- **Not done:** `GET /academic-sessions/{id}` is generated and left for the single-read clean-up phase. The support ticket screen is Phase 3.

## V10, Phase 2: branding, legal and public pages
- **Logo** (Organization settings, "Names & documents"): choose an image, then `POST /assets?category=LOGO` (multipart, needs `ASSET_UPLOAD`) followed by `PUT /branding/logo {assetId}` (needs `BRANDING_MANAGE`). `DELETE /branding/logo` removes it (the asset file stays; deleting assets is Phase 7). `GET /branding` supplies the file details. `POST /assets` was pulled forward from Phase 7 for this.
- **Showing the logo:** the sign-in pages, public pages and sidebar use the public `GET /auth/branding/logo` address in an `<img>`. It is listed in `PUBLIC_PATHS` so no token or branch is added. The settings preview uses `GET /branding/logo` through the signed-in client, read as a blob (the generated type says `string`, which is wrong for a file). A logo set in the older `brandingConfig.assets.logo` text still wins in the sidebar.
- **Legal agreements** (`/{school}/legal`, `LEGAL_VIEW` or `LEGAL_ACCEPT`): `GET /legal/requirements`, `POST /legal/acceptances {versionId}`, `GET /legal/acceptances` (history, `LEGAL_VIEW`), `POST /legal/data-requests`.
- **Acceptance prompt:** a dialog appears when a requirement has `canAccept` and is not `accepted`. "Remind me later" hides it for the browser session so nobody is locked out. The text comes from `GET /public/legal/documents/{key}?version=<versionLabel>`.
- **Public pages** (no sign-in): `/{school}/policies`, `/{school}/policies/{key}`, `/{school}/privacy-request`, and the same three without a school at `/policies`, `/policies/{key}`, `/privacy-request`. They use `GET /public/legal/documents`, `GET /public/legal/documents/{key}` and `POST /public/legal/data-requests`. Links sit under every sign-in and registration form.
- **Document text** is rendered by `rich-text.tsx` (headings, lists, quotes, bold, italics, code, http/mailto links). It builds React elements only, and HTML documents are reduced to text. No markdown library was added.
- **Assumptions to confirm:** the `version` query is the version label; `format` is MARKDOWN, HTML or plain text; the file limit (2 MB, PNG/JPG/WebP/SVG) is a client-side guess and the server decides.

## V10, Phase 3: support tickets
- **Screens:** `/{school}/support` (list) and `/{school}/support/{ticketId}` (ticket). Menu entry "Support" under a new "Help" group, shown with any of `SUPPORT_TICKET_CREATE`, `SUPPORT_TICKET_VIEW_OWN`, `SUPPORT_TICKET_VIEW`. This replaces the placeholder removed in Phase 1.
- **Operations (7):** `GET /support/tickets` (filters: status, category, priority, createdFrom, createdTo, q; `pageable` sorted `createdAt,desc`), `POST /support/tickets`, `GET /support/tickets/{id}`, `POST /support/tickets/{id}/messages` (operation `reply`), `POST /support/tickets/{id}/reopen`, `POST /support/tickets/{id}/attachments` (multipart `file`, optional `messageId`), `GET /support/tickets/{id}/attachments/{attachmentId}` (file bytes, read as a blob).
- **Permissions:** create needs `SUPPORT_TICKET_CREATE`; listing and reading need `SUPPORT_TICKET_VIEW` or `SUPPORT_TICKET_VIEW_OWN` (the list is not requested for someone with only create); replying and attaching need `SUPPORT_TICKET_REPLY`; reopening needs `SUPPORT_TICKET_REOPEN`.
- **Rules the screen follows:** the school side has no "close" or "resolve" operation (platform support does that), so the only status action is Reopen, offered on RESOLVED or CLOSED tickets with a required reason (max 1000). Replies are offered on every other status (max 10,000). Messages marked `internal` are never shown.
- **Attachments:** files are sent after the ticket or reply is saved, one at a time, so one refused file never undoes the ticket. For a reply, the file is attached to the new message when it can be identified for certain (exactly one new message came back), otherwise to the ticket. No client-side size or type limit is applied; the server's message is shown.
- **New ticket:** the campus defaults to the active branch and can be set to "Whole school" (no `branchId`).
- **Assumptions to confirm:** the reply is allowed only while a ticket is not resolved or closed (the spec does not say); the `sort` property `createdAt` is accepted by the list endpoint.

## V10, Phase 4: library
- **Screen:** `/{school}/library`, menu entry "Library" (it was a placeholder), shown with `BOOK_VIEW` or `LIBRARY_REPORT_VIEW`. Tabs: Books and Loans (`BOOK_VIEW`), Report (`LIBRARY_REPORT_VIEW`).
- **Wired (9 of the 10 operations):** `GET /library/books` (`page`, `size`, `includeArchived`; these are plain query parameters, not `pageable`), `GET /library/books/{id}` (the details dialog reads the book fresh), `POST /library/books`, `PUT /library/books/{id}` (the whole record is sent), `POST /library/books/{id}/archive`, `POST /library/books/{id}/issue`, `GET /library/loans` (`page`, `size`), `POST /library/loans/{id}/return`, `GET /library/reports`.
- **Not wired on purpose:** `DELETE /library/books/{id}` (`archiveLibrary`) does the same job as `POST /library/books/{id}/archive`, so the screen uses the explicit one. Phase 8 decides whether to keep the alternate.
- **Permissions (assumed, the spec lists none):** add `BOOK_CREATE`, edit `BOOK_UPDATE`, archive `BOOK_DELETE`, lend `BOOK_ISSUE`, return `BOOK_RETURN`, report `LIBRARY_REPORT_VIEW`; lists and reads `BOOK_VIEW`.
- **Rules the screen follows:** a book can be lent only while it is not archived and has a copy in; archived books show only under "Show archived" and have no actions (there is no un-archive operation); a loan is "Overdue" when it is still out and its due date is before today (browser calendar); returning is offered only on loans still out.
- **Lending:** the borrower is a student (`STUDENT_VIEW` needed to search) or a staff member (`USER_VIEW` needed); with neither permission the dialog explains that. The due date is optional and may not be in the past.
- **Limits:** the book list has no search or sort parameters in the contract, so none is offered. Loans cannot be filtered by status or book either.
- **Assumptions to confirm:** the permission mapping above; that the report counts the active branch (the page says so).

## V10, Phase 5: report jobs and audit history
- **Screens:** `/{school}/reports` (`REPORT_VIEW`) and `/{school}/audit` (`AUDIT_LOG_VIEW`). Both were placeholders in the "Library & insights" menu group.
- **Wired (6 operations):** `GET /reports/jobs` (`page`, `size`), `POST /reports/jobs`, `GET /reports/jobs/{id}`, `GET /reports/jobs/{id}/print`, `GET /reports/jobs/{id}/export`, `GET /audit/logs` (`action`, `entityType`, `from`, `to`, `page`, `size`).
- **Requesting a report:** `reportType` is required text and `parameters` is optional text. The contract lists no set of report types and no format for parameters, so the form has two plain boxes and sends them as typed (empty parameters are left out). Once the backend's list of types is known, the box can become a list.
- **Status:** QUEUED, COMPLETED, FAILED are shown as Queued, Ready, Failed. The list and the details dialog check again every 5 seconds while something is queued.
- **Print and export:** offered only on a finished (COMPLETED) job, with `REPORT_PRINT` and `REPORT_EXPORT`. Export is saved as a file (the server's file name is used when it sends one). The contract does not say what print returns: a PDF opens in a new tab (saved instead if the browser blocks the tab); any other type is saved as a file, never opened inside the app.
- **Audit filters:** action and record type are plain text (no list of values in the contract). "From" starts at midnight and "To" ends at 23:59:59.999 of the chosen day, in the browser's time zone. A start after the end is refused on the screen.
- **Audit people:** the log carries only IDs (`actorId`, `entityId`), so the table shows the first 8 characters and the details dialog shows the whole ID. Details are laid out as JSON when they are JSON.
- **Permissions (assumed, the spec lists none):** list and read `REPORT_VIEW`; request `REPORT_GENERATE`; print `REPORT_PRINT`; export `REPORT_EXPORT`; audit `AUDIT_LOG_VIEW`.
- **Assumptions to confirm:** the permission mapping; that print and export are allowed only for COMPLETED jobs; that report jobs and audit entries follow the active branch.

## V10, Phase 6a: report cards (finalize a term, correct a result)
- **Where:** the existing Report cards screen (`/{school}/report-cards`). No new menu entry.
- **Wired (2 operations):** `POST /report-card/results/finalize` and `PATCH /report-card/results/{resultId}/override`.
- **Finalize term results:** a button under "Generate class results", shown with `RESULT_PUBLISH` and a chosen term. It asks for confirmation, then sends the chosen term's ID as the whole request body (a JSON string).
- **Assumption to confirm (important):** the contract gives this operation a bare UUID body and no description. The screen sends the **term ID**, because generating results takes class plus term and this takes one value. If the backend expects something else (for example a class section), the call will be refused and the screen shows the server's message; tell me and I will change what is sent. The class selected on the screen is not used.
- **Correct this result:** a "Correction" card under Publishing, shown with `RESULT_OVERRIDE` once a report card is open. Fields: total score and average score (required, numbers 0 or more), position (whole number from 1, optional), teacher's and principal's remarks (optional), and a reason (required). The form starts from the current report card. Empty optional boxes are not sent, so a remark cannot be cleared from this screen.
- **Not restricted by status:** the correction is offered on draft and finalized results alike; the server decides what it accepts.
- **Permissions:** override `RESULT_OVERRIDE` (the code exists in the catalogue; the contract does not list one for the operation); finalize `RESULT_PUBLISH`.

## V10, Phase 6b: grading scores (remove a score, save one student)
- **Where:** the existing Scores & grading screen, "Enter scores" tab. No new menu entry.
- **Wired (2 operations):** `DELETE /grading/scores/{id}` and `POST /grading/scores/subject` (one student, several assessments).
- **Remove a score:** a small bin button beside a saved score that is **not yet submitted**, shown with `SCORE_DELETE` while the term is open. It asks for confirmation, then deletes; the box is empty again. Submitted scores have no remove button (they are changed with a reason through the existing override).
- **Save one student:** every row with unsaved changes gets its own Save button (disabled while one of its boxes is above the maximum). It sends only that student's changed boxes as `{classSectionId, subjectId, termId, studentProfileId, scores[]}`. The "Save scores" button at the top still saves the whole class in one request (`/grading/scores/subject/batch`).
- **Not wired on purpose (decided in Phase 8):** `POST /grading/scores` (`createScoreLifecycle`, one score) and `GET /grading/scores` (`listExisting`, one assessment of a class). The grid already enters scores (batch, or one student) and already reads the saved ones (`GET /grading/scores/subject`), so these would duplicate it.
- **Permissions (assumed, the spec lists none):** remove `SCORE_DELETE`; row save needs `SCORE_CREATE`, like the whole-class save.
- **Assumption to confirm:** the server accepts a delete only for a score that is not submitted; if it refuses for another reason the screen shows the server's message.

## V10, Phase 6c: notification delivery settings
- **Where:** Notifications screen, new tab "Delivery settings", shown with `NOTIFICATION_MANAGE` (assumed; the spec lists no permission).
- **Wired (3 operations):** `GET /notifications/settings/{group}`, `POST /notifications/settings` (`{settingGroup, configurations}`), `POST /notifications/test/email`.
- **The contract names no groups and no keys:** the group is a free text path value and the settings are a plain text-to-text map. So the screen asks for the group name, loads what is saved, and lets the person change values or add settings. No group or setting name is invented by the app.
- **Only changes are sent:** saved values are never sent back as they came, so a hidden or masked value (for example a password shown as stars) cannot be overwritten by accident. A new setting needs a name and may not repeat a listed one. At least one change is needed to save (the contract requires at least one setting).
- **Secret-looking names** (password, pass, secret, token, api key, credential, private) are shown as hidden fields. This is a guess from the name only.
- **Test email:** sends no data; the server's reply text is shown on the screen.
- **Assumptions to confirm:** the permission; the group names to type (a dropdown can replace the text box once they are known); what the test email uses as its recipient.
- **Not wired, decided in Phase 8:** `POST /attendance/sync`. It takes one mark with an operation ID (so a repeat is ignored) and an expected revision (conflict detection), and answers with an outcome text the contract does not list. That is the shape of the mobile app's offline queue. The web registers save directly (`/attendance/daily`, `/attendance/subject`) and correct a record with `PUT`, so there is nothing for the web to queue. Building it would mean inventing an offline queue and guessing the outcome values.

## V10, Phase 7: files (assets)
- **Where:** new screen `/{school}/files` ("Files", Administration group). `POST /assets` was wired earlier for the logo (Phase 2); it is now also the upload on this screen.
- **Wired (5 operations):** `GET /assets` (`category`, `q`, `pageable`), `GET /assets/{assetId}`, `GET /assets/{assetId}/content` (`inline`), `GET /assets/usage`, `DELETE /assets/{assetId}`.
- **List:** search by name (`q`, after a short pause) and a category filter, 20 per page, in the order the server returns. No sort is sent because the contract does not name sortable fields.
- **Storage:** a bar of `usedBytes` of `limitBytes`; it turns amber at 75% and red at 90%. If the server gives no limit only the used size is shown, and if the call fails the card is simply left out.
- **Upload:** file, category (default `DOCUMENT`, as in the contract) and an optional name. The server decides what it accepts; the screen does not guess at size or type limits.
- **Details:** a fresh `GET /assets/{id}` with name, file name, category, type, size, date, uploader and SHA-256. Pictures get a preview loaded with the person's own sign-in as a blob (`content?inline=true`); other types have no preview. Download saves the file under its own file name.
- **Delete:** a confirmation first. The school logo (`schoolLogo: true`) has no delete in the list or the details, with a note.
- **Permissions (assumed, the contract lists no view code for assets):** the menu entry shows with `ASSET_UPLOAD` or `ASSET_DELETE`; upload needs `ASSET_UPLOAD`, delete needs `ASSET_DELETE`. Someone with only `BRANDING_MANAGE` does not see the screen.
- **Assumptions to confirm:** the permission mapping; that deleting the school logo should be blocked here (the server may allow it or refuse it itself); that the list needs no permission beyond being signed in.

## V10, Phase 8: clean-up of the remaining operations
Every V10 school operation was checked against the screens. What is left, and why.

**Wired (1 operation):** `GET /parents/{parentId}/has-children`. In a parent's "Linked students" dialog, when this branch shows no students, the screen asks once whether the parent is linked anywhere. If yes, the empty message says the parent is linked to students in another branch. It is never asked while students are listed. Assumption to confirm: the answer covers all branches (the list is branch-only).

**Already used, by path instead of the generated hook (no change needed):** `GET /reports/jobs/{id}/export`, `GET /attendance/report/export`, `GET /students/templates/download`, `GET /grading/templates/download`, `GET /grading/templates/subject/download`, `GET /finance/transactions/{id}/receipt/print`, `GET /notifications/broadcasts/{id}/attachments/{attachmentId}`, `GET /auth/branding/logo`. These return files, so they go through `downloadFile` / blob requests.

**Not wired on purpose (the screens already get this data from other calls, so a second request would only add load and a second place to go stale):** `GET /academic-sessions/{id}`, `GET /roles/{id}`, `GET /branches/{id}`, `GET /grade-scales/{id}`, `GET /communication/announcements/{id}`, `GET /organizations/settings`, `GET /users/{id}/branch`, `PUT /users/{id}/branch`, `PUT /users/{id}/organization`, `GET /public/legal/documents`. Wiring any of them later is a small change if a screen needs data the list does not give.
- `DELETE /library/books/{id}`: another route to the same archive as `POST /library/books/{id}/archive`, which is already used.
- `POST /grading/scores`, `GET /grading/scores`: see Phase 6b. `POST /attendance/sync`: see Phase 6c.
- `POST /finance/webhooks/paystack`: called by Paystack's servers, never by the browser. `GET /robots.txt`: for search engines. Neither belongs in the app.

## V10, Phase 9: permission codes checked against the permission matrix
Source: `schoolos-permission-matrix.xlsx` (kept as `reference/permission-matrix.csv`: every endpoint, the codes it needs, and whether it is school-wide only). The matrix lists what the backend actually checks, so where it differs from an earlier guess the matrix wins. Screens that already matched were left alone.

**Catalogue:** `ASSET_VIEW` was missing from `codes.ts` because the generator's pattern stopped at the apostrophe in "school''s" in V45. Fixed in `scripts/generate-permissions.mjs`, and `codes.ts` regenerated (now 144 codes, equal to the matrix).

**Menu / route rules** (now the same as the matrix's "Module visibility" sheet): Sessions `ACADEMIC_SESSION_VIEW` only; Classes `CLASS_VIEW` only; Subjects `CLASS_VIEW` and `SUBJECT_VIEW`; Parents `USER_VIEW` and `PARENT_VIEW`; Attendance `ATTENDANCE_VIEW`; Grading `ASSESSMENT_VIEW`, `SCORE_VIEW` or `GRADE_SCALE_VIEW` (tabs follow the same codes); Fees `FEE_STRUCTURE_VIEW`; Bills `FEE_VIEW`; Payments `PAYMENT_VIEW`; Financial reports `FINANCIAL_REPORT_VIEW`; Messages `MESSAGE_VIEW`; Announcements `NOTIFICATION_VIEW` and one of `ANNOUNCEMENT_VIEW` / `ANNOUNCEMENT_PUBLISH`; Roles `ROLE_VIEW`; Files `ASSET_VIEW`.

**Actions that need more than the code the screen used to check:**
- New subject: `SUBJECT_CREATE` and `CLASS_CREATE`. Edit subject: `SUBJECT_UPDATE` and `CLASS_UPDATE`.
- New section: `CLASS_SECTION_CREATE` and `CLASS_CREATE`. Edit section: `CLASS_SECTION_UPDATE` and `CLASS_UPDATE`. Add/change a section's subjects: `CURRICULUM_MANAGE` and `CLASS_CREATE`.
- Transfer a student: `STUDENT_UPDATE` and `STUDENT_CREATE`.
- Report cards, finalize / return to draft: `RESULT_PUBLISH` or `RESULT_UPDATE` (the screen used a `RESULT_UNPUBLISH` code that no endpoint checks).
- Delivery settings: shown with `NOTIFICATION_VIEW` + `ANNOUNCEMENT_VIEW`; saving and the test email need `ANNOUNCEMENT_PUBLISH` (without it the settings are read-only). This replaces the `NOTIFICATION_MANAGE` guess from Phase 6c.
- Score spreadsheet button: `SCORE_UPLOAD` (the template download only accepts that).
- Editing a role is school-wide only: the screen now uses `hasSchoolWide('ROLE_UPDATE')`, so a campus-only role does not show Edit.

**Not changed, and why:** lists that fill pickers (classes, students, users) still load for whoever opens the page; the server answers 403 where the code is missing. Hiding every picker by permission is a larger change and was left out.

## Phase 10: first-time setup guide

A guided walk-through that takes a new school owner from an empty school to one that works. Code: `src/features/onboarding/`.

**Who sees it:** anyone whose permissions cover at least 3 setup steps (`MIN_STEPS_TO_GUIDE`). Narrow users never see it and the guide makes no requests for them.

**Where:** a "Setup guide n/m" button (bottom of the screen) opening a side panel; a coach hint at the top of the screen that belongs to the current step (it also points at the real button for 6 seconds); a "Setup guide" entry in the account menu to bring it back after "Hide guide".

**Welcome dialog:** shown once, on the dashboard, only when the school has no academic session yet. "Start the guide" opens the panel and goes to the first step; "Not now" is remembered.

**Steps (core, in order):** academic session, terms, classes, sections, subjects, a role with permissions, a staff member, give the role to the staff member. **Optional:** check what they can see, curriculum, grade scale, assessments, students, fees, school identity.

**Detected from data, not asked:** sessions, terms (of the current/picked session), classes, sections, subjects, a non-system role that has permissions, staff other than the signed-in owner, a staff member with a role, grade scales. Steps that cannot be detected (e.g. "check what they can see") are marked with "I've done this".

**Remembered per browser:** `localStorage['aula:guide:<school>:<user>']` holds marked-done, skipped, hidden, welcomed.

**Assumption to confirm:** the staff list (`GET /staff`) does not include the signed-in owner. If it does, the "add a staff member" step ticks early; adjust `otherStaff` in `onboarding-model.ts`.

## Phase 11: no default school; a front door

The app no longer assumes any school. `VITE_DEFAULT_SCHOOL_SLUG` was removed (it is ignored if still present in a `.env`).

- **"/"** shows **Find your school** (`features/auth/school-picker.tsx`). People type the school's name or address, or paste a sign-in link; `parseSchoolAddress` turns it into the address (`"St. Mary's College"` and `https://host/st-marys-college/login` both give `st-marys-college`).
- **Existence check:** before going on, the picker calls `GET /{slug}/api/v1/public/config` (public). Only a 404 stops the person ("We couldn't find a school at ..."). Any other failure (network, 5xx) is not treated as "no such school"; the sign-in page reports it. **Assumption to confirm:** the backend answers 404 for an unknown school on that endpoint.
- **Schools used on this device** are listed on the front door (up to 5, `localStorage['aula:schools']`, addresses only), each with a "Forget" button. A school is added when someone signs in or restores a session in it, or registers it.
- **Sign-in page:** "Not your school? Change school" goes back to the front door.
- The address in the URL is still how the API finds the school (`/{school}/api/v1/...`); people just no longer have to type it.
