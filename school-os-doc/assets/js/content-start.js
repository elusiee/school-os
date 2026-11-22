/* Start here: welcome, getting started, setup order, architecture, about the docs. */
(function () {
  'use strict';

  DOCS.add({
    slug: 'welcome',
    title: 'Welcome to the School OS handbook',
    group: 'start',
    order: 1,
    summary: 'The operating manual for the whole school: setup, people, teaching, money, communication and the rules that hold them together.',
    evidence: 'Orientation page, built from verified product scope',
    body: `
<div class="hero">
  <p class="eyebrow">Empuci Inc. &middot; School OS</p>
  <h1>Run the school day, not the software.</h1>
  <p>School OS brings admissions, people, academics, attendance, grading, fees, communication and reporting into one place. This handbook explains what each screen does, who can use it, what has to happen first, and what to do when something does not work.</p>
  <div class="hero-actions">
    <a class="button primary" href="#/getting-started">Start with the basics</a>
    <a class="button" href="#/setup">Open the setup guide</a>
    <a class="button" href="#/permissions">Browse all permissions</a>
  </div>
</div>

<p class="lead">There are two ways to use this handbook. If you are setting up a school, read <a href="#/setup">Setup order &amp; prerequisites</a> from top to bottom. If you are doing a job, open your <a href="#/roles">role guide</a> or go straight to the module you need.</p>

<h2 id="what-is-school-os">What School OS covers</h2>
<p>School OS is a multi-tenant school management application. A single installation can serve many schools, each with its own address, people, academic structure, money and branding. Inside a school, work is divided into branches (campuses), and the branch you are working in is always visible in the top bar.</p>

<div class="card-grid">
  <a class="card" href="#/module-students"><p class="card-kicker">People</p><h3>Students, parents and staff</h3><p>Admissions, guardians, staff accounts, role assignment and the full record behind each person.</p></a>
  <a class="card" href="#/module-sessions"><p class="card-kicker">Academics</p><h3>Sessions, classes and subjects</h3><p>The school year, its terms, year groups, sections, subjects and who teaches what.</p></a>
  <a class="card" href="#/module-grading"><p class="card-kicker">Teaching</p><h3>Attendance, scores and report cards</h3><p>Daily registers, assessment weights, score entry, results, finalisation and printable report cards.</p></a>
  <a class="card" href="#/module-finance"><p class="card-kicker">Finance</p><h3>Fees, bills and payments</h3><p>The fee catalogue, mass billing, online checkout, manual payments, receipts, refunds and reports.</p></a>
  <a class="card" href="#/module-communication"><p class="card-kicker">Communication</p><h3>News, announcements and forms</h3><p>School news, multi-channel broadcasts, internal messages, forms and in-app alerts.</p></a>
  <a class="card" href="#/module-reports"><p class="card-kicker">Operations</p><h3>Reports, files, audit and support</h3><p>Requested reports, the media library, an audit trail and the support desk.</p></a>
</div>

<h2 id="who-this-is-for">Who this handbook is for</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>If you are&hellip;</th><th>Start here</th><th>Then</th></tr></thead>
  <tbody>
    <tr><td><strong>Opening a new school</strong></td><td><a href="#/setup">Setup order &amp; prerequisites</a></td><td>Work through the interactive checklist, then enroll students.</td></tr>
    <tr><td><strong>The school owner or administrator</strong></td><td><a href="#/role-leadership">Leadership role guide</a></td><td><a href="#/module-access">Users, roles &amp; branches</a>, <a href="#/module-settings">Organization settings</a>.</td></tr>
    <tr><td><strong>A principal or vice principal</strong></td><td><a href="#/role-leadership">Leadership role guide</a></td><td><a href="#/workflow-report-cards">Producing report cards</a>, <a href="#/module-audit">Audit history</a>.</td></tr>
    <tr><td><strong>A teacher or class teacher</strong></td><td><a href="#/role-teaching">Teaching role guide</a></td><td><a href="#/module-attendance">Attendance</a>, <a href="#/module-grading">Scores &amp; grading</a>.</td></tr>
    <tr><td><strong>An accountant or bursar</strong></td><td><a href="#/role-operations">Operations role guide</a></td><td><a href="#/workflow-fees">Billing and collecting fees</a>.</td></tr>
    <tr><td><strong>A parent or student</strong></td><td><a href="#/role-family">Family &amp; learner guide</a></td><td>Results, attendance, bills and forms.</td></tr>
  </tbody>
</table>
</div>

<h2 id="how-to-use">How to use this handbook</h2>
<ul>
  <li><strong>Search everything.</strong> Press <kbd>Ctrl</kbd> + <kbd>K</kbd> (or <kbd>/</kbd>) and type a screen name, a task, a status or a permission code. Results include matching text and jump straight to the section.</li>
  <li><strong>Follow the three-column layout.</strong> The left column is the full manual; the middle is the page; the right column follows the headings on the page.</li>
  <li><strong>Use deep links.</strong> Every heading has a link button. Copy it to send a colleague to the exact paragraph.</li>
  <li><strong>Check the evidence line.</strong> Each page states how it was verified. Genuine screenshots accompany the pages where the demo school has a suitable state; the <a href="#/screenshots">coverage page</a> lists what is captured and what remains pending.</li>
  <li><strong>Print or save as PDF.</strong> Use the print button in the top bar. Navigation and controls are removed automatically.</li>
</ul>

<h2 id="the-shape-of-the-system">The shape of the system</h2>
<figure>
  <img class="diagram" src="assets/diagrams/architecture.svg" alt="Diagram: staff, parents and students use the web app, which calls the School OS API; the API stores data in PostgreSQL and connects to file storage, messaging providers and a payment gateway.">
  <figcaption><strong>One application, many schools.</strong> The browser app talks to a single API. Every request is scoped to the school in the address and the branch selected in the top bar. Authorization is decided by permission codes on the server, not by role names.</figcaption>
</figure>

<div class="callout note">
  <p class="callout-title">A note on the name</p>
  <p><strong>School OS</strong> is the product name used by the application, the repository and this handbook. Some earlier builds referred to the product as <strong>Aula</strong>; they are the same application.</p>
</div>

<h2 id="what-is-not-here">What this handbook does not claim</h2>
<p>This is a documentation build, not a product announcement. It describes only behaviour that could be traced to the application source, the API contract or the database migrations. Screenshots are genuine captures from the running application, and states without a suitable demo state are left pending rather than invented. There are no invented features, permissions or menu paths.</p>
<p>Read <a href="#/about-docs">About this documentation</a> for the exact sources inspected and the known gaps.</p>
`
  });

  DOCS.add({
    slug: 'getting-started',
    title: 'Getting started',
    group: 'start',
    order: 2,
    summary: 'Sign in, find your way around the shell, and understand why the menu looks different for every person.',
    evidence: 'Verified in login, app shell, dashboard and navigation source',
    body: `
<p class="lead">School OS opens on a school-specific address. Once you sign in, the application shows only the areas your permissions allow, scoped to the branch you are working in.</p>

<h2 id="sign-in">Sign in</h2>
<ol class="steps">
  <li><strong>Open your school's address.</strong><p>Addresses follow the pattern <code>/{schoolSlug}/login</code>. The bare site root is a school picker; registration lives at <code>/register</code>.</p></li>
  <li><strong>Enter your email and password.</strong><p>Use the account your school created for you. Staff accounts are created from the Staff page; parents and students are linked to their own records.</p></li>
  <li><strong>Complete two-factor authentication if it is on.</strong><p>Enter the six-digit code from your authenticator app, or use one of the one-time recovery codes. A challenge expires after five minutes; if it lapses, sign in again.</p></li>
  <li><strong>Choose a branch if asked.</strong><p>People who work across campuses can switch branches from the top bar. Everyone else lands in the branch their assignment applies to.</p></li>
</ol>

<div class="callout tip">
  <p class="callout-title">First sign-in</p>
  <p>Change the temporary password you were given. Then open <a href="#/module-legal-security">Security</a> and set up two-factor authentication so a lost password is not the only thing protecting your account.</p>
</div>

<h2 id="the-shell">The application shell</h2>
<p>Every signed-in screen shares the same frame:</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Area</th><th>What it does</th></tr></thead>
  <tbody>
    <tr><td><strong>Left navigation</strong></td><td>Groups screens into Overview, People, Academics, Teaching, Finance, Communication, Library &amp; insights, Administration, Help and Account. An item appears only when you hold a permission that opens it.</td></tr>
    <tr><td><strong>Branch switcher</strong></td><td>Shows the active branch. With more than one branch, it lists the branches you can enter. Everything on screen belongs to the active branch.</td></tr>
    <tr><td><strong>Search / command area</strong></td><td>The handbook search is separate from the app. In the product, use the navigation and page filters; there is no global command palette documented here.</td></tr>
    <tr><td><strong>Alerts</strong></td><td>The bell opens notifications addressed to you or your groups.</td></tr>
    <tr><td><strong>Account menu</strong></td><td>Theme choice, security settings, and sign out. Owners and administrators may also see organisation-level actions.</td></tr>
    <tr><td><strong>Page header</strong></td><td>Title, a one-line description, and the primary action for that screen. Actions you cannot perform are hidden, not merely disabled.</td></tr>
  </tbody>
</table>
</div>

<h2 id="dashboard">Your dashboard</h2>
<p>The dashboard is the one screen everyone with an account can reach. It greets you by first name and shows the branch you are working in. Depending on your permissions, it includes:</p>
<ul>
  <li><strong>Students</strong> and <strong>People with accounts</strong> &mdash; two headline counts for the active branch.</li>
  <li><strong>Where to next</strong> &mdash; up to eight destinations your permissions open, grouped by navigation area.</li>
  <li><strong>Your access here</strong> &mdash; the roles that apply in this branch, whether each is school-wide or branch-only, and how many permissions it carries.</li>
</ul>
<p>If the page says <em>Nothing is assigned to you in this branch yet</em>, you have signed in correctly but hold no applicable role there. A school administrator needs to assign one.</p>

<h2 id="why-menus-differ">Why two people see different menus</h2>
<p>Navigation is filtered by exact permission codes, checked against the active branch. A role is only a container: the application authorizes the permissions inside it, never the role's name. That has three practical consequences:</p>
<ol>
  <li>A custom role called "Principal" has no special power unless it contains the right permission codes.</li>
  <li>A built-in role can be edited by the school, so two schools may use "Teacher" differently.</li>
  <li>Removing one permission can hide an entire screen, because a screen's menu rule often requires the same codes its list request needs.</li>
</ol>
<p>Read <a href="#/access-scopes">Branches, roles and scopes</a> for the full model, or jump to the <a href="#/permissions">permission dictionary</a>.</p>

<h2 id="first-day">Your first day, by role</h2>
<div class="two-col">
  <div class="card">
    <p class="card-kicker">Teacher</p>
    <h3>Open your teaching day</h3>
    <ul class="small">
      <li>Check <strong>My schedule</strong> for today's lessons and duties.</li>
      <li>Take the register from <strong>Attendance</strong>.</li>
      <li>Enter scores from <strong>Scores &amp; grading</strong> once assessments are locked.</li>
      <li>Read <strong>News</strong> and your alerts.</li>
    </ul>
  </div>
  <div class="card">
    <p class="card-kicker">Administrator</p>
    <h3>Check the school is ready</h3>
    <ul class="small">
      <li>Confirm the current session and active term.</li>
      <li>Check staff have roles and classes have teachers.</li>
      <li>Review outstanding bills and unmarked registers.</li>
      <li>Open <strong>Audit history</strong> if something changed unexpectedly.</li>
    </ul>
  </div>
  <div class="card">
    <p class="card-kicker">Parent</p>
    <h3>See your child's week</h3>
    <ul class="small">
      <li><strong>My children</strong> shows timetables and assessment schedules.</li>
      <li><strong>Report cards</strong> shows published results.</li>
      <li><strong>Bills</strong> shows what is owed and allows online payment.</li>
      <li><strong>Forms</strong> lists anything the school needs from you.</li>
    </ul>
  </div>
  <div class="card">
    <p class="card-kicker">Accountant</p>
    <h3>Start with the money</h3>
    <ul class="small">
      <li>Confirm the session's <strong>fee catalogue</strong>.</li>
      <li>Generate bills for the term.</li>
      <li>Record or verify payments, then print receipts.</li>
      <li>Use <strong>Financial reports</strong> to see collection and balances.</li>
    </ul>
  </div>
</div>

<h2 id="sign-in-problems">If you cannot get in</h2>
<details class="faq"><summary>The school address does not open</summary><div class="faq-body"><p>Check the address includes the school slug, for example <code>/greenfield/login</code>. The bare root only shows the school picker and may not list private schools.</p></div></details>
<details class="faq"><summary>My password is rejected</summary><div class="faq-body"><p>Passwords are case-sensitive. If you were given a temporary password, copy it exactly. After several failures the server may rate-limit attempts; wait and try again. A school administrator with <code>USER_RESET_PASSWORD</code> can reset it.</p></div></details>
<details class="faq"><summary>My authenticator code is rejected</summary><div class="faq-body"><p>Check the device clock is automatic. If the code still fails, use a recovery code. Each recovery code works once. If you have none, ask an administrator to reset your account access.</p></div></details>
<details class="faq"><summary>I am signed in but the menu is nearly empty</summary><div class="faq-body"><p>You have no role assignment that applies to this branch, or the role has no permissions. This is an access problem, not a loading problem. See <a href="#/troubleshooting">Troubleshooting</a>.</p></div></details>
`
  });

  DOCS.add({
    slug: 'setup',
    title: 'Setup order & prerequisites',
    group: 'start',
    order: 3,
    summary: 'The 15-step first-time setup, in the order the application expects, with the dependencies that make later steps fail when earlier ones are missing.',
    evidence: 'Verified against the onboarding model and each target screen',
    body: `
<p class="lead">School OS is built around dependencies. A term belongs to a session. A section belongs to a class and a session. A student needs a section. A bill needs a fee catalogue. Scores need locked assessments. Doing these out of order is the most common reason a new school feels broken.</p>

<figure>
  <img class="diagram" src="assets/diagrams/setup-dependency.svg" alt="Diagram of the 15 setup steps grouped into school year, classes and subjects, people and access, teaching setup, students and fees, and branding. Arrows show that sessions precede terms, classes precede sections, roles precede assignments, and terms and classes precede assessments.">
  <figcaption><strong>The setup spine.</strong> The six groups are the ones the product's own first-time guide uses. Optional steps are marked; everything else should be complete before staff and families start using the school.</figcaption>
</figure>

<h2 id="checklist">Interactive setup checklist</h2>
<p>Tick each step as you finish it. The checklist is stored in this browser only, so it is safe to use on a shared computer and will not change the school's data.</p>

<div class="checklist-shell" data-checklist="setup">
  <div class="checklist-head">
    <h3>First-time setup</h3>
    <span class="checklist-count" data-count>0 of 15 complete</span>
  </div>
  <div class="progress" role="progressbar" aria-label="Setup progress" aria-valuemin="0" aria-valuemax="100" aria-valuenow="0"><div class="progress-bar" data-bar></div></div>
  <ul class="checklist">
    <li><label><input type="checkbox" data-step="session"><span class="item-text"><span class="item-title">1. Create the academic session</span><span class="item-meta">Sessions &amp; terms &middot; New session &middot; then Make current</span></span></label></li>
    <li><label><input type="checkbox" data-step="terms"><span class="item-text"><span class="item-title">2. Add the terms</span><span class="item-meta">Sessions &amp; terms &middot; Add term &middot; dates inside the session</span></span></label></li>
    <li><label><input type="checkbox" data-step="classes"><span class="item-text"><span class="item-title">3. Create the classes</span><span class="item-meta">Classes &amp; sections &middot; New class &middot; name, level, order</span></span></label></li>
    <li><label><input type="checkbox" data-step="sections"><span class="item-text"><span class="item-title">4. Add sections to each class</span><span class="item-meta">Classes &amp; sections &middot; Sections tab &middot; New section</span></span></label></li>
    <li><label><input type="checkbox" data-step="subjects"><span class="item-text"><span class="item-title">5. Add the subjects</span><span class="item-meta">Subjects &middot; New subject &middot; name and short code</span></span></label></li>
    <li><label><input type="checkbox" data-step="role"><span class="item-text"><span class="item-title">6. Create a role and choose permissions</span><span class="item-meta">Roles &amp; permissions &middot; New role &middot; tick the job's permissions</span></span></label></li>
    <li><label><input type="checkbox" data-step="staff"><span class="item-text"><span class="item-title">7. Add a staff member</span><span class="item-meta">Staff &middot; Add staff member &middot; copy the temporary password once</span></span></label></li>
    <li><label><input type="checkbox" data-step="assign"><span class="item-text"><span class="item-title">8. Give the staff member a role</span><span class="item-meta">Staff &middot; row menu &middot; Assign a role &middot; branch or whole school</span></span></label></li>
    <li><label><input type="checkbox" data-step="verify"><span class="item-text"><span class="item-title">9. Check what they can see <span class="badge plain">Optional</span></span><span class="item-meta">Staff &middot; See full access &middot; confirm the permissions are intended</span></span></label></li>
    <li><label><input type="checkbox" data-step="curriculum"><span class="item-text"><span class="item-title">10. Assign subjects and teachers to sections</span><span class="item-meta">Classes &amp; sections &middot; section menu &middot; Subjects &amp; teachers</span></span></label></li>
    <li><label><input type="checkbox" data-step="grades"><span class="item-text"><span class="item-title">11. Set the grade scale</span><span class="item-meta">Scores &amp; grading &middot; Grade scale &middot; cover 0&ndash;100</span></span></label></li>
    <li><label><input type="checkbox" data-step="assessments"><span class="item-text"><span class="item-title">12. Set up assessments <span class="badge plain">Optional</span></span><span class="item-meta">Scores &amp; grading &middot; Assessment setup &middot; weights total 100%</span></span></label></li>
    <li><label><input type="checkbox" data-step="students"><span class="item-text"><span class="item-title">13. Enroll the students</span><span class="item-meta">Students &middot; Enroll student &middot; or Bulk upload</span></span></label></li>
    <li><label><input type="checkbox" data-step="fees"><span class="item-text"><span class="item-title">14. Add the fees <span class="badge plain">Optional</span></span><span class="item-meta">Finance &middot; Fees &middot; Add fee &middot; compulsory or optional</span></span></label></li>
    <li><label><input type="checkbox" data-step="identity"><span class="item-text"><span class="item-title">15. Add the logo and school details <span class="badge plain">Optional</span></span><span class="item-meta">Organization settings &middot; School details, logo, Appearance</span></span></label></li>
  </ul>
  <div class="checklist-actions">
    <button type="button" class="button" data-reset>Reset checklist</button>
    <span class="checklist-saved" data-saved></span>
  </div>
</div>

<h2 id="the-15-steps">The 15 steps in detail</h2>

<h3 id="group-year">Group 1 &mdash; Your school year</h3>
<p><strong>Why first:</strong> terms, classes, fees and results all belong to a session. Creating them before a current session exists leaves records in the wrong year.</p>
<ol class="steps">
  <li><strong>Create your academic session</strong><p>Go to <a href="#/module-sessions">Sessions &amp; terms</a> and choose <strong>New session</strong>. Name it the way people say it, such as 2026/2027, and set the start and end dates. Then open the row menu and choose <strong>Make current</strong>.</p><p class="small muted">Only one session is current at a time. Making another current moves the working year; it does not delete the old one.</p></li>
  <li><strong>Add the terms</strong><p>Select the session, choose <strong>Add term</strong>, and give each term a name, an order (1, 2, 3) and dates. Most schools use three terms. Dates outside the session trigger a warning but are not blocked, so check them.</p></li>
</ol>

<h3 id="group-structure">Group 2 &mdash; Classes and subjects</h3>
<ol class="steps" style="counter-reset: step 2">
  <li><strong>Create your classes</strong><p>In <a href="#/module-classes">Classes &amp; sections</a>, choose <strong>New class</strong>. Give it a name (JSS 1), a level (Creche, Nursery, Primary, Junior Secondary, Senior Secondary) and an order so classes sort youngest to oldest.</p></li>
  <li><strong>Add sections to each class</strong><p>Open the <strong>Sections</strong> tab and choose <strong>New section</strong>. Pick the class and session, name the section (A, B, Gold), set a capacity, and optionally a class teacher. A class with one group still needs one section.</p></li>
  <li><strong>Add your subjects</strong><p>Go to <a href="#/module-subjects">Subjects</a> and choose <strong>New subject</strong>. Enter the name and a short code such as MTH. Which classes take which subject is decided later, per section.</p></li>
</ol>

<h3 id="group-people">Group 3 &mdash; People and access</h3>
<ol class="steps" style="counter-reset: step 5">
  <li><strong>Create a role and choose its permissions</strong><p>In <a href="#/module-access">Roles &amp; permissions</a>, choose <strong>New role</strong>. Name it for the job and tick only what that job needs. The role editor can tick a whole area or search for one permission.</p><p class="small muted">Start small. Adding a permission later is easy; explaining why someone could delete a student is not.</p></li>
  <li><strong>Add a staff member</strong><p>On <a href="#/module-staff">Staff</a>, choose <strong>Add staff member</strong>. Enter first name, last name, email, phone and a temporary password. The password is shown once, so copy it before closing the dialog.</p></li>
  <li><strong>Give them a role</strong><p>Open the person's row menu and choose <strong>Assign a role</strong>. Choose the role and whether it applies to <strong>One branch</strong> or the <strong>Whole school</strong>. The Roles column updates immediately.</p></li>
  <li><strong>Check what they can see</strong> <span class="badge plain">Optional</span><p>Use <strong>See full access</strong> on the staff row to read the effective permissions in plain words. If something is missing or too broad, change the role and check again.</p></li>
</ol>

<h3 id="group-teaching">Group 4 &mdash; Teaching setup</h3>
<ol class="steps" style="counter-reset: step 9">
  <li><strong>Assign subjects and teachers to sections</strong><p>On the <strong>Sections</strong> tab, open a section's menu and choose <strong>Subjects &amp; teachers</strong>. Add each subject and the teacher who owns it. Repeat for every section. This is what lets a teacher enter scores and take attendance for that class.</p></li>
  <li><strong>Set your grade scale</strong><p>In <a href="#/module-grading">Scores &amp; grading</a>, open the <strong>Grade scale</strong> tab and choose <strong>Add grade</strong>. Cover every score from 0 to 100 without gaps. Report cards turn totals into grades and remarks using this scale.</p></li>
  <li><strong>Set up assessments</strong> <span class="badge plain">Optional</span><p>On the <strong>Assessment setup</strong> tab, choose a term and <strong>Set up assessments</strong>. Add each component (CA 1, CA 2, Exam) with a weight and maximum score. Weights must total exactly 100%. Lock the setup before teachers enter scores.</p></li>
</ol>

<h3 id="group-learners">Group 5 &mdash; Students and fees</h3>
<ol class="steps" style="counter-reset: step 12">
  <li><strong>Enroll your students</strong><p>On <a href="#/module-students">Students</a>, choose <strong>Enroll student</strong>. Fill in the student's details, then choose the session, term and class section. For many students, use <strong>Bulk upload</strong> and start from its template.</p></li>
  <li><strong>Add your fees</strong> <span class="badge plain">Optional</span><p>In <a href="#/module-finance">Finance &rarr; Fees</a>, choose <strong>Add fee</strong>. Name it, set the amount and choose whether it applies to every class or one class. Mark it compulsory if every student's bill should include it.</p></li>
</ol>

<h3 id="group-finish">Group 6 &mdash; Make it yours</h3>
<ol class="steps" style="counter-reset: step 14">
  <li><strong>Add your logo and school details</strong> <span class="badge plain">Optional</span><p>Open <a href="#/module-settings">Organization settings</a>. Check the school name and contact details, upload the logo, and choose colours under Appearance. The name and logo appear on report cards and documents.</p></li>
</ol>

<h2 id="role-bundles">Starting points for roles</h2>
<p>If you are not sure what a job needs, the product's setup guide offers three bundles. They are starting points, not fixed system roles: tick more or fewer permissions for your school.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Bundle</th><th>For</th><th>Permissions</th></tr></thead>
  <tbody>
    <tr><td><strong>Class teacher</strong></td><td>Takes attendance and enters scores for their own classes.</td><td><code>CLASS_VIEW</code>, <code>CLASS_SECTION_VIEW</code>, <code>SUBJECT_VIEW</code>, <code>STUDENT_VIEW</code>, <code>ATTENDANCE_VIEW</code>, <code>ATTENDANCE_MARK</code>, <code>ASSESSMENT_VIEW</code>, <code>SCORE_VIEW</code>, <code>SCORE_CREATE</code>, <code>SCORE_SUBMIT</code>, <code>CALENDAR_VIEW</code>, <code>ANNOUNCEMENT_VIEW</code></td></tr>
    <tr><td><strong>Bursar</strong></td><td>Sets fees, records payments and prints receipts.</td><td><code>STUDENT_VIEW</code>, <code>FEE_STRUCTURE_VIEW</code>, <code>FEE_VIEW</code>, <code>PAYMENT_VIEW</code>, <code>PAYMENT_RECORD</code>, <code>RECEIPT_VIEW</code>, <code>FINANCIAL_REPORT_VIEW</code></td></tr>
    <tr><td><strong>Admissions officer</strong></td><td>Enrolls students and links parents.</td><td><code>CLASS_VIEW</code>, <code>CLASS_SECTION_VIEW</code>, <code>STUDENT_VIEW</code>, <code>STUDENT_CREATE</code>, <code>STUDENT_UPDATE</code>, <code>USER_VIEW</code>, <code>PARENT_VIEW</code>, <code>PARENT_CREATE</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites by module</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Before you can&hellip;</th><th>You need</th></tr></thead>
  <tbody>
    <tr><td>Create a term</td><td>An academic session</td></tr>
    <tr><td>Create a section</td><td>A class, a session, and <code>CLASS_SECTION_CREATE</code> plus <code>CLASS_CREATE</code></td></tr>
    <tr><td>Assign a subject to a section</td><td>A subject, a staff member, <code>CURRICULUM_VIEW</code> and <code>CURRICULUM_MANAGE</code> plus <code>CLASS_CREATE</code></td></tr>
    <tr><td>Enroll a student</td><td>A session and term; a class section is strongly recommended but can be left empty and filled later</td></tr>
    <tr><td>Enter scores</td><td>Assessment configs for that term, class and subject, and those configs must be <strong>locked</strong></td></tr>
    <tr><td>Generate report cards</td><td>Scores, a grade scale covering 0&ndash;100, and <code>RESULT_GENERATE</code></td></tr>
    <tr><td>Generate bills</td><td>A fee catalogue for the session, and a term</td></tr>
    <tr><td>Publish a timetable</td><td>Periods, rooms, classes and subjects, then a published version</td></tr>
    <tr><td>Publish a form</td><td>A draft form with fields, and <code>FORM_PUBLISH</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="common-setup-mistakes">The five setup mistakes that cost the most time</h2>
<details class="faq"><summary>A session exists but nobody marked it current</summary><div class="faq-body"><p>New records may land in an unexpected year. Open the session row menu and choose <strong>Make current</strong>. The setup guide detects this and says so.</p></div></details>
<details class="faq"><summary>Classes were created, but no sections</summary><div class="faq-body"><p>Students, attendance and scores are tied to a section, not a class. Create at least one section per class per session before enrolling.</p></div></details>
<details class="faq"><summary>Staff were added but never assigned a role</summary><div class="faq-body"><p>Adding a staff member creates an account; it grants nothing. Assign a role from the staff row menu. Until then the person can sign in but sees almost nothing.</p></div></details>
<details class="faq"><summary>Assessments were set up but never locked</summary><div class="faq-body"><p>Score entry requires locked assessment configs. Lock each config, or use <strong>Lock this class</strong> to lock the class's setup in one action. Locking is not a draft state; check weights first.</p></div></details>
<details class="faq"><summary>Fees were added after bills were generated</summary><div class="faq-body"><p>Bills are a snapshot. Adding a fee later does not add it to existing bills, and generating again does not double-bill a fee a student already has. Check the catalogue before generating.</p></div></details>

<h2 id="after-setup">After setup: what to check weekly</h2>
<ul>
  <li>Registers are complete for every section that met.</li>
  <li>Assessment configs for the current term are locked before score entry.</li>
  <li>Score entry is progressing, and submitted scores are visible to the right teachers.</li>
  <li>Bills are generated for the term, and payments are allocated and receipted.</li>
  <li>News, announcements and forms reach the intended audience.</li>
  <li>Staff who left have had access removed, not just been marked inactive.</li>
</ul>
`
  });

  DOCS.add({
    slug: 'architecture',
    title: 'How School OS fits together',
    group: 'start',
    order: 4,
    summary: 'The moving parts behind the screens: a browser app, a permission-checked API, one database per school, and the services around them.',
    evidence: 'Verified in repository structure, API contract and migrations; infrastructure details marked as not verified',
    body: `
<p class="lead">You do not need this page to use School OS. It is here so administrators can reason about access, data and failure &mdash; and so anyone maintaining the documentation knows which claims are grounded in source.</p>

<figure>
  <img class="diagram" src="assets/diagrams/architecture.svg" alt="Architecture diagram: staff, parents and students use a React single-page app; it calls a Spring Boot REST API; the API uses PostgreSQL, file storage, messaging providers and a payment gateway. A dashed tenant boundary surrounds the API and database.">
  <figcaption><strong>Logical architecture.</strong> The diagram shows logical components verified from the repositories. It does not claim a particular hosting provider, region or network topology.</figcaption>
</figure>

<h2 id="components">The components</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Component</th><th>Repository / evidence</th><th>Responsibility</th></tr></thead>
  <tbody>
    <tr><td><strong>Web application</strong></td><td><code>school-os-frontend</code> &mdash; React, TanStack Router, Vite-style source layout</td><td>Renders every signed-in screen, keeps the active school and branch in the address and workspace state, and calls the API.</td></tr>
    <tr><td><strong>Admin application</strong></td><td><code>school-os-admin-frontend</code></td><td>Separate platform-level interface. It is outside the scope of this school handbook.</td></tr>
    <tr><td><strong>Mobile application</strong></td><td><code>school-os-mobile-app</code></td><td>Family-facing client. This handbook documents the web screens; mobile-only differences are not claimed.</td></tr>
    <tr><td><strong>API</strong></td><td><code>school-mgt-system</code> &mdash; Spring Boot, Flyway migrations</td><td>Owns authentication, authorization, validation, business rules and persistence. Every permission check that matters happens here.</td></tr>
    <tr><td><strong>Database</strong></td><td>PostgreSQL schema in <code>V1__init_schema.sql</code> onward</td><td>Stores organisations, branches, users, students, academic structure, scores, results, finance, communication and audit records.</td></tr>
    <tr><td><strong>API contract</strong></td><td><code>school-mgt-system-openapi_V17.json</code> / <code>.yaml</code></td><td>Defines the endpoints and payloads the frontend is generated against.</td></tr>
  </tbody>
</table>
</div>

<h2 id="tenancy">Tenancy: school, branch, scope</h2>
<p>Every signed-in URL starts with the school's slug: <code>/{schoolSlug}/students</code>. The router applies that slug before any child screen can send a request. Inside a school, records and people can belong to a <strong>branch</strong>. The active branch is chosen in the top bar and is part of every permission decision.</p>
<ul>
  <li><strong>Organisation</strong> &mdash; the school as a legal and billing entity. It owns users, roles, settings and branches.</li>
  <li><strong>Branch</strong> &mdash; a campus. Students, sections, fees and most operational records are branch-scoped.</li>
  <li><strong>Assignment scope</strong> &mdash; a role can apply to the whole organisation or to one branch. Some assignments can be narrowed further to specific classes, subjects or students.</li>
</ul>
<p>This is why a person can be a principal at one campus and a teacher at another, and why the same menu can look different after switching branches.</p>

<h2 id="authorization">Authorization in one paragraph</h2>
<p>The API authorizes by <strong>permission code</strong>, never by role name. A user holds one or more role assignments; each assignment names a role, a scope and optional resource limits. The effective permissions are the union of the permissions in the roles that apply to the active branch. The frontend uses the same codes to decide which menu items and buttons to show, but hiding a button is convenience, not security.</p>
<figure>
  <img class="diagram" src="assets/diagrams/access-model.svg" alt="Diagram: a user has role assignments; each assignment points to a role and a scope; the role contains permission codes; scope can be organisation-wide or a branch, with optional resource limits; the union becomes effective permissions.">
  <figcaption><strong>From person to permission.</strong> Read the full model in <a href="#/access-scopes">Branches, roles and scopes</a>.</figcaption>
</figure>

<h2 id="data-model">The core data model</h2>
<figure>
  <img class="diagram" src="assets/diagrams/academic-structure.svg" alt="Diagram: an academic session contains terms; classes contain sections for a session; students are enrolled in a section; subjects are assigned to sections with a teacher; assessments and results belong to a term, class and subject.">
  <figcaption><strong>Academic structure.</strong> Sessions and terms define time; classes and sections define place; subjects and curriculum define what is taught; assessments, scores and results define evidence.</figcaption>
</figure>
<p>The first migration establishes the backbone: organisations and branches; users, staff and parents; students and enrollments; sessions, terms, classes, sections and subjects; assessments, scores and results; fee structures, bills, payments and receipts; announcements, notifications and audit logs. Later migrations add timetable scheduling, assessment scheduling, forms, library loans, support tickets, media assets and legal acceptances.</p>

<h2 id="request-lifecycle">What happens when you open a screen</h2>
<ol class="steps">
  <li><strong>The route resolves the school.</strong><p>The slug in the address sets the tenant for every API call. A wrong or unknown slug fails before data loads.</p></li>
  <li><strong>The shell loads your access.</strong><p>Your assignments are filtered to the active branch. Navigation items whose permission rules do not match are not rendered.</p></li>
  <li><strong>The screen asks for its data.</strong><p>List calls often require the same permissions as the menu item, which is why removing one code can make a whole screen disappear rather than show an empty table.</p></li>
  <li><strong>The server checks again.</strong><p>Every request is authorized independently. A crafted request from a permitted-looking screen still fails if the permission or scope is missing.</p></li>
  <li><strong>The screen renders an honest state.</strong><p>Loading, error, empty and no-match states are distinct. An empty table usually means there is no data yet, not that access failed.</p></li>
</ol>

<h2 id="what-is-verified">What is and is not verified here</h2>
<div class="callout evidence">
  <p class="callout-title">Evidence boundary</p>
  <p><strong>Verified:</strong> repository structure, route table, navigation rules, permission catalogue, role seeds, core schema, and the UI strings of the screens documented in the module guides.</p>
  <p><strong>Not verified:</strong> hosting topology, queue or worker implementation, SMS/WhatsApp provider configuration, payment gateway account setup, backup and disaster-recovery arrangements, and any screen not present in the frontend route table. Those are deliberately not described as if they were known.</p>
</div>
`
  });

  DOCS.add({
    slug: 'about-docs',
    title: 'About this documentation',
    group: 'help',
    order: 1,
    summary: 'What was inspected, how claims were verified, how screenshots were captured, and how to keep this handbook true.',
    evidence: 'Documentation audit',
    body: `
<p class="lead">This handbook was written from the application itself, not from a marketing brief. Every screen path, menu label, permission code and role seed was traced to a file in the repository. This page records the method and the limits so future editors can extend the work without guessing.</p>

<h2 id="sources">Sources inspected</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Source</th><th>Used for</th></tr></thead>
  <tbody>
    <tr><td><code>school-os-frontend/src/app/navigation.ts</code></td><td>Exact sidebar groups, labels, paths and visibility rules.</td></tr>
    <tr><td><code>school-os-frontend/src/app/router.tsx</code></td><td>Every route, detail route, public page and which screens are built.</td></tr>
    <tr><td><code>school-os-frontend/src/lib/permissions/codes.ts</code></td><td>The 172-code frontend permission catalogue, module grouping and human labels.</td></tr>
    <tr><td><code>school-os-frontend/src/features/onboarding/onboarding-model.ts</code></td><td>The 15-step setup order, exact button labels, role bundles and completion signals.</td></tr>
    <tr><td><code>school-mgt-system/src/main/resources/db/migration/V22__dynamic_rbac.sql</code></td><td>Tenant roles, permission seeds and default role grants.</td></tr>
    <tr><td><code>V34</code>, <code>V35</code>, <code>V38</code>, <code>V42</code>, <code>V45</code>, <code>V46</code>, <code>V48</code>, <code>V50</code>, <code>V52</code>, <code>V53</code>, <code>V56</code></td><td>Later permission codes and the roles that receive them by default.</td></tr>
    <tr><td><code>V1__init_schema.sql</code></td><td>Core entity relationships and foreign keys.</td></tr>
    <tr><td>Feature pages under <code>src/features/</code></td><td>Screen titles, tabs, fields, actions, statuses, empty states and validation messages.</td></tr>
    <tr><td><code>school-mgt-system-openapi_V17.json</code> / <code>.yaml</code></td><td>Endpoint and payload names used to confirm behaviour described in the UI.</td></tr>
  </tbody>
</table>
</div>

<h2 id="method">How claims were checked</h2>
<ul>
  <li><strong>Paths and labels</strong> come from the navigation tree and route table, not from memory or screenshots.</li>
  <li><strong>Permissions</strong> come from the generated catalogue and the SQL seeds. The dictionary shows every code, its label, its module and the seeded roles that hold it.</li>
  <li><strong>Workflows</strong> follow the order enforced by the screens and the API, including states such as a term moving from Active to Locked to Archived, or an assessment config needing to be locked before score entry.</li>
  <li><strong>Warnings and edge cases</strong> quote the conditions the interface itself checks, such as weights totalling 100%, grade scales covering 0&ndash;100, or a section's class and session being unchangeable after creation.</li>
</ul>

<h2 id="screenshots">Screenshot evidence</h2>
<div class="callout note">
  <p class="callout-title">Genuine captures only</p>
  <p>Thirty screenshots in this build were taken from the running application in the Greenfield Academy demo workspace, using the school owner account and a verified parent session. Captions state the school, role and state shown. Eight module slots remain pending where the demo tenant has no suitable data; those slots were deliberately not filled with staged or unrelated images. The <a href="#/screenshots">screenshot coverage</a> page records the files and the remaining work.</p>
</div>

<h2 id="known-gaps">Known gaps and discrepancies</h2>
<ul>
  <li><strong>One database permission is not in the frontend catalogue.</strong> <code>NOTIFICATION_ADMIN_MANAGE</code> is seeded by <code>V48</code> and granted to the School Owner, but it does not appear in <code>codes.ts</code>. The dictionary documents the 172 frontend codes and calls out this extra code separately.</li>
  <li><strong>Role grants change over time.</strong> The role matrix merges the original V22 seeds with later default grants. Schools can edit built-in roles, so the matrix is a starting point, not a live view of any school.</li>
  <li><strong>Backend-only behaviour.</strong> Some rules are enforced by the API without a dedicated screen. This handbook describes the user-visible consequence and labels the rule as server-enforced where the UI does not show it.</li>
  <li><strong>Mobile and admin apps.</strong> Their screens are not documented here. The web application is the reference.</li>
  <li><strong>Browser verification.</strong> Captured screens were signed in and clicked through in the running app. Other interactive states were read from source and remain labelled as source-verified rather than screenshot-verified.</li>
</ul>

<h2 id="maintaining">Maintaining this handbook</h2>
<ol class="steps">
  <li><strong>Change content, not layout.</strong><p>Articles live in <code>assets/js/content-*.js</code>. Add or edit an object with <code>slug</code>, <code>title</code>, <code>group</code>, <code>order</code>, <code>summary</code>, <code>body</code> and <code>evidence</code>.</p></li>
  <li><strong>Keep the permission data in step with the catalogue.</strong><p>When <code>codes.ts</code> changes, update the arrays in <code>content-roles.js</code> and the role grant lists. The page count and filters are generated from that data.</p></li>
  <li><strong>Re-check the setup model.</strong><p>If <code>onboarding-model.ts</code> changes, update the checklist and the dependency diagram together.</p></li>
  <li><strong>Replace a pending screenshot only with a genuine one.</strong><p>Use the same school, branch and role described in the caption. Never stage data that implies a feature the product does not have.</p></li>
  <li><strong>Record the date.</strong><p>Update <code>DOCS.published</code> and the page footer when a substantive review is complete.</p></li>
</ol>

<h2 id="files">Deliverable files</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>File</th><th>Purpose</th></tr></thead>
  <tbody>
    <tr><td><code>index.html</code></td><td>Entry point. Opens directly from disk or from any static host.</td></tr>
    <tr><td><code>assets/css/docs.css</code></td><td>Design system, responsive layout, dark theme and print styles.</td></tr>
    <tr><td><code>assets/js/content-*.js</code></td><td>All article content, grouped by section.</td></tr>
    <tr><td><code>assets/js/app.js</code></td><td>Router, navigation, search, table of contents, theme, checklist and permission table.</td></tr>
    <tr><td><code>assets/diagrams/*.svg</code></td><td>Hand-authored diagrams. No runtime diagram library.</td></tr>
    <tr><td><code>assets/screenshots/*.png</code></td><td>Genuine application captures for states that exist in the demo tenant.</td></tr>
    <tr><td><code>README.md</code></td><td>How to open, host, extend and maintain the handbook.</td></tr>
    <tr><td><code>DOCUMENTATION_AUDIT.md</code></td><td>The evidence record, including the screenshot capture run and remaining gaps.</td></tr>
  </tbody>
</table>
</div>
`
  });
})();
