/* End-to-end workflows. */
(function () {
  'use strict';

  DOCS.add({
    slug: 'workflow-new-school',
    title: 'Workflow: opening a new school',
    group: 'workflows',
    order: 1,
    summary: 'The shortest safe path from an empty organisation to a school that can enroll students, take attendance and bill a term.',
    evidence: 'Derived from the onboarding model and verified dependencies',
    body: `
<p class="lead">Opening a school is a dependency problem, not a data-entry problem. This workflow is the condensed spine; the full 21-step guide with an interactive checklist is <a href="#/setup">Setup order &amp; prerequisites</a>.</p>

<h2 id="who">Who runs it</h2>
<p>The School Owner or a School Administrator with access to academic sessions, classes, roles and settings. A single person can do it, but the decisions should be agreed with the principal and bursar first.</p>

<h2 id="before">Before you start</h2>
<ul>
  <li>Decide the school year dates and term structure.</li>
  <li>Decide the class naming and section pattern.</li>
  <li>Decide the subject list and which classes take which subjects.</li>
  <li>Agree the fee catalogue for the first term.</li>
  <li>Agree who needs which job, before creating roles.</li>
</ul>

<h2 id="steps">Steps</h2>
<ol class="steps">
  <li><strong>Confirm the school owner's email.</strong><p>Registration sends a confirmation link to the owner's address. Until it is used, sign-in returns <code>EMAIL_NOT_VERIFIED</code> and offers <strong>Resend verification email</strong>. Links expire after 24 hours and resends have a 60-second cooldown. Staff accounts added later are not gated.</p></li>
  <li><strong>Create the first branch.</strong><p>In <a href="#/module-access">Branches</a>, choose <strong>Add branch</strong>. Give it a name, optionally a code, address and time zone, then save. It becomes the active branch; most later records need one. A plan branch limit may hide the button.</p></li>
  <li><strong>Check organization settings (optional).</strong><p>In <a href="#/module-settings">Organization settings</a>, review School details, Appearance and Names &amp; documents. These details appear on report cards and documents; nothing here blocks another step.</p></li>
  <li><strong>Create the academic session.</strong><p>In <a href="#/module-sessions">Sessions &amp; terms</a>, choose <strong>New session</strong>, set the dates, then <strong>Make current</strong>.</p></li>
  <li><strong>Add the terms in order.</strong><p>Use <strong>Add term</strong> for each term and set dates inside the session.</p></li>
  <li><strong>Create classes, then sections.</strong><p>In <a href="#/module-classes">Classes &amp; sections</a>, add year groups with a level and order. Then open <strong>Sections</strong> and add at least one section per class for the session.</p></li>
  <li><strong>Add subjects.</strong><p>In <a href="#/module-subjects">Subjects</a>, add the catalogue with short codes.</p></li>
  <li><strong>Create roles for the jobs.</strong><p>In <a href="#/module-access">Roles &amp; permissions</a>, start from the built-in roles or create narrow custom ones. Avoid granting broad delete or export permissions at the start.</p></li>
  <li><strong>Add staff and assign roles.</strong><p>In <a href="#/module-staff">Staff</a>, add each person, copy the temporary password, then <strong>Assign a role</strong> with a branch or whole-school scope.</p></li>
  <li><strong>Attach subjects and teachers to sections.</strong><p>Use the section menu <strong>Subjects &amp; teachers</strong>. Without this, teachers cannot enter scores for the class.</p></li>
  <li><strong>Set the grade scale.</strong><p>In <a href="#/module-grading">Scores &amp; grading</a>, cover 0&ndash;100 without gaps. Set up assessments for the term when teaching starts.</p></li>
  <li><strong>Enroll the first students.</strong><p>In <a href="#/module-students">Students</a>, use <strong>Enroll student</strong> for a few records and check the result before a bulk upload.</p></li>
  <li><strong>Add fees and generate bills.</strong><p>In <a href="#/module-fees">Fees</a>, add the term's charges. Then generate bills in <a href="#/module-bills">Bills</a> for the correct term.</p></li>
  <li><strong>Finish the optional setup steps when you need them.</strong><p>Review the <a href="#/module-calendar">Calendar</a> for events and closures; build and publish a <a href="#/module-timetables">Timetable</a>; take a register in <a href="#/module-attendance">Attendance</a> with <strong>Mark everyone present</strong> and <strong>Save register</strong>; check <a href="#/module-report-cards">Report cards</a> with <strong>Generate class results</strong>, <strong>Download PDF</strong> or <strong>Print</strong>; and post <a href="#/module-news">News</a> as a draft before publishing. None of these blocks the core setup.</p></li>
</ol>

<h2 id="verify">Verify before announcing</h2>
<ul>
  <li>Sign in as a test teacher: is the register available and only for their sections?</li>
  <li>Sign in as a test parent: is exactly one child linked, and is the schedule published?</li>
  <li>Open a bill: does it match the fee catalogue for the right term?</li>
  <li>Open the dashboard: does each role see a sensible set of destinations?</li>
</ul>

<h2 id="failures">Common failures</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Symptom</th><th>Cause</th><th>Fix</th></tr></thead>
  <tbody>
    <tr><td>Sign-in says <code>EMAIL_NOT_VERIFIED</code></td><td>Owner has not used the registration confirmation link</td><td>Open the confirmation email or use <strong>Resend verification email</strong>. Staff accounts are not gated.</td></tr>
    <tr><td><strong>Add branch</strong> is missing</td><td>Plan branch limit reached, or no <code>BRANCH_CREATE</code></td><td>Upgrade the plan or ask the owner to grant the permission.</td></tr>
    <tr><td>Records have nowhere to go</td><td>No branch was created first</td><td>Create the first branch in Administration &rarr; Branches.</td></tr>
    <tr><td>Enrollment cannot find a section</td><td>No sections for the current session</td><td>Create sections in Classes &amp; sections.</td></tr>
    <tr><td>Teacher sees an empty menu</td><td>Staff record created but no role assigned</td><td>Assign a role from Staff.</td></tr>
    <tr><td>Bills are empty</td><td>No compulsory fees, or wrong term</td><td>Add compulsory fees, select the right term, generate again.</td></tr>
    <tr><td>Score entry is unavailable</td><td>Assessment configuration not locked</td><td>Lock the configuration or class in Assessment setup.</td></tr>
    <tr><td>An announcement stays Queued or Sending</td><td>The worker has not claimed it, or delivery is still in progress</td><td>Wait for the next poll; check provider configuration and retry only failed deliveries.</td></tr>
    <tr><td>The floating Setup guide is absent</td><td>Fewer than three non-optional steps available to this person, or the guide was hidden</td><td>Use an administrator account, or reopen it from the account menu.</td></tr>
  </tbody>
</table>
</div>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/setup">Setup order &amp; prerequisites</a> &middot; <a href="#/workflow-school-year">Preparing a new academic session</a> &middot; <a href="#/access-scopes">Branches, roles and scopes</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'workflow-school-year',
    title: 'Workflow: preparing a new academic session',
    group: 'workflows',
    order: 2,
    summary: 'Roll the school into a new year without carrying last year\u2019s sections, fees or enrollments into it.',
    evidence: 'Verified against session, term, section, fee and enrollment rules',
    body: `
<p class="lead">A new session is a clean academic year. Reusing the old one, or creating sections before making the session current, is how records end up in the wrong year.</p>

<h2 id="who">Who runs it</h2>
<p>A School Administrator, with the principal confirming dates and the bursar confirming the fee catalogue.</p>

<h2 id="before">Before you start</h2>
<ul>
  <li>The previous term's results and bills should be finalised or deliberately left open.</li>
  <li>Decide the new class structure and whether students progress automatically or are re-enrolled by hand.</li>
  <li>Agree the new fee amounts. Last year's catalogue does not carry over.</li>
</ul>

<h2 id="steps">Steps</h2>
<ol class="steps">
  <li><strong>Confirm the owner can sign in.</strong><p>A school registered but not yet confirmed is held at sign-in with <code>EMAIL_NOT_VERIFIED</code>. Use the confirmation link or <strong>Resend verification email</strong>; staff accounts are not gated. This matters if a new owner is taking over the year.</p></li>
  <li><strong>Confirm the branch structure.</strong><p>Check that each campus has a branch under Administration &rarr; Branches. New records belong to the active branch; if a campus is missing, add one before creating sections.</p></li>
  <li><strong>Review organization settings (optional).</strong><p>Check School details, Appearance and Names &amp; documents in <a href="#/module-settings">Organization settings</a> so report cards and documents use the right name and logo for the new year.</p></li>
  <li><strong>Create the session.</strong><p>In <a href="#/module-sessions">Sessions &amp; terms</a>, choose <strong>New session</strong> and set the start and end dates.</p></li>
  <li><strong>Add the terms.</strong><p>Three terms is typical. Keep dates inside the session.</p></li>
  <li><strong>Make the new session current.</strong><p>Use <strong>Make current</strong> in the row menu before creating anything that belongs to the year.</p></li>
  <li><strong>Create or review classes.</strong><p>Classes are reusable year groups; confirm names and order still make sense.</p></li>
  <li><strong>Create the new year's sections.</strong><p>Sections belong to a session, so last year's sections are not the new year's sections. Add them for the new session and assign class teachers.</p></li>
  <li><strong>Attach subjects and teachers.</strong><p>Repeat the curriculum assignment for every section. Teacher assignments are per section and session.</p></li>
  <li><strong>Set up assessments and the grade scale.</strong><p>Confirm the grade scale still covers 0&ndash;100. Create assessment components for the new term when teaching starts.</p></li>
  <li><strong>Enroll or re-enroll students.</strong><p>Each student needs an enrollment for the new session and term. Use the bulk flow for a year group, and check a sample before uploading everyone.</p></li>
  <li><strong>Create the new fee catalogue.</strong><p>Add fees for the new session with the agreed amounts and class scopes.</p></li>
  <li><strong>Finish the optional setup steps.</strong><p>Review the <a href="#/module-calendar">Calendar</a> for the new year's events; build and publish the <a href="#/module-timetables">Timetable</a>; take registers in <a href="#/module-attendance">Attendance</a> with <strong>Mark everyone present</strong> and <strong>Save register</strong>; check <a href="#/module-report-cards">Report cards</a> with <strong>Generate class results</strong> and <strong>Download PDF</strong> or <strong>Print</strong>; and post <a href="#/module-news">News</a> as a draft before publishing.</p></li>
</ol>

<h2 id="after">What happens next</h2>
<ul>
  <li>Dashboards, registers and score sheets point at the new session.</li>
  <li>Families see published schedules for the new term.</li>
  <li>Bills for the new term can be generated once students are enrolled and fees exist.</li>
</ul>

<h2 id="failures">Common failures</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Symptom</th><th>Cause</th><th>Fix</th></tr></thead>
  <tbody>
    <tr><td>Owner sign-in says <code>EMAIL_NOT_VERIFIED</code></td><td>Registration email was never confirmed</td><td>Use the confirmation link or <strong>Resend verification email</strong>; the link expires after 24 hours.</td></tr>
    <tr><td>New campus has no sections available</td><td>No branch was created for that campus</td><td>Add the branch first, then create sections in it.</td></tr>
    <tr><td>New sections do not appear in enrollment</td><td>They were created for the old session</td><td>Recreate them for the new session.</td></tr>
    <tr><td>Attendance lists are empty</td><td>Students not enrolled in the new session</td><td>Enroll or re-enroll them.</td></tr>
    <tr><td>Bills show last year's amounts</td><td>New fees were not added for the new session</td><td>Add the new catalogue and generate again.</td></tr>
    <tr><td>Teachers see last year's classes</td><td>Curriculum assignments were not repeated</td><td>Attach subjects and teachers to the new sections.</td></tr>
    <tr><td>Published news or announcements do not reach families</td><td>News is not an email channel, or a broadcast is still queued/failed</td><td>Use Announcements for email/SMS/WhatsApp; check channel configuration and retry only failed deliveries.</td></tr>
  </tbody>
</table>
</div>

<h2 id="permissions">Permissions used</h2>
<p><code>ACADEMIC_SESSION_CREATE</code>, <code>TERM_CREATE</code>, <code>CLASS_CREATE</code>, <code>CLASS_SECTION_CREATE</code>, <code>CURRICULUM_MANAGE</code>, <code>STUDENT_CREATE</code>, <code>FEE_STRUCTURE_MANAGE</code>, <code>TIMETABLE_CREATE</code>, <code>TIMETABLE_PUBLISH</code>.</p>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-sessions">Sessions &amp; terms</a> &middot; <a href="#/module-classes">Classes &amp; sections</a> &middot; <a href="#/module-fees">Fees</a> &middot; <a href="#/module-timetables">Timetables</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'workflow-enroll-student',
    title: 'Workflow: onboarding a student',
    group: 'workflows',
    order: 3,
    summary: 'From a new learner to a placed student with a guardian link and a bill, in the order the application expects.',
    evidence: 'Verified against the enroll dialog, parent linking and billing dependencies',
    body: `
<p class="lead">Enrollment is more than one form. A student needs a session and term, ideally a section, a guardian link for the family portal, and a bill if the school is charging fees.</p>

<h2 id="who">Who runs it</h2>
<p>Front desk or an admissions officer with <code>STUDENT_VIEW</code> and <code>STUDENT_CREATE</code>. Parent linking needs the parent permissions. Billing is a separate finance step.</p>

<h2 id="before">Before you start</h2>
<ul>
  <li>The current session and term exist.</li>
  <li>The class section exists for that session.</li>
  <li>The admission-number rule is known (automatic or manual).</li>
  <li>The guardian's contact details are to hand, if a portal account is expected.</li>
</ul>

<h2 id="steps">Steps</h2>
<ol class="steps">
  <li><strong>Open Students and choose Enroll student.</strong></li>
  <li><strong>Enter the student's details.</strong><p>Complete the identity fields the school requires. Custom fields appear under Additional information.</p></li>
  <li><strong>Choose the session and term.</strong><p>Both are required. Use the current year unless the admission is deliberately for another term.</p></li>
  <li><strong>Choose the class section.</strong><p>Place the student now if attendance is about to start. Leaving it empty is allowed but creates follow-up work.</p></li>
  <li><strong>Save the enrollment.</strong><p>The student appears in the list and on the section roster.</p></li>
  <li><strong>Open the student record and check the enrollment history.</strong><p>Confirm the session, term and section are what you intended.</p></li>
  <li><strong>Link a guardian.</strong><p>In <a href="#/module-parents">Parents &amp; guardians</a>, add or find the guardian and link the student. If the guardian needs portal access, ensure they also have an account.</p></li>
  <li><strong>Bill the student.</strong><p>In <a href="#/module-bills">Bills</a>, generate for the correct session and term. Confirm the amount against the fee catalogue.</p></li>
  <li><strong>Verify the family view.</strong><p>Sign in as the guardian, or ask them to, and confirm the child appears under <a href="#/module-children">My children</a> once schedules are published.</p></li>
</ol>

<h2 id="bulk">Many students at once</h2>
<p>Use <strong>Bulk upload</strong> and its template. Start with five rows, confirm they appear correctly, then upload the rest. Keep the source file until the school has verified every row; a failed row usually means a missing session, section or required field.</p>

<h2 id="after">What happens next</h2>
<ul>
  <li>The student can be marked in attendance and given scores.</li>
  <li>The guardian can see published schedules and bills.</li>
  <li>The student appears in class lists, reports and financial balances.</li>
</ul>

<h2 id="failures">Common failures</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Symptom</th><th>Cause</th><th>Fix</th></tr></thead>
  <tbody>
    <tr><td>Section list is empty</td><td>No section for the chosen session</td><td>Create one in Classes &amp; sections.</td></tr>
    <tr><td>Guardian sees no child</td><td>Not linked, or the guardian has no account</td><td>Link the student and enable the account.</td></tr>
    <tr><td>Bill is missing a fee</td><td>Fee added after bills were generated</td><td>Generate again for the term.</td></tr>
    <tr><td>Bulk upload rejects rows</td><td>Identifiers or required columns do not match</td><td>Use the template exactly and check the session and section names.</td></tr>
  </tbody>
</table>
</div>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-students">Students</a> &middot; <a href="#/module-parents">Parents &amp; guardians</a> &middot; <a href="#/module-bills">Bills</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'workflow-staff-access',
    title: 'Workflow: onboarding a staff member',
    group: 'workflows',
    order: 4,
    summary: 'Create the account, give it the narrowest role that does the job, and verify what the person can actually see.',
    evidence: 'Verified against staff creation, role assignment and access summaries',
    body: `
<p class="lead">A staff account with no role is harmless but useless. A staff account with too broad a role is a risk. This workflow keeps the two steps separate and ends with verification.</p>

<h2 id="who">Who runs it</h2>
<p>An HR manager or School Administrator with <code>STAFF_CREATE</code> and <code>STAFF_ASSIGN_ROLE</code>. The principal should agree the role for teaching staff.</p>

<h2 id="before">Before you start</h2>
<ul>
  <li>The role exists, or a decision is made to create a narrow custom one.</li>
  <li>The branch the person works in is known.</li>
  <li>Any resource limits, such as sections or subjects, are agreed.</li>
</ul>

<h2 id="steps">Steps</h2>
<ol class="steps">
  <li><strong>Open Staff and choose Add staff member.</strong></li>
  <li><strong>Enter the person's details and a temporary password.</strong><p>Copy the password before closing; it is shown once.</p></li>
  <li><strong>Save.</strong><p>The account exists with no access. The person can sign in but sees almost nothing.</p></li>
  <li><strong>Choose Assign a role from the row menu.</strong></li>
  <li><strong>Pick the role.</strong><p>Start with the built-in role that matches the job, or a custom role built for it.</p></li>
  <li><strong>Choose One branch or Whole school.</strong><p>Use One branch for campus staff. Whole school only when the responsibility genuinely spans campuses.</p></li>
  <li><strong>Add resource limits if the job is narrower than the role.</strong><p>For a teacher, limit to the sections and subjects they own.</p></li>
  <li><strong>Open See full access.</strong><p>Read the permissions and scope back. Check for a broad delete, export or refund you did not intend.</p></li>
  <li><strong>Ask the person to sign in and confirm.</strong><p>They should see the intended menus and not the unintended ones. If a menu is missing, fix the assignment rather than sharing an administrator account.</p></li>
</ol>

<h2 id="teaching">If the person teaches</h2>
<ul>
  <li>Attach them as the subject teacher on each section in <a href="#/module-classes">Classes &amp; sections</a>.</li>
  <li>Confirm they appear in <a href="#/module-my-schedule">My schedule</a> after the timetable is published.</li>
  <li>Check they can open the right register and score sheet, not every class's.</li>
</ul>

<h2 id="leaving">When someone leaves</h2>
<ol class="steps">
  <li><strong>Revoke the role assignments.</strong><p>Do this on the last working day.</p></li>
  <li><strong>Disable the account.</strong><p>Disabling blocks sign-in without deleting the audit trail.</p></li>
  <li><strong>Reassign their classes and subjects.</strong><p>Otherwise registers and score sheets have no owner.</p></li>
  <li><strong>Check shared mailboxes and forms.</strong><p>Nothing should still route to a person who has left.</p></li>
</ol>

<h2 id="failures">Common failures</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Symptom</th><th>Cause</th><th>Fix</th></tr></thead>
  <tbody>
    <tr><td>Sign-in works but the menu is empty</td><td>No role assignment in this branch</td><td>Assign a role with the correct scope.</td></tr>
    <tr><td>Teacher cannot take a register</td><td>No section assignment or resource limit excludes it</td><td>Attach the section and review the limit.</td></tr>
    <tr><td>Person can see another campus</td><td>Whole-school assignment used by mistake</td><td>Replace it with a One branch assignment.</td></tr>
    <tr><td>Temporary password lost</td><td>It is shown once</td><td>Reset the password from the user record.</td></tr>
  </tbody>
</table>
</div>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-staff">Staff</a> &middot; <a href="#/module-access">Users, roles &amp; branches</a> &middot; <a href="#/access-scopes">Branches, roles and scopes</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'workflow-attendance',
    title: 'Workflow: managing attendance',
    group: 'workflows',
    order: 5,
    summary: 'A weekly rhythm for complete registers, credible reports and timely corrections.',
    evidence: 'Verified against attendance tabs, statuses and section scoping',
    body: `
<p class="lead">Attendance is only useful if registers are complete and corrections are honest. This workflow is the routine, not a single transaction.</p>

<h2 id="who">Who runs it</h2>
<p>Class and subject teachers mark registers. A head of year or administrator reviews missed registers and reports.</p>

<h2 id="before">Before you start</h2>
<ul>
  <li>Students are enrolled in the correct sections.</li>
  <li>Subjects are assigned to sections for subject registers.</li>
  <li>Teachers know which register type the school expects for each lesson.</li>
</ul>

<h2 id="daily">Daily rhythm</h2>
<ol class="steps">
  <li><strong>Open My schedule.</strong><p>Confirm the sections and periods you are teaching today.</p></li>
  <li><strong>Open Attendance and choose Mark register.</strong></li>
  <li><strong>Select the section, date and register type.</strong><p>Use a subject register when the school records attendance per lesson; otherwise use the daily register.</p></li>
  <li><strong>Mark Present, Absent, Late or Excused.</strong><p>Excused only when the reason has been accepted. Do not guess.</p></li>
  <li><strong>Save.</strong><p>The register is now part of the record.</p></li>
  <li><strong>Repeat for each teaching group.</strong><p>A register left blank is not the same as everyone present.</p></li>
</ol>

<h2 id="weekly">Weekly review</h2>
<ol class="steps">
  <li><strong>Open the Missed tab.</strong><p>List registers that should have been taken and chase the owner.</p></li>
  <li><strong>Open Report for each section.</strong><p>Look for patterns: a day with no register, a student with repeated absence, a class with many late marks.</p></li>
  <li><strong>Use By student for individual cases.</strong><p>This is the right view before contacting a guardian.</p></li>
  <li><strong>Correct errors promptly.</strong><p>Reopen the section, date and register type, change the status and save. Note why if the school requires it.</p></li>
</ol>

<h2 id="corrections">A correction you should not make</h2>
<div class="callout warning">
  <p class="callout-title">Do not overwrite history to protect a figure</p>
  <p>Changing an absence to present after a report was produced does not rewrite the report. Regenerate the report if the correction must be reflected. Repeated silent corrections undermine every attendance decision the school makes.</p>
</div>

<h2 id="after">What happens next</h2>
<ul>
  <li>Reports reflect saved registers only.</li>
  <li>Families see attendance where the school exposes it.</li>
  <li>Patterns feed pastoral decisions, not automatic punishment.</li>
</ul>

<h2 id="failures">Common failures</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Symptom</th><th>Cause</th><th>Fix</th></tr></thead>
  <tbody>
    <tr><td>Section is not listed</td><td>Not assigned to you or no students enrolled</td><td>Check the section assignment and enrollment.</td></tr>
    <tr><td>Subject is not offered</td><td>Subject not attached to the section</td><td>Add it under Subjects &amp; teachers.</td></tr>
    <tr><td>Register cannot be changed</td><td>Missing update permission or the term is locked</td><td>Ask an administrator; do not create a duplicate register.</td></tr>
    <tr><td>Report looks incomplete</td><td>Registers were never saved</td><td>Use Missed and complete them.</td></tr>
  </tbody>
</table>
</div>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-attendance">Attendance</a> &middot; <a href="#/module-classes">Classes &amp; sections</a> &middot; <a href="#/module-my-schedule">My schedule</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'workflow-report-cards',
    title: 'Workflow: producing report cards',
    group: 'workflows',
    order: 6,
    summary: 'From assessment weights to published results: the full term-end sequence with the checks that prevent a wrong report card.',
    evidence: 'Verified against grading setup, score entry and result finalisation rules',
    body: `
<p class="lead">Report cards are the most visible output of the term. The sequence below exists because each step depends on the previous one; skipping ahead produces confident-looking numbers that are wrong.</p>

<h2 id="who">Who runs it</h2>
<p>Teachers enter scores. A principal or administrator with <code>RESULT_GENERATE</code> and <code>RESULT_UPDATE</code> generates and finalises. Publishing needs <code>RESULT_PUBLISH</code>. Corrections need <code>RESULT_OVERRIDE</code>.</p>

<h2 id="before">Before you start</h2>
<ul>
  <li>The grade scale covers 0&ndash;100 without gaps.</li>
  <li>Assessment components for the term are agreed and their weights total 100%.</li>
  <li>Every section has its subjects and teachers assigned.</li>
  <li>Students are enrolled and attendance is up to date enough for the school's policy.</li>
</ul>

<h2 id="steps">Steps</h2>
<ol class="steps">
  <li><strong>Set or review the grade scale.</strong><p>In <a href="#/module-grading">Scores &amp; grading</a>, open Grade scale. Check that every score from 0 to 100 has a band.</p></li>
  <li><strong>Set up assessments.</strong><p>On Assessment setup, choose the term, class and subject, add each component with its weight and maximum, and make the weights total exactly 100%.</p></li>
  <li><strong>Lock the configuration.</strong><p>Lock one configuration, or use <strong>Lock this class</strong>. Score entry is unavailable until this is done.</p></li>
  <li><strong>Enter scores.</strong><p>Teachers use Enter scores for their groups, or upload a prepared file. Check blanks and totals before submitting.</p></li>
  <li><strong>Confirm scores are complete.</strong><p>Compare the class list with the score sheet. A missing student or component is invisible in a total.</p></li>
  <li><strong>Generate class results.</strong><p>In <a href="#/module-report-cards">Report cards</a>, choose the term and class, then Generate class results.</p></li>
  <li><strong>Review.</strong><p>Check totals, grades, positions and students with missing components. Compare a few against the score sheets.</p></li>
  <li><strong>Fix individual problems.</strong><p>Return a result to draft, correct the underlying score where possible, and regenerate. Use Correct this result with reason only for a genuine verified exception.</p></li>
  <li><strong>Finalize term results.</strong><p>Finalise when the class is correct. Routine recalculation stops.</p></li>
  <li><strong>Publish.</strong><p>Make results visible to families only after review. Tell the front desk what to expect.</p></li>
</ol>

<h2 id="after">What happens next</h2>
<ul>
  <li>Parents and students can see published results.</li>
  <li>Printing and exporting depend on separate permissions.</li>
  <li>Any later change needs a correction with a reason, or an unpublish and regenerate.</li>
</ul>

<h2 id="mistakes">Mistakes and their symptoms</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Symptom</th><th>Cause</th><th>Fix</th></tr></thead>
  <tbody>
    <tr><td>Enter scores is unavailable</td><td>Configuration not locked</td><td>Lock it in Assessment setup.</td></tr>
    <tr><td>Total is wrong for one component</td><td>Weight does not reflect policy, or maximum is wrong</td><td>Unlock only with authority, fix, relock and regenerate.</td></tr>
    <tr><td>Some students have no grade</td><td>Grade scale gap</td><td>Complete the scale and regenerate.</td></tr>
    <tr><td>A parent saw the wrong result</td><td>Published before review</td><td>Unpublish, correct, publish again; record the reason.</td></tr>
    <tr><td>Position changed unexpectedly</td><td>A missing student was added and results regenerated</td><td>Expected behaviour; review the whole class before republishing.</td></tr>
  </tbody>
</table>
</div>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-report-cards">Report cards</a> &middot; <a href="#/module-grading">Scores &amp; grading</a> &middot; <a href="#/module-audit">Audit history</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'workflow-fees',
    title: 'Workflow: billing and collecting fees',
    group: 'workflows',
    order: 7,
    summary: 'Build the catalogue, bill the term, collect and receipt payments, handle reversals, and review the balance.',
    evidence: 'Verified against fee structures, bill generation, payment actions and financial reports',
    body: `
<p class="lead">Money workflows fail at the boundaries: a fee added too late, a bill generated for the wrong term, a payment recorded twice. The sequence below is deliberately explicit.</p>

<h2 id="who">Who runs it</h2>
<p>An accountant or bursar with the finance permissions. Reversals and refunds should be limited to one or two trusted people and reviewed monthly.</p>

<h2 id="before">Before you start</h2>
<ul>
  <li>Students are enrolled for the session and term.</li>
  <li>Class scopes for class-specific fees are correct.</li>
  <li>Payment settings are ready: base currency, bank transfer details (if used), and online provider keys (if used). See <a href="#/module-payment-settings">Payment settings</a>.</li>
  <li>Payment methods and any online checkout configuration are agreed.</li>
</ul>

<h2 id="steps">Steps</h2>
<ol class="steps">
  <li><strong>Confirm the session and term.</strong><p>Everything below is term-specific. Say the term out loud before generating.</p></li>
  <li><strong>Build the fee catalogue.</strong><p>In <a href="#/module-fees">Fees</a>, add each charge with amount, class scope and compulsory flag. Compulsory fees are what mass billing applies.</p></li>
  <li><strong>Generate bills.</strong><p>In <a href="#/module-bills">Bills</a>, choose the term and Generate. Re-running does not double-charge a fee a student already has, but it does add newly eligible compulsory fees.</p></li>
  <li><strong>Check a sample.</strong><p>Open three students across different classes and confirm the bill lines match the catalogue.</p></li>
  <li><strong>Collect payments.</strong><p>Families may pay online or submit a bank-transfer receipt from <a href="#/module-bills">Bills</a>. Staff can also use Record payment in <a href="#/module-payments">Payments &amp; receipts</a>. Use the date received and the real reference.</p></li>
  <li><strong>Review pending payments.</strong><p>Verify online payments and uploaded transfer proofs before issuing a receipt. Reject invalid manual proofs with a reason. Do not record a duplicate manual payment to compensate for a failed or unverified online payment.</p></li>
  <li><strong>Issue receipts.</strong><p>Print or save the receipt for the payer. A receipt belongs to a recorded payment, not to an intention to pay.</p></li>
  <li><strong>Handle mistakes openly.</strong><p>Duplicate entry: reverse with a reason. Money genuinely returned: refund with a reason. Never delete the trail.</p></li>
  <li><strong>Review collections.</strong><p>Use <a href="#/module-financial-reports">Financial reports</a> for the active branch. Reconcile against the bank before reporting to the owner.</p></li>
</ol>

<h2 id="after">What happens next</h2>
<ul>
  <li>Bill balances update as payments are recorded.</li>
  <li>Receipts exist for every recorded payment where issued.</li>
  <li>Reversals reopen balances; check the bill afterwards, not just the payment list.</li>
</ul>

<h2 id="mistakes">Mistakes and their symptoms</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Symptom</th><th>Cause</th><th>Fix</th></tr></thead>
  <tbody>
    <tr><td>Bills are empty</td><td>No compulsory fees, or wrong term</td><td>Fix the catalogue or term and generate again.</td></tr>
    <tr><td>A new fee is missing from bills</td><td>Bills were generated before the fee existed</td><td>Generate again for the term.</td></tr>
    <tr><td>Student appears paid twice</td><td>Duplicate manual recording</td><td>Reverse the duplicate with a reason.</td></tr>
    <tr><td>Balance did not reopen</td><td>Payment reversed but the bill was not checked</td><td>Open the bill and confirm the allocation; investigate rather than re-recording.</td></tr>
    <tr><td>Totals look higher than the bank</td><td>Refunds are recorded separately from receipts</td><td>Reconcile using both collections and refunds.</td></tr>
  </tbody>
</table>
</div>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-finance">Finance overview</a> &middot; <a href="#/module-fees">Fees</a> &middot; <a href="#/module-bills">Bills</a> &middot; <a href="#/module-payments">Payments &amp; receipts</a> &middot; <a href="#/module-financial-reports">Financial reports</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'workflow-access-review',
    title: 'Workflow: reviewing access',
    group: 'workflows',
    order: 8,
    summary: 'A repeatable termly review that removes stale roles, narrows broad scopes and proves who can do what.',
    evidence: 'Verified against role assignment, access summaries and audit history',
    body: `
<p class="lead">Access drifts. People change jobs, cover for colleagues, and leave. A short review each term prevents the slow accumulation of permissions nobody can explain.</p>

<h2 id="who">Who runs it</h2>
<p>The School Owner or a School Administrator with role and user permissions. The principal should confirm teaching scopes. Finance permissions should be reviewed with the bursar.</p>

<h2 id="before">Before you start</h2>
<ul>
  <li>A current staff list, including leavers and long-term cover.</li>
  <li>The built-in role defaults and any custom roles the school has created.</li>
  <li>Authority to revoke, which is a decision, not a technical step.</li>
</ul>

<h2 id="steps">Steps</h2>
<ol class="steps">
  <li><strong>List the roles.</strong><p>In <a href="#/module-access">Roles &amp; permissions</a>, review each custom role and check its permissions against the job it is named for.</p></li>
  <li><strong>Find high-impact grants.</strong><p>Use the <a href="#/permissions">permission dictionary</a> filter for high impact, then check which roles contain delete, override, export, refund, reverse, reset-password or sensitive-view codes.</p></li>
  <li><strong>Review assignments per person.</strong><p>Open each staff record or user detail. Confirm the scope: One branch or Whole school, plus any resource limits.</p></li>
  <li><strong>Look for whole-school assignments that should be branch-only.</strong><p>These are the most common over-grants.</p></li>
  <li><strong>Check teaching scopes.</strong><p>A teacher should normally be limited to the sections and subjects they own. Confirm against the timetable and curriculum.</p></li>
  <li><strong>Remove leavers.</strong><p>Revoke assignments and disable the account. Reassign classes first so registers and scores have an owner.</p></li>
  <li><strong>Use See full access as evidence.</strong><p>Read the effective permissions for each sensitive role and record that the review happened.</p></li>
  <li><strong>Check the audit trail for unexplained changes.</strong><p>In <a href="#/module-audit">Audit history</a>, filter role and user actions for the review period.</p></li>
</ol>

<h2 id="after">What happens next</h2>
<ul>
  <li>Menus change on the next request; ask affected staff to refresh or sign in again.</li>
  <li>A person who lost a permission may still see a button until the page reloads, but the server will refuse the action.</li>
  <li>Record the review date and the owner's approval in the school's own records.</li>
</ul>

<h2 id="signals">Signals that access is wrong</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Signal</th><th>Likely cause</th><th>Action</th></tr></thead>
  <tbody>
    <tr><td>Someone sees another campus</td><td>Whole-school assignment</td><td>Replace with a One branch assignment.</td></tr>
    <tr><td>A teacher sees every class</td><td>Role without resource limits</td><td>Add limits or narrow the role.</td></tr>
    <tr><td>An action fails on a visible screen</td><td>Menu rule and action use different codes</td><td>Add the action permission or remove the menu permission.</td></tr>
    <tr><td>A leaver can still sign in</td><td>Account not disabled</td><td>Disable and revoke immediately; check audit history.</td></tr>
    <tr><td>Nobody can explain a custom role</td><td>Role outlived its purpose</td><td>Revoke assignments, then delete the role.</td></tr>
  </tbody>
</table>
</div>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/access-scopes">Branches, roles and scopes</a> &middot; <a href="#/permissions">Permission dictionary</a> &middot; <a href="#/module-access">Users, roles &amp; branches</a> &middot; <a href="#/module-audit">Audit history</a></li>
</ul>
`
  });
})();
