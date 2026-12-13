/* Module guides A: dashboard, students, parents, children, staff, sessions, classes, subjects. */
(function () {
  'use strict';

  DOCS.add({
    slug: 'module-dashboard',
    title: 'Dashboard',
    group: 'modules',
    order: 1,
    summary: 'The landing screen after sign-in: branch context and headline counts for staff, or a relationship-scoped family snapshot for parents. A separate organization overview covers the whole school.',
    evidence: 'Verified in dashboard-page.tsx, app-shell.tsx and organization-dashboard-page.tsx',
    body: `
<p class="lead">The dashboard is the one signed-in screen every account can open. It is a starting point, not a report: staff see where they are, what they can reach and which assignments are active; guardians see a school-wide family snapshot built only from their own linked children.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Area</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Overview</strong></td><td>Dashboard</td><td><code>/{schoolSlug}</code></td></tr>
    <tr><td><strong>Overview</strong></td><td>Organization overview</td><td><code>/{schoolSlug}/organization-overview</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>Any signed-in account can open the dashboard; no single permission code is required. Staff content depends on the branches and roles assigned to you. The parent version is selected by <code>PARENT_PORTAL_VIEW</code>; <code>ACADEMIC_SESSION_VIEW</code> fills the current session and active term banner, and <code>GET /parents/me/children/summary</code> supplies only children linked to that guardian account.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>A school account that can sign in.</li>
  <li>At least one role assignment for the area you want to work in. Without one, the page still opens but most destinations are absent.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Element</th><th>What it shows</th></tr></thead>
  <tbody>
    <tr><td><strong>Greeting</strong></td><td>Your first name and the active branch.</td></tr>
    <tr><td><strong>Students</strong></td><td>Headline count of students in the active branch.</td></tr>
    <tr><td><strong>People with accounts</strong></td><td>Headline count of user accounts in the active branch.</td></tr>
    <tr><td><strong>Where to next</strong></td><td>Up to eight destinations your permissions open, grouped by navigation area.</td></tr>
    <tr><td><strong>Your access here</strong></td><td>Each role that applies in this branch, whether it is school-wide or branch-only, and how many permissions it carries.</td></tr>
    <tr><td><strong>Setup guide / coach banner</strong></td><td>Eligible administrators see a floating <strong>Setup guide</strong> (or <strong>Setup complete</strong>) button and, on a step's own screen, a banner with that step's title, <strong>Setup guide &middot; step n of m</strong>, the exact button to click and a <strong>Continue</strong> action when the step is done. Narrow roles see neither.</td></tr>
  </tbody>
</table>
</div>

<h3 id="parent-dashboard">Parent dashboard</h3>
<p>The parent view replaces school-wide counts and role tiles with relationship-scoped information:</p>
<ul>
  <li><strong>Current school calendar</strong> names the current session and active term with both start and end dates, plus the days left in the term.</li>
  <li><strong>Family at a glance</strong> totals only linked children: campuses, outstanding fees and average attendance.</li>
  <li><strong>Performance summary</strong> gives one row per child with position, published average, report term and session, teacher remark, attendance and fee status. A position is shown only when the report is finalized; otherwise it reads <em>Not available</em>.</li>
  <li><strong>Child cards</strong> show class teacher name and phone, campus, attendance present/absent counts, fee status and latest published average. A first-place result adds a small local ribbon celebration.</li>
</ul>
<p>If the new summary endpoint is unavailable during a rolling deploy, the dashboard falls back to the lightweight linked-children list; richer fields remain blank rather than showing data from another family.</p>

<figure>
  <img class="diagram" src="assets/screenshots/dashboard-admin.png" alt="School OS dashboard for the Greenfield Academy school owner showing headline counts, Where to next and Your access here">
  <figcaption><strong>Dashboard — school owner.</strong> Greenfield Academy dashboard for the school owner, with the headline counts, Where to next and Your access here sections.</figcaption>
</figure>

<figure>
  <img class="diagram" src="assets/screenshots/dashboard-parent.png" alt="Parent portal dashboard showing the calendar banner, family snapshot, performance summary and linked child cards">
  <figcaption><strong>Dashboard — parent.</strong> Parent portal dashboard showing the calendar banner, family snapshot, performance summary and enriched child cards.</figcaption>
</figure>

<h2 id="operations">What you can do</h2>
<ol class="steps">
  <li><strong>Confirm the branch.</strong><p>Read the branch name in the top bar. If it is not the campus you intend to work in, switch branches before opening anything else.</p></li>
  <li><strong>Follow a destination.</strong><p>Choose a card under <strong>Where to next</strong>. Only areas your permissions allow are offered.</p></li>
  <li><strong>Check your access.</strong><p>Under <strong>Your access here</strong>, read the role names and scopes. This is the quickest way to explain why a colleague sees a different menu.</p></li>
  <li><strong>For guardians, read the calendar first.</strong><p>The session and term dates frame every attendance and fee figure below.</p></li>
  <li><strong>Review each child's summary.</strong><p>Use the position, attendance and fee status to decide which detailed page to open. Only finalized reports carry a position.</p></li>
</ol>

<h3 id="organization-overview">Organization overview</h3>
<p>The separate <a href="#/module-organization-overview">Organization overview</a> is not the branch dashboard. It needs <code>ORGANIZATION_DASHBOARD_VIEW</code>, a grantable code seeded to the School Owner by <code>V64</code>. It shows organisation-wide counts, a students-by-campus view, recent terms and a "Needs attention" card. Ask an administrator to grant the code if the menu item is missing.</p>

<h2 id="states">Empty and restricted states</h2>
<ul>
  <li><em>Nothing is assigned to you in this branch yet</em> means you signed in correctly but hold no applicable role here. Ask a school administrator to assign one; switching branch may also reveal your assignments.</li>
  <li>Fewer cards under <strong>Where to next</strong> is normal for narrow roles. It is not a loading failure.</li>
</ul>

<h2 id="limits">Limits</h2>
<p>The dashboard does not change data and does not replace module reports. Staff counts are headline figures for the active branch; use <a href="#/module-students">Students</a> and <a href="#/module-reports">Reports</a> for detail, or <a href="#/module-organization-overview">Organization overview</a> for whole-school figures. Parent summary figures are limited to linked children and never include school-wide totals or staff aggregate results.</p>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/getting-started">Getting started</a> &mdash; the shell and first-day guidance.</li>
  <li><a href="#/access-scopes">Branches, roles and scopes</a> &mdash; why the page differs per person.</li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-students',
    title: 'Students',
    group: 'modules',
    order: 2,
    summary: 'Find, enroll and maintain student records, including enrollment into a session, term and class section, photos and ID cards.',
    evidence: 'Verified in students-page.tsx, enroll-dialog.tsx, student-detail-page.tsx, student-id-card-tools.tsx and V67/V68',
    body: `
<p class="lead">Students is the register of learners in the active branch. Enrollment ties a student to a session and term, and normally to a class section. The student record is the anchor for attendance, scores, results, bills and library loans.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>People</strong></td><td>Students</td><td><code>/{schoolSlug}/students</code></td></tr>
    <tr><td><strong>People</strong></td><td>Student record</td><td><code>/{schoolSlug}/students/{studentId}</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>Open the page and list students</td><td><code>STUDENT_VIEW</code></td></tr>
    <tr><td>Enroll a student or add one by hand</td><td><code>STUDENT_CREATE</code></td></tr>
    <tr><td>Edit details or transfer</td><td><code>STUDENT_UPDATE</code></td></tr>
    <tr><td>Archive a student</td><td><code>STUDENT_DELETE</code> (the action archives, it does not erase)</td></tr>
    <tr><td>Restore an archived student</td><td><code>STUDENT_UPDATE</code></td></tr>
    <tr><td>Upload or remove a student photo</td><td><code>ASSET_UPLOAD</code> plus <code>STUDENT_UPDATE</code> to upload; <code>STUDENT_UPDATE</code> to remove</td></tr>
    <tr><td>Export the list</td><td><code>STUDENT_EXPORT</code></td></tr>
  </tbody>
</table>
</div>
<p>All actions are limited to the assignment scope. A teacher limited to two sections may see only those students even though the permission is present.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>An academic session and an active term. Enrollment asks for both.</li>
  <li>A class section is strongly recommended. The enroll dialog allows it to be left empty so a student can be placed later, but attendance and scores need a section.</li>
  <li>For bulk enrollment, the session and terms must already exist.</li>
</ul>

<div class="callout note">
  <p class="callout-title">Admission numbers</p>
  <p>The school can let the system allocate admission numbers or require them by hand. If the field is read-only, the organisation setting controls it; ask an administrator rather than inventing a number.</p>
</div>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Search and filters</strong> narrow the list by the student details your school records.</li>
  <li><strong>Enroll student</strong> opens the enrollment form. <strong>Bulk upload</strong> accepts a prepared file and starts from its template.</li>
  <li><strong>Rows</strong> open the student record, where details, enrollment history and guardians are managed.</li>
  <li><strong>Row menu</strong> offers the actions your permissions allow, such as editing or transferring.</li>
  <li><strong>Empty states</strong> distinguish no students yet from no rows matching the current search.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/students-list.png" alt="Students page showing the search, filters and enrolled student rows in Greenfield Academy">
  <figcaption><strong>Students list.</strong> Students list in Greenfield Academy with the search, filters and active student rows.</figcaption>
</figure>

<h2 id="enroll">Enroll a student</h2>
<ol class="steps">
  <li><strong>Choose Enroll student.</strong><p>The form opens on the Students page.</p></li>
  <li><strong>Enter the student's details.</strong><p>Provide the identity and contact information your school collects. Any fields configured under <a href="#/module-custom-fields">Custom fields</a> appear under <strong>Additional information</strong>.</p></li>
  <li><strong>Choose the session and term.</strong><p>These decide which academic year and term the enrollment belongs to. A student cannot be enrolled without them.</p></li>
  <li><strong>Choose a class section.</strong><p>Pick the section for this session. You may leave it empty and place the student later, but do not do so if attendance or scores are about to start.</p></li>
  <li><strong>Save.</strong><p>The student appears in the list and in the section's roster. The record now has an enrollment history entry for this session and term.</p></li>
</ol>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field group</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Student identity</td><td>Yes</td><td>Name and the identifiers your school uses. Admission number may be generated by the system.</td></tr>
    <tr><td>Session</td><td>Yes</td><td>Must exist and belong to the school. The current session is normally the correct choice.</td></tr>
    <tr><td>Term</td><td>Yes</td><td>Must belong to the chosen session and still accept enrollment (not archived).</td></tr>
    <tr><td>Class section</td><td>Optional</td><td>Must belong to the chosen session. Changing it later is a placement change, not a new enrollment.</td></tr>
    <tr><td>Guardian link</td><td>Optional at enrollment</td><td>Parents are usually linked from <a href="#/module-parents">Parents &amp; guardians</a> or from the student record.</td></tr>
    <tr><td>Additional information</td><td>Depends</td><td>Custom fields configured by the school.</td></tr>
  </tbody>
</table>
</div>

<h2 id="operations">Other operations</h2>
<h3 id="find">Find and filter</h3>
<p>Type in the search box to narrow by name or identifier, then use the filters. Clearing the search restores the full list. Pagination moves through large result sets without changing filters.</p>
<h3 id="record">Open a student record</h3>
<p>Select a row to see the student's details, enrollment history and linked guardians. The record is the place to check which section the student is in for the current session.</p>
<h3 id="transfer">Transfer or re-place a student</h3>
<p>Use the row menu or the student record to move the student to another section. A transfer changes placement within the session; it does not erase the previous enrollment history. Attendance and scores already recorded stay attached to their original section and term.</p>
<h3 id="bulk">Bulk upload</h3>
<p>Choose <strong>Bulk upload</strong> and download the template. Fill one student per row with the columns the template defines, then upload. Rows that fail validation are reported so you can correct and retry. Always test with a few rows before uploading a whole year group.</p>
<h3 id="export">Export</h3>
<p>With <code>STUDENT_EXPORT</code>, export the current view. Treat exports as personal data: store them securely and delete them when no longer needed.</p>
<h3 id="archive-restore">Archive and restore</h3>
<p>The row menu offers <strong>Archive student</strong> with <code>STUDENT_DELETE</code> and <strong>Restore student</strong> with <code>STUDENT_UPDATE</code>. Archived students show an <strong>Archived</strong> chip beside their enrollment status and disappear from active lists; their enrollment history, results and bills are kept. The confirmation says this explicitly. Restoring returns the record to the active list; review its enrollment for the current session afterwards.</p>
<h3 id="photo-card">Photo and ID card</h3>
<p>The Profile tab of a student record carries <strong>Student photo &amp; ID card</strong>. Staff with the right permissions can upload or remove a JPG, PNG or WebP photo and issue, reprint, replace or revoke a student ID card. See <a href="#/module-student-id-cards">Student ID cards</a>; the card's QR is read by the <a href="#/module-gate">Gate</a> scanner and is not a pickup credential.</p>

<h2 id="statuses">Statuses and side effects</h2>
<ul>
  <li>Enrollment is per session and term. A student returning next session needs a new enrollment.</li>
  <li>Deleting a student is destructive and may be blocked by related records such as scores or payments. Prefer correcting the record or marking it inactive where the school's policy allows.</li>
  <li>Creating or changing an enrollment affects class rosters, attendance lists, score sheets and billing eligibility.</li>
  <li>Every create, update and delete is recorded in <a href="#/module-audit">Audit history</a>.</li>
</ul>

<h2 id="empty-error">Empty, error and permission states</h2>
<ul>
  <li><strong>No students yet</strong> means the branch has no student records. Enroll one or upload a file.</li>
  <li><strong>No match</strong> means filters are too narrow. Clear them before concluding data is missing.</li>
  <li><strong>Missing Enroll student button</strong> means <code>STUDENT_CREATE</code> is absent in this branch. The page remains readable with <code>STUDENT_VIEW</code>.</li>
  <li><strong>Section list empty</strong> during enrollment usually means no sections exist for the chosen session. Create them in <a href="#/module-classes">Classes &amp; sections</a>.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/workflow-enroll-student">Workflow: onboarding a student</a></li>
  <li><a href="#/module-student-id-cards">Student ID cards</a> &middot; <a href="#/module-gate">Gate &amp; student safety</a></li>
  <li><a href="#/module-parents">Parents &amp; guardians</a> &middot; <a href="#/module-classes">Classes &amp; sections</a> &middot; <a href="#/module-bills">Bills</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-parents',
    title: 'Parents & guardians',
    group: 'modules',
    order: 3,
    summary: 'Maintain guardian records and link each one to the students they are responsible for.',
    evidence: 'Verified in parents-page.tsx and navigation rules',
    body: `
<p class="lead">A parent record holds a guardian's contact details. The link between a guardian and a student is what lets a parent account see that child's timetable, results, attendance, bills and forms.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>People</strong></td><td>Parents &amp; guardians</td><td><code>/{schoolSlug}/parents</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu entry appears only with <strong>both</strong> <code>USER_VIEW</code> and <code>PARENT_VIEW</code>. Creating, editing and deleting use <code>PARENT_CREATE</code>, <code>PARENT_UPDATE</code> and <code>PARENT_DELETE</code>. Linking a guardian to a student also depends on the student record being visible in the active branch.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>The student record must exist before it can be linked.</li>
  <li>If the guardian needs to sign in, the school must also create or enable a user account for them. Creating a parent record alone does not create credentials.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Search</strong> finds guardians by name, email or phone.</li>
  <li><strong>Rows</strong> show contact details and the children linked to the guardian.</li>
  <li><strong>Actions</strong> include adding a guardian, editing details, linking or unlinking a student, and deleting the record when permitted.</li>
  <li><strong>Empty state</strong> distinguishes no guardians yet from no rows matching a search.</li>
</ul>

<div class="shot-slot">
  <div class="shot-slot-inner">
    <span class="shot-slot-icon" aria-hidden="true"><svg viewBox="0 0 24 24"><circle cx="9" cy="8" r="3" fill="none" stroke="currentColor" stroke-width="1.7"/><path d="M3 20c0-3.3 2.7-6 6-6s6 2.7 6 6M17 11h4M19 9v4" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg></span>
    <div><p class="shot-title">Screenshot pending: Parents &amp; guardians list with a linked child</p><p>Capture one guardian linked to two students and the row menu open. Use fictional contact details.</p></div>
  </div>
</div>

<h2 id="operations">Operations</h2>
<h3 id="add">Add a guardian</h3>
<ol class="steps">
  <li><strong>Choose Add parent or the equivalent primary action.</strong><p>The guardian form opens.</p></li>
  <li><strong>Enter the guardian's details.</strong><p>Provide name and contact information. These are used for communication and, where enabled, for the parent portal account.</p></li>
  <li><strong>Save.</strong><p>The record appears in the list. No student is linked yet.</p></li>
  <li><strong>Link a student.</strong><p>Open the guardian's actions and choose the link action, then select the student. Repeat for each child.</p></li>
</ol>

<h3 id="link">Link or unlink a student</h3>
<p>Linking creates the relationship the parent portal reads. Unlinking removes portal access to that child but does not delete the guardian or the student. After a link change, ask the guardian to sign in again if their portal still shows the old list.</p>

<h3 id="edit">Edit or delete</h3>
<p>Editing updates contact details everywhere they are displayed. Deleting removes the guardian record; do this only when the relationship is genuinely over, because communication history and portal access depend on it.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Name</td><td>Yes</td><td>The name staff will recognise in lists and messages.</td></tr>
    <tr><td>Email</td><td>Usually</td><td>Used for account recovery and email announcements. Must be unique where the school requires it.</td></tr>
    <tr><td>Phone</td><td>Usually</td><td>Used for SMS and WhatsApp broadcasts where the school has those channels configured.</td></tr>
    <tr><td>Linked students</td><td>Optional</td><td>Required for the parent portal to show anything.</td></tr>
  </tbody>
</table>
</div>

<h2 id="side-effects">Side effects</h2>
<ul>
  <li>A guardian with no linked student sees an empty <a href="#/module-children">My children</a> page.</li>
  <li>Contact details feed announcements and internal messages; correct them before a broadcast, not after.</li>
  <li>Changes are recorded in audit history.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-children">My children</a> &middot; <a href="#/role-family">Family &amp; learner guide</a> &middot; <a href="#/module-announcements">Announcements</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-children',
    title: 'My children',
    group: 'modules',
    order: 4,
    summary: 'Linked children with class teacher, report position, attendance and fee status; schedules, assignments and child safety live on separate pages.',
    evidence: 'Verified in my-children-page.tsx, child-safety-page.tsx, child-schedule-page.tsx and navigation rules',
    body: `
<p class="lead">My children lists only the children linked to the signed-in guardian's record, across every campus, with a status card for each child. Timetables and assessment dates live on the separate Child schedule page, and published homework, classwork and projects on the Assignments page.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>People</strong></td><td>My children</td><td><code>/{schoolSlug}/children</code></td></tr>
    <tr><td><strong>People</strong></td><td>Child schedule</td><td><code>/{schoolSlug}/child-schedule</code></td></tr>
    <tr><td><strong>People</strong></td><td>Assignments</td><td><code>/{schoolSlug}/child-assignments</code></td></tr>
    <tr><td><strong>People</strong></td><td>Child safety &amp; pickup</td><td><code>/{schoolSlug}/child-safety</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>All family menu entries require <code>PARENT_PORTAL_VIEW</code>. The schedule page also needs <code>TIMETABLE_VIEW</code> or <code>ASSESSMENT_SCHEDULE_VIEW</code> for its tabs. <code>ACADEMIC_SESSION_VIEW</code> supplies the session and term pickers, which default to the current session and its active term. The dashboard and My children load <code>GET /parents/me/children/summary</code>; the server derives the child list from your own guardian links across every campus of the school and never accepts a child ID from the page.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>Your account must be linked to at least one student.</li>
  <li>The school must have published a timetable or assessment schedule for the current term. Drafts are never shown.</li>
</ul>

<h2 id="understanding">Understanding the pages</h2>
<ul>
  <li><strong>My children</strong> shows each linked child's name, admission number, class and campus, plus class teacher name and phone, latest published position and average, attendance present/absent counts and current fee status. It does not load timetables or assessments.</li>
  <li><strong>Report position</strong> reads <em>Not available</em> until the result is finalized. A first-place result shows a small celebration. When a finalized card is restricted by the school's fee-clearance policy, the tile reads <strong>Locked</strong> with <em>Clear outstanding fees to view</em>, and the summary shows <strong>Fee clearance required</strong> instead of a position. See <a href="#/module-report-cards">Report cards</a>.</li>
  <li><strong>Attendance and fees</strong> are current-term summaries: attendance counts come from the active term dates and fees from bills in the current session, reported as paid, partially paid, not paid or no bills.</li>
  <li><strong>Child schedule</strong> asks for one child at a time, then shows <strong>Timetable</strong> and <strong>Assessments</strong> tabs when you hold the matching permissions.</li>
  <li><strong>Assignments</strong> lists published work for the selected child with a <strong>Pending</strong> or <strong>Submitted</strong> badge, due date, issuer and optional score and feedback under <strong>Details</strong>. Only teachers can change the completion record; a guardian sees it read-only.</li>
  <li><strong>Session and term</strong> are prefilled on the schedule page from the current session and its active term, so most parents do not need to change anything.</li>
  <li><strong>Empty states</strong> name the missing thing: no linked children, or nothing published for that child yet.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/children-list.png" alt="My children page for a guardian with linked students and their class, teacher, attendance and fee summaries">
  <figcaption><strong>My children.</strong> My children for a guardian with linked students and their class, attendance and fee summaries.</figcaption>
</figure>

<h2 id="operations">What you can do</h2>
<ol class="steps">
  <li><strong>Review linked children.</strong><p>My children shows every child linked to your account, including children at different campuses, with a status card for each one.</p></li>
  <li><strong>Open the schedule.</strong><p>Choose a child card to reach Child schedule with that child already selected.</p></li>
  <li><strong>Change session or term if needed.</strong><p>The current session and active term are preselected. Choosing another session refreshes the term list.</p></li>
  <li><strong>Switch tab.</strong><p>Use <strong>Timetable</strong> for weekly lessons and <strong>Assessments</strong> for scheduled tests and examinations.</p></li>
  <li><strong>Open Assignments.</strong><p>Choose the child, filter by <strong>All</strong>, <strong>Pending</strong> or <strong>Submitted</strong>, then expand a card for <strong>Details</strong>. Attachments, if any, can be downloaded; completion and marks cannot be changed from this page.</p></li>
  <li><strong>Check the school day and pickup.</strong><p>Open <a href="#/module-child-safety">Child safety &amp; pickup</a> to see whether a child is on campus, authorize a collector and review movement history. Authorization and the actual release are separate events.</p></li>
</ol>

<h2 id="limits">Limits</h2>
<ul>
  <li>These pages show only summary attendance, result and fee values. Full records live under <a href="#/module-report-cards">Report cards</a>, attendance views and <a href="#/module-bills">Bills</a>.</li>
  <li>If a schedule is missing, the cause is either no published version or the child not being linked. Neither can be fixed from this page.</li>
  <li>Draft timetables and unpublished assessments are never visible here.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-child-safety">Child safety &amp; pickup</a> &middot; <a href="#/module-timetables">Timetables</a> &middot; <a href="#/module-assessments">Assessments</a> &middot; <a href="#/module-assignments">Assignments</a> &middot; <a href="#/role-family">Family &amp; learner guide</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-child-schedule',
    title: 'Child schedule',
    group: 'modules',
    order: 5,
    summary: "A parent view of one linked child's published timetable and assessment dates for the chosen session and term.",
    evidence: 'Verified in child-schedule-page.tsx and navigation rules',
    body: `
<p class="lead">Child schedule shows published timetable and assessment dates for one linked child at a time. It is read-only and uses the same published data staff see, filtered to that child.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>People</strong> (parent portal)</td><td>Child schedule</td><td><code>/{schoolSlug}/child-schedule</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>Requires <code>PARENT_PORTAL_VIEW</code> and plan entitlement <code>parent_portal</code>. The Timetable tab needs <code>TIMETABLE_VIEW</code> (or equivalent viewing access in that context); the Assessments tab needs <code>ASSESSMENT_SCHEDULE_VIEW</code>. <code>ACADEMIC_SESSION_VIEW</code> provides session and term pickers (defaulting to the current session and active term).</p>

<figure>
  <img class="diagram" src="assets/screenshots/child-schedule.png" alt="Child schedule page with the current session and active term prefilled for one linked child">
  <figcaption><strong>Child schedule.</strong> Child schedule with the current session and active term prefilled for one linked child (parent view).</figcaption>
</figure>

<h2 id="using">Using the page</h2>
<ol class="steps">
  <li><strong>Choose a linked child.</strong><p>Select a child from the list (children come from your guardian links across the school).</p></li>
  <li><strong>Select session and term.</strong><p>Change them if needed; switching session refreshes the term list.</p></li>
  <li><strong>Switch tabs.</strong><p>Use <strong>Timetable</strong> or <strong>Assessments</strong> depending on what you need and your permissions.</p></li>
  <li><strong>Read-only view.</strong><p>Draft or unpublished schedules are not shown.</p></li>
</ol>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-children">My children</a> &middot; <a href="#/module-timetables">Timetables</a> &middot; <a href="#/module-assessments">Assessments</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-staff',
    title: 'Staff',
    group: 'modules',
    order: 5,
    summary: 'Create staff accounts, assign roles with a scope, and inspect the access a person actually holds.',
    evidence: 'Verified in staff-page.tsx, assign-role-dialog.tsx and user-detail-page.tsx',
    body: `
<p class="lead">Staff is the people directory for employees. Creating a staff member creates an account; assigning a role is what gives the account power. The two steps are separate on purpose.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>People</strong></td><td>Staff</td><td><code>/{schoolSlug}/staff</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>Open the directory</td><td><code>STAFF_VIEW</code></td></tr>
    <tr><td>Add a staff member</td><td><code>STAFF_CREATE</code></td></tr>
    <tr><td>Edit staff details</td><td><code>STAFF_UPDATE</code></td></tr>
    <tr><td>Archive a staff member</td><td><code>STAFF_DELETE</code> (archives; history is kept)</td></tr>
    <tr><td>Restore archived staff</td><td><code>STAFF_UPDATE</code></td></tr>
    <tr><td>Assign a role</td><td><code>STAFF_ASSIGN_ROLE</code> (and usually <code>ROLE_ASSIGN</code>)</td></tr>
    <tr><td>See sensitive staff data</td><td><code>STAFF_VIEW_SENSITIVE</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>At least one role must exist before you can assign one. See <a href="#/module-access">Users, roles &amp; branches</a>.</li>
  <li>To scope an assignment to a branch, that branch must exist.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Search</strong> finds people by name, email or phone.</li>
  <li><strong>Roles column</strong> shows the role assignments that apply, not just job titles.</li>
  <li><strong>Status column</strong> can show <strong>Archived</strong> alongside Active or Deactivated. Archived staff are hidden from active lists and cannot sign in.</li>
  <li><strong>Row menu</strong> includes <strong>Assign a role</strong> and <strong>See full access</strong> where permitted.</li>
  <li><strong>Empty state</strong> distinguishes no staff yet from no match.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/staff-list.png" alt="Staff page showing role badges and the row action menu">
  <figcaption><strong>Staff list.</strong> Staff list showing role badges and the row action menu.</figcaption>
</figure>

<h2 id="add">Add a staff member</h2>
<ol class="steps">
  <li><strong>Choose Add staff member.</strong><p>Enter first name, last name, email, phone and a temporary password.</p></li>
  <li><strong>Copy the temporary password before closing.</strong><p>It is shown once. If it is lost, reset the password instead of guessing.</p></li>
  <li><strong>Save.</strong><p>The account is created with no roles. The person can sign in but will see almost nothing.</p></li>
  <li><strong>Assign a role.</strong><p>Open the row menu, choose <strong>Assign a role</strong>, pick the role and the scope.</p></li>
  <li><strong>Verify.</strong><p>Use <strong>See full access</strong> to read the effective permissions in plain language. Ask the person to sign in and confirm the expected menus appear.</p></li>
</ol>

<h2 id="assign">Assign a role and scope</h2>
<p>The assignment dialog offers two scopes:</p>
<table>
  <thead><tr><th>Scope label</th><th>Meaning</th></tr></thead>
  <tbody>
    <tr><td><strong>One branch</strong></td><td>The role applies only in the chosen branch. Use this for campus staff.</td></tr>
    <tr><td><strong>Whole school</strong></td><td>The role applies across every branch of the organisation.</td></tr>
  </tbody>
</table>
<p>Some assignments can be narrowed further with <strong>Limit to a class, subject or student</strong>. Resource limits restrict what the role can touch even inside its branch. A teacher limited to one section cannot mark another section's register, regardless of the permission code.</p>

<div class="callout warning">
  <p class="callout-title">Two assignments beat one broad one</p>
  <p>If someone works in two branches with different responsibilities, give two scoped assignments instead of one whole-school role. It keeps the audit trail and the menu honest.</p>
</div>

<h2 id="verify">See full access</h2>
<p>This view lists the permissions the person effectively holds and where they apply. Use it before and after any change. It is the answer to "why can this person open that screen?" and "why can they not?"</p>

<h2 id="offboard">Remove access, archive and restore</h2>
<p>Marking someone inactive is not the same as revoking access. Revoke role assignments and disable the user account from <a href="#/module-access">Users</a>. Do this on the last working day, not after it.</p>
<p>The row menu can also <strong>Archive staff</strong> with <code>STAFF_DELETE</code> and <strong>Restore staff</strong> with <code>STAFF_UPDATE</code>. The confirmation explains that archived staff are hidden from active lists and cannot sign in, while their records and history are kept. Deactivate is hidden for an archived person; restore them first to change other details.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>First and last name</td><td>Yes</td><td>Displayed throughout the application.</td></tr>
    <tr><td>Email</td><td>Yes</td><td>Sign-in identity and recovery address.</td></tr>
    <tr><td>Phone</td><td>Optional</td><td>Contact information; may be used for announcements where enabled.</td></tr>
    <tr><td>Temporary password</td><td>Yes</td><td>Shown once. The person should change it at first sign-in.</td></tr>
  </tbody>
</table>
</div>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/workflow-staff-access">Workflow: onboarding a staff member</a></li>
  <li><a href="#/module-access">Users, roles &amp; branches</a> &middot; <a href="#/access-scopes">Branches, roles and scopes</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-sessions',
    title: 'Sessions & terms',
    group: 'modules',
    order: 6,
    summary: 'Define the academic year and its terms, and choose which session the school is working in.',
    evidence: 'Verified in sessions-page.tsx, the term state rules and V64',
    body: `
<p class="lead">An academic session is the school year. Terms divide it into working periods. Almost everything else &mdash; sections, enrollments, fees, bills, assessments and results &mdash; belongs to a session and usually to a term.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Academics</strong></td><td>Sessions &amp; terms</td><td><code>/{schoolSlug}/academics/sessions</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>View sessions and terms</td><td><code>ACADEMIC_SESSION_VIEW</code> (teachers may receive this through later default grants)</td></tr>
    <tr><td>Create or edit a session</td><td><code>ACADEMIC_SESSION_CREATE</code> / <code>ACADEMIC_SESSION_UPDATE</code></td></tr>
    <tr><td>Delete a session</td><td><code>ACADEMIC_SESSION_DELETE</code></td></tr>
    <tr><td>Create or edit a term</td><td><code>TERM_CREATE</code> / <code>TERM_UPDATE</code></td></tr>
    <tr><td>Make a term active or restore an archived term</td><td><code>TERM_UPDATE</code></td></tr>
    <tr><td>Archive a term</td><td><code>TERM_DELETE</code> (the action archives, it does not erase)</td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>None for the first session. A session must exist before terms, sections, enrollments or assessments can be created.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Session list</strong> shows every year the school has defined, with dates and which one is current.</li>
  <li><strong>Make current</strong> in the row menu moves the working year. It does not delete or archive the previous session.</li>
  <li><strong>Edit session</strong> and <strong>Edit term</strong> open the same dialogs in edit mode and save with <strong>Save changes</strong>.</li>
  <li><strong>Terms panel</strong> lists the terms of the selected session with their order, dates and state.</li>
  <li><strong>Add term</strong> creates a term inside the selected session and becomes its only Active term; the previous Active term is locked automatically.</li>
  <li><strong>Make active</strong> switches the Active term safely. <strong>Restore</strong> returns an archived term as Locked. <strong>Archive term</strong> hides it from active lists while keeping the record.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/sessions-terms.png" alt="Sessions and terms page with the current session, one active term and the row action menu">
  <figcaption><strong>Sessions and terms.</strong> Sessions and terms with the current session, one active term and the row action menu.</figcaption>
</figure>

<h2 id="create-session">Create a session</h2>
<ol class="steps">
  <li><strong>Choose New session.</strong><p>Name it the way the school says it, such as 2026/2027.</p></li>
  <li><strong>Set the start and end dates.</strong><p>These bound the year. Terms should sit inside them.</p></li>
  <li><strong>Save.</strong><p>The session exists but may not be current.</p></li>
  <li><strong>Choose Make current.</strong><p>Do this before creating sections, fees or enrollments for the new year. Only one session is current at a time.</p></li>
</ol>

<h2 id="create-term">Add terms</h2>
<ol class="steps">
  <li><strong>Select the session.</strong><p>The terms panel follows the selected year.</p></li>
  <li><strong>Choose Add term.</strong><p>Give the term a name and an order (1, 2, 3). The order controls how terms sort and which is treated as first.</p></li>
  <li><strong>Set the dates.</strong><p>Dates outside the session raise a warning but are not blocked. Correct them before staff depend on the term.</p></li>
  <li><strong>Save.</strong><p>Repeat for every term. Most schools use three. Only one term per session can be Active; the form warns that adding a new term locks the previous Active term.</p></li>
</ol>

<h2 id="term-states">Term states</h2>
<p>Terms move <strong>Active</strong> &rarr; <strong>Soft-locked</strong> &rarr; <strong>Archived</strong>. A soft lock signals that routine changes should stop; an archived term is historical. The database enforces exactly one Active term per session (<code>V64</code>): adding or activating a term locks the previous one, so use <strong>Make active</strong> rather than changing a status by hand. A locked term cannot be reopened through the status menu; use <strong>Make active</strong> to switch terms safely. <strong>Restore</strong> brings an archived term back as Locked, where it can be edited or made active again. If results are still being entered, do not lock the term.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Session name</td><td>Yes</td><td>Free text. Use a consistent pattern across years.</td></tr>
    <tr><td>Start and end date</td><td>Yes</td><td>The school year boundaries.</td></tr>
    <tr><td>Term name</td><td>Yes</td><td>For example First term.</td></tr>
    <tr><td>Term order</td><td>Yes</td><td>Integer. Duplicate orders make sorting ambiguous.</td></tr>
    <tr><td>Term dates</td><td>Yes</td><td>Should fall within the session.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li><strong>Making a session current</strong> changes where new records land. Announce it before doing it.</li>
  <li><strong>Deleting a session</strong> that already has dependent records is destructive and may be blocked. Archive or leave it instead.</li>
  <li><strong>Archiving a term</strong> hides it from active lists but keeps the record; <strong>Restore</strong> brings it back as Locked. Finish results and billing first.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/workflow-school-year">Workflow: preparing a new academic session</a></li>
  <li><a href="#/module-classes">Classes &amp; sections</a> &middot; <a href="#/module-fees">Fees</a> &middot; <a href="#/module-report-cards">Report cards</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-classes',
    title: 'Classes & sections',
    group: 'modules',
    order: 7,
    summary: 'Define year groups, their sections for each session, and the subjects and teachers attached to each section.',
    evidence: 'Verified in classes-page.tsx, sections and curriculum dialogs',
    body: `
<p class="lead">A class is a year group such as JSS 1. A section is a teaching group inside that class for one session, such as JSS 1 A. Students, registers, timetables and scores all attach to sections, not to the class alone.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Academics</strong></td><td>Classes &amp; sections</td><td><code>/{schoolSlug}/academics/classes</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>View classes and sections</td><td><code>CLASS_VIEW</code> and <code>CLASS_SECTION_VIEW</code></td></tr>
    <tr><td>Create or edit a class</td><td><code>CLASS_CREATE</code> / <code>CLASS_UPDATE</code></td></tr>
    <tr><td>Create or edit a section</td><td><code>CLASS_SECTION_CREATE</code> / <code>CLASS_SECTION_UPDATE</code></td></tr>
    <tr><td>Assign subjects and teachers</td><td><code>CURRICULUM_VIEW</code> and <code>CURRICULUM_MANAGE</code>, plus <code>CLASS_CREATE</code> for the section menu</td></tr>
    <tr><td>Delete a class or section</td><td><code>CLASS_DELETE</code> / <code>CLASS_SECTION_DELETE</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>At least one academic session. Sections belong to a session.</li>
  <li>Subjects must exist before they can be assigned to a section.</li>
  <li>Staff must exist before they can be attached as subject teachers or class teachers.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<p>The page has two tabs.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Tab</th><th>What it manages</th></tr></thead>
  <tbody>
    <tr><td><strong>Classes</strong></td><td>Year groups with a name, level and sort order. Level choices are Creche, Nursery, Primary, Junior Secondary and Senior Secondary.</td></tr>
    <tr><td><strong>Sections</strong></td><td>Teaching groups for a class in a session, with a name, capacity and optional class teacher.</td></tr>
  </tbody>
</table>
</div>

<figure>
  <img class="diagram" src="assets/screenshots/classes-list.png" alt="Classes page showing the class list with levels">
  <figcaption><strong>Classes tab.</strong> Classes list with levels in Greenfield Academy.</figcaption>
</figure>

<figure>
  <img class="diagram" src="assets/screenshots/classes-sections.png" alt="Sections tab for a class showing capacity and class teacher">
  <figcaption><strong>Class sections.</strong> Sections tab for a class, showing capacity and class teacher.</figcaption>
</figure>

<h2 id="create-class">Create a class</h2>
<ol class="steps">
  <li><strong>Open the Classes tab and choose New class.</strong></li>
  <li><strong>Enter the name.</strong><p>Use the label people say, such as JSS 1.</p></li>
  <li><strong>Choose the level.</strong><p>This groups the class for reporting and ordering.</p></li>
  <li><strong>Set the order.</strong><p>Ascending order sorts youngest to oldest. Leave gaps so a new class can be inserted later without renumbering everything.</p></li>
  <li><strong>Save.</strong><p>The class exists but has no section yet.</p></li>
</ol>

<h2 id="create-section">Add a section</h2>
<ol class="steps">
  <li><strong>Open the Sections tab and choose New section.</strong></li>
  <li><strong>Choose the class and session.</strong><p>Both are required. A class may have several sections in the same session.</p></li>
  <li><strong>Name the section.</strong><p>A, B, Gold &mdash; whatever the school uses. Keep names unique within the class and session.</p></li>
  <li><strong>Set a capacity.</strong><p>This is a planning figure. Enrollment does not silently refuse a student because capacity is reached; watch the figure instead.</p></li>
  <li><strong>Choose a class teacher if known.</strong><p>Optional. The class teacher can be changed later.</p></li>
  <li><strong>Save.</strong><p>The section appears in enrollment and attendance.</p></li>
</ol>

<div class="callout warning">
  <p class="callout-title">Class and session are fixed after creation</p>
  <p>The interface does not allow a section's class or session to be changed once it exists. If either is wrong, create a new section and move the students; do not try to edit around it.</p>
</div>

<h2 id="curriculum">Assign subjects and teachers</h2>
<ol class="steps">
  <li><strong>Open the section's row menu and choose Subjects &amp; teachers.</strong></li>
  <li><strong>Add each subject the section takes.</strong><p>The subject must already exist under <a href="#/module-subjects">Subjects</a>.</p></li>
  <li><strong>Choose the teacher for each subject.</strong><p>This is what allows that teacher to take the register and enter scores for the section, within their assignment scope.</p></li>
  <li><strong>Repeat for every section.</strong><p>A subject missing from a section will not appear in its score sheets or timetable.</p></li>
</ol>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Class name</td><td>Yes</td><td>Shown in lists, reports and enrollment.</td></tr>
    <tr><td>Class level</td><td>Yes</td><td>Creche, Nursery, Primary, Junior Secondary, Senior Secondary.</td></tr>
    <tr><td>Class order</td><td>Yes</td><td>Controls sorting; duplicates make the order ambiguous.</td></tr>
    <tr><td>Section name</td><td>Yes</td><td>Must be distinguishable within the class and session.</td></tr>
    <tr><td>Session</td><td>Yes</td><td>Fixed after creation.</td></tr>
    <tr><td>Capacity</td><td>Optional</td><td>Planning figure, not an enforced limit.</td></tr>
    <tr><td>Class teacher</td><td>Optional</td><td>Can be changed later.</td></tr>
  </tbody>
</table>
</div>

<h2 id="side-effects">Side effects</h2>
<ul>
  <li>A new section becomes available for enrollment immediately.</li>
  <li>Removing a subject from a section hides it from score entry and timetables; existing scores are not silently deleted.</li>
  <li>Deleting a section with students or records is destructive and may be refused. Move students first.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-subjects">Subjects</a> &middot; <a href="#/module-sessions">Sessions &amp; terms</a> &middot; <a href="#/module-timetables">Timetables</a></li>
  <li><a href="#/workflow-school-year">Workflow: preparing a new academic session</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-subjects',
    title: 'Subjects',
    group: 'modules',
    order: 8,
    summary: 'The subject catalogue: names and short codes reused by curriculum, timetables, assessments and results.',
    evidence: 'Verified in subjects-page.tsx',
    body: `
<p class="lead">Subjects are the school's reusable list of things taught. A subject is not attached to a class here; that happens per section in <a href="#/module-classes">Classes &amp; sections</a>.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Academics</strong></td><td>Subjects</td><td><code>/{schoolSlug}/academics/subjects</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu requires <strong>both</strong> <code>CLASS_VIEW</code> and <code>SUBJECT_VIEW</code>. Create, edit and delete use <code>SUBJECT_CREATE</code>, <code>SUBJECT_UPDATE</code> and <code>SUBJECT_DELETE</code>.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>None. Subjects can be prepared before sessions and classes.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>List</strong> shows each subject's name and short code.</li>
  <li><strong>New subject</strong> adds to the catalogue.</li>
  <li><strong>Row actions</strong> allow editing and deletion where permitted.</li>
  <li><strong>Empty state</strong> distinguishes an empty catalogue from a filtered result.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/subjects-list.png" alt="Subjects page showing short codes and the row action menu">
  <figcaption><strong>Subjects list.</strong> Subjects list with short codes and the row action menu.</figcaption>
</figure>

<h2 id="operations">Operations</h2>
<h3 id="create">Add a subject</h3>
<ol class="steps">
  <li><strong>Choose New subject.</strong></li>
  <li><strong>Enter the name.</strong><p>Use the full name shown on report cards, such as Mathematics.</p></li>
  <li><strong>Enter a short code.</strong><p>Three letters are typical, such as MTH. Codes appear in compact tables and timetables.</p></li>
  <li><strong>Save.</strong><p>The subject is now available when assigning curriculum to a section.</p></li>
</ol>

<h3 id="edit">Edit or delete</h3>
<p>Renaming a subject changes it wherever the subject is displayed. Deleting is only safe when no section, assessment or result refers to it; otherwise the application will refuse or the historical record becomes harder to read. If a subject is no longer taught, removing it from sections is usually better than deleting the catalogue entry.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Name</td><td>Yes</td><td>Full subject name.</td></tr>
    <tr><td>Short code</td><td>Yes</td><td>Compact identifier. Keep codes consistent across the school.</td></tr>
  </tbody>
</table>
</div>

<h2 id="limits">Limits and side effects</h2>
<ul>
  <li>Adding a subject does not add it to any class. Assign it per section.</li>
  <li>A subject with no section assignment will not appear in score sheets, timetables or report cards for that section.</li>
  <li>Changes appear in audit history.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-classes">Classes &amp; sections</a> &middot; <a href="#/module-grading">Scores &amp; grading</a> &middot; <a href="#/module-timetables">Timetables</a></li>
</ul>
`
  });
})();
