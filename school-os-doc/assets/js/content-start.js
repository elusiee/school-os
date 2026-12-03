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
  <li><strong>Confirm your school email if you registered the school.</strong><p>Registration sends a confirmation link to the owner's address. Until it is used, sign-in returns <code>EMAIL_NOT_VERIFIED</code> and the page shows <em>Please confirm your school email before signing in</em> with a <strong>Resend verification email</strong> button. Links expire after 24 hours and a resend can be requested at most once every 60 seconds. Staff accounts created from the Staff page are not gated by this check.</p></li>
  <li><strong>Complete two-factor authentication if it is on.</strong><p>Enter the six-digit code from your authenticator app, or use one of the one-time recovery codes. A challenge expires after five minutes; if it lapses, sign in again.</p></li>
  <li><strong>Choose a branch if asked.</strong><p>People who work across campuses can switch branches from the top bar. Everyone else lands in the branch their assignment applies to.</p></li>
</ol>

<div class="callout tip">
  <p class="callout-title">First sign-in</p>
  <p>Confirm your email if the school sent a registration confirmation link. Then change the temporary password you were given and open <a href="#/module-legal-security">Security</a> to set up two-factor authentication. Email confirmation and two-factor authentication are separate checks.</p>
</div>

<h2 id="the-shell">The application shell</h2>
<p>Every signed-in screen shares the same frame:</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Area</th><th>What it does</th></tr></thead>
  <tbody>
    <tr><td><strong>Left navigation</strong></td><td>Groups screens into Overview, People, Academics, Teaching, Finance, Communication, Library &amp; insights, Administration, Help and Account. An item appears only when you hold a permission that opens it.</td></tr>
    <tr><td><strong>Assignments</strong></td><td>Under Teaching for staff with an assignment permission: <code>/{schoolSlug}/assignments</code>. Create work, publish it, record completion, marks and feedback. Parents see <strong>Assignments</strong> under People at <code>/{schoolSlug}/child-assignments</code>.</td></tr>
    <tr><td><strong>Subscription &amp; limits</strong></td><td>Under Administration with <code>SCHOOL_SETTINGS_UPDATE</code>: <code>/{schoolSlug}/subscription</code>. Shows the current plan, resource limits and payment history.</td></tr>
    <tr><td><strong>Floating Setup guide button</strong></td><td>An eligible administrator sees <strong>Setup guide</strong> (or <strong>Setup complete</strong>) floating at the lower right. It opens the guided panel; after the guide is hidden, the same entry returns in the account menu. Narrow roles are never shown it.</td></tr>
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
<details class="faq"><summary>Sign-in says "Please confirm your school email before signing in"</summary><div class="faq-body"><p>This is the <code>EMAIL_NOT_VERIFIED</code> gate for a school owner who has not used the registration confirmation link. Open the email sent when the school was registered and follow its link. If it is gone, use <strong>Resend verification email</strong> on the sign-in page. Staff accounts are not gated: a teacher locked out by this message should contact the owner, not the other way round.</p></div></details>
<details class="faq"><summary>The confirmation link is invalid or has expired</summary><div class="faq-body"><p>Links are single-use and expire after 24 hours. The sign-in page shows a warning banner when a link has expired. Request a fresh link with <strong>Resend verification email</strong>; a further resend can be requested after 60 seconds.</p></div></details>
<details class="faq"><summary>The floating Setup guide button is missing</summary><div class="faq-body"><p>The guide appears only when at least three of its non-optional steps are available to you. A teacher, bursar or other narrow role sees nothing. If you hid the guide, reopen it from the account menu with <strong>Setup guide</strong>.</p></div></details>
`
  });

  DOCS.add({
    slug: 'setup',
    title: 'Setup order & prerequisites',
    group: 'start',
    order: 3,
    summary: 'The 21-step first-time setup in the product guide: Start here, Your school year, Classes and subjects, People and access, Teaching setup, Students and fees and Talk to your school, with the dependencies that make later steps fail when earlier ones are missing.',
    evidence: 'Verified against the onboarding model and each target screen',
    body: `
<p class="lead">School OS is built around dependencies. Everything starts with a branch, then a school year: a term belongs to a session, a section belongs to a class and a session, a student needs a section, a bill needs a fee catalogue, and scores need locked assessments. The guide's 21 steps fall into seven groups &mdash; Start here, Your school year, Classes and subjects, People and access, Teaching setup, Students and fees and Talk to your school &mdash; with optional finishing steps marked as such.</p>

<figure>
  <img class="diagram" src="assets/diagrams/setup-dependency.svg" alt="Diagram of the 21 setup steps grouped into Start here, Your school year, Classes and subjects, People and access, Teaching setup, Students and fees and Talk to your school. The branch comes first, before sessions, terms and the rest of the checklist.">
  <figcaption><strong>The setup spine.</strong> The seven groups carry the 21 steps of the product's own first-time guide. A branch comes first; optional steps are marked, and everything else should be complete before staff and families start using the school.</figcaption>
</figure>

<h2 id="checklist">Interactive setup checklist</h2>
<p>Tick each step as you finish it. The checklist is stored in this browser only, so it is safe to use on a shared computer and will not change the school's data.</p>

<div class="checklist-shell" data-checklist="setup">
  <div class="checklist-head">
    <h3>First-time setup</h3>
    <span class="checklist-count" data-count>0 of 21 complete</span>
  </div>
  <div class="progress" role="progressbar" aria-label="Setup progress" aria-valuemin="0" aria-valuemax="100" aria-valuenow="0"><div class="progress-bar" data-bar></div></div>
  <ul class="checklist">
    <li><label><input type="checkbox" data-step="branch"><span class="item-text"><span class="item-title">1. Create your first branch</span><span class="item-meta">Administration &rarr; Branches &rarr; Add branch &middot; name, optional code, address and time zone &middot; the plan limit may hide the button</span></span></label></li>
    <li><label><input type="checkbox" data-step="organization"><span class="item-text"><span class="item-title">2. Check your organization settings <span class="badge plain">Optional</span></span><span class="item-meta">Administration &rarr; Organization settings &middot; School details, Appearance, Names &amp; documents</span></span></label></li>
    <li><label><input type="checkbox" data-step="session"><span class="item-text"><span class="item-title">3. Create the academic session</span><span class="item-meta">Sessions &amp; terms &middot; New session &middot; then Make current</span></span></label></li>
    <li><label><input type="checkbox" data-step="terms"><span class="item-text"><span class="item-title">4. Add the terms</span><span class="item-meta">Sessions &amp; terms &middot; Add term &middot; dates inside the session</span></span></label></li>
    <li><label><input type="checkbox" data-step="classes"><span class="item-text"><span class="item-title">5. Create the classes</span><span class="item-meta">Classes &amp; sections &middot; New class &middot; name, level, order</span></span></label></li>
    <li><label><input type="checkbox" data-step="sections"><span class="item-text"><span class="item-title">6. Add sections to each class</span><span class="item-meta">Classes &amp; sections &middot; Sections tab &middot; New section</span></span></label></li>
    <li><label><input type="checkbox" data-step="subjects"><span class="item-text"><span class="item-title">7. Add the subjects</span><span class="item-meta">Subjects &middot; New subject &middot; name and short code</span></span></label></li>
    <li><label><input type="checkbox" data-step="role"><span class="item-text"><span class="item-title">8. Create a role and choose permissions</span><span class="item-meta">Roles &amp; permissions &middot; New role &middot; tick the job's permissions</span></span></label></li>
    <li><label><input type="checkbox" data-step="staff"><span class="item-text"><span class="item-title">9. Add a staff member</span><span class="item-meta">Staff &middot; Add staff member &middot; copy the temporary password once</span></span></label></li>
    <li><label><input type="checkbox" data-step="assign"><span class="item-text"><span class="item-title">10. Give the staff member a role</span><span class="item-meta">Staff &middot; row menu &middot; Assign a role &middot; branch or whole school</span></span></label></li>
    <li><label><input type="checkbox" data-step="verify"><span class="item-text"><span class="item-title">11. Check what they can see <span class="badge plain">Optional</span></span><span class="item-meta">Staff &middot; See full access &middot; confirm the permissions are intended</span></span></label></li>
    <li><label><input type="checkbox" data-step="curriculum"><span class="item-text"><span class="item-title">12. Assign subjects and teachers to sections</span><span class="item-meta">Classes &amp; sections &middot; section menu &middot; Subjects &amp; teachers</span></span></label></li>
    <li><label><input type="checkbox" data-step="grades"><span class="item-text"><span class="item-title">13. Set the grade scale</span><span class="item-meta">Scores &amp; grading &middot; Grade scale &middot; cover 0&ndash;100</span></span></label></li>
    <li><label><input type="checkbox" data-step="assessments"><span class="item-text"><span class="item-title">14. Set up assessments <span class="badge plain">Optional</span></span><span class="item-meta">Scores &amp; grading &middot; Assessment setup &middot; weights total 100%</span></span></label></li>
    <li><label><input type="checkbox" data-step="students"><span class="item-text"><span class="item-title">15. Enroll the students</span><span class="item-meta">Students &middot; Enroll student &middot; or Bulk upload</span></span></label></li>
    <li><label><input type="checkbox" data-step="fees"><span class="item-text"><span class="item-title">16. Add the fees <span class="badge plain">Optional</span></span><span class="item-meta">Finance &middot; Fees &middot; Add fee &middot; compulsory or optional</span></span></label></li>
    <li><label><input type="checkbox" data-step="calendar"><span class="item-text"><span class="item-title">17. Find the school calendar <span class="badge plain">Optional</span></span><span class="item-meta">Academics &rarr; Calendar &middot; events for the current session</span></span></label></li>
    <li><label><input type="checkbox" data-step="timetable"><span class="item-text"><span class="item-title">18. Build a timetable <span class="badge plain">Optional</span></span><span class="item-meta">Academics &rarr; Timetables &middot; New timetable &middot; add lessons, then publish</span></span></label></li>
    <li><label><input type="checkbox" data-step="attendance"><span class="item-text"><span class="item-title">19. Mark attendance <span class="badge plain">Optional</span></span><span class="item-meta">Teaching &rarr; Attendance &middot; Mark everyone present &middot; Save register</span></span></label></li>
    <li><label><input type="checkbox" data-step="reportCards"><span class="item-text"><span class="item-title">20. Find report cards <span class="badge plain">Optional</span></span><span class="item-meta">Teaching &rarr; Report cards &middot; Generate class results &middot; Download PDF or Print</span></span></label></li>
    <li><label><input type="checkbox" data-step="news"><span class="item-text"><span class="item-title">21. Post school news <span class="badge plain">Optional</span></span><span class="item-meta">Communication &rarr; News &middot; New post &middot; save as draft, then publish</span></span></label></li>
  </ul>
  <div class="checklist-actions">
    <button type="button" class="button" data-reset>Reset checklist</button>
    <span class="checklist-saved" data-saved></span>
  </div>
</div>

<h2 id="the-21-steps">The 21 steps in detail</h2>
<p class="small muted">The order and button labels below follow the product's own setup guide. Optional steps can wait; the floating guide counts only the steps your permissions allow you to do.</p>

<h3 id="group-start">Group 1 &mdash; Start here</h3>
<p><strong>Why first:</strong> School OS needs a branch before most screens have anywhere to put their data. Create one first, then everything else has a home.</p>
<ol class="steps">
  <li><strong>Create your first branch</strong><p>Open <a href="#/module-access">Branches</a> in the Administration menu and choose <strong>Add branch</strong>. Give it a name such as Main, and a short code if you use one. Address and time zone are optional. Click <strong>Add branch</strong> again to save; it becomes your active branch, shown at the top of the page.</p><p class="small muted">One branch is enough to begin. Add more campuses later from the same page. If your plan's branch limit is reached, the <strong>Add branch</strong> button is hidden and the page asks you to upgrade.</p></li>
  <li><strong>Check your organization settings</strong> <span class="badge plain">Optional</span><p>Open <a href="#/module-settings">Organization settings</a> in Administration. On <strong>School details</strong>, check the school name and contact details; open <strong>Appearance</strong> to choose colours, and <strong>Names &amp; documents</strong> for the name and logo used on report cards. Nothing here blocks the other steps, so you can come back at any time.</p></li>
</ol>

<h3 id="group-year">Group 2 &mdash; Your school year</h3>
<p><strong>Why first:</strong> terms, classes, fees and results all belong to a session. Creating them before a current session exists leaves records in the wrong year.</p>
<ol class="steps" style="counter-reset: step 3">
  <li><strong>Create your academic session</strong><p>Go to <a href="#/module-sessions">Sessions &amp; terms</a> and choose <strong>New session</strong>. Name it the way people say it, such as 2026/2027, set the start and end dates, then click <strong>Create session</strong>. Open the row menu and choose <strong>Make current</strong>.</p><p class="small muted">Only one session is current at a time. Making another current moves the working year; it does not delete the old one.</p></li>
  <li><strong>Add the terms</strong><p>Select the session, choose <strong>Add term</strong>, and give each term a name, an order (1, 2, 3) and dates inside the session. Most schools use three terms. Check the dates before saving.</p></li>
  <li><strong>Find the school calendar</strong> <span class="badge plain">Optional</span><p>Open <a href="#/module-calendar">Calendar</a> from the Academics menu and look at the events for the current session. It is a quick way to see holidays, closures and deadlines once the year is running.</p></li>
</ol>

<h3 id="group-structure">Group 3 &mdash; Classes and subjects</h3>
<ol class="steps" style="counter-reset: step 6">
  <li><strong>Create your classes</strong><p>In <a href="#/module-classes">Classes &amp; sections</a>, choose <strong>New class</strong>. Give it a name (JSS 1), a level (Creche, Nursery, Primary, Junior Secondary, Senior Secondary) and an order so classes sort youngest to oldest. Click <strong>Create class</strong> and repeat for each class.</p></li>
  <li><strong>Add sections to each class</strong><p>Open the <strong>Sections</strong> tab and choose <strong>New section</strong>. Pick the class and session, name the section (A, B, Gold), set a capacity, and optionally a class teacher. Click <strong>Create section</strong>. A class with one group still needs one section.</p></li>
  <li><strong>Add your subjects</strong><p>Go to <a href="#/module-subjects">Subjects</a> and choose <strong>New subject</strong>. Enter the name and a short code such as MTH, then click <strong>Create subject</strong>. Which classes take which subject is decided later, per section.</p></li>
</ol>

<h3 id="group-people">Group 4 &mdash; People and access</h3>
<ol class="steps" style="counter-reset: step 9">
  <li><strong>Create a role and choose its permissions</strong><p>In <a href="#/module-access">Roles &amp; permissions</a>, choose <strong>New role</strong>. Name it for the job and tick only what that job needs. The role editor can tick a whole area or search for one permission, then <strong>Create role</strong>.</p><p class="small muted">Start small. Adding a permission later is easy; explaining why someone could delete a student is not.</p></li>
  <li><strong>Add a staff member</strong><p>On <a href="#/module-staff">Staff</a>, choose <strong>Add staff member</strong>. Enter first name, last name, email, phone and a temporary password. The password is shown once, so copy it before closing the dialog.</p></li>
  <li><strong>Give them a role</strong><p>Open the person's row menu and choose <strong>Assign a role</strong>, then <strong>Assign role</strong>. Choose the role and whether it applies to <strong>One branch</strong> or the <strong>Whole school</strong>. The Roles column updates immediately.</p></li>
  <li><strong>Check what they can see</strong> <span class="badge plain">Optional</span><p>Use <strong>See full access</strong> on the staff row to read the effective permissions in plain words. If something is missing or too broad, change the role and check again.</p></li>
</ol>

<h3 id="group-teaching">Group 5 &mdash; Teaching setup</h3>
<ol class="steps" style="counter-reset: step 13">
  <li><strong>Assign subjects and teachers to sections</strong><p>On the <strong>Sections</strong> tab, open a section's menu and choose <strong>Subjects &amp; teachers</strong>, then <strong>Add a subject</strong>. Add each subject and the teacher who owns it. Repeat for every section. This is what lets a teacher enter scores and take attendance for that class; teachers appear in the list only after they have been added as staff.</p></li>
  <li><strong>Set your grade scale</strong><p>In <a href="#/module-grading">Scores &amp; grading</a>, open the <strong>Grade scale</strong> tab and choose <strong>Add grade</strong>. Cover every score from 0 to 100 without gaps. Report cards turn totals into grades and remarks using this scale.</p></li>
  <li><strong>Set up assessments</strong> <span class="badge plain">Optional</span><p>On the <strong>Assessment setup</strong> tab, choose a term and <strong>Set up assessments</strong>. Add each component (CA 1, CA 2, Exam) with a maximum score. Weights must total exactly 100%. Lock the setup before teachers enter scores.</p></li>
  <li><strong>Build a timetable</strong> <span class="badge plain">Optional</span><p>Open <a href="#/module-timetables">Timetables</a> from the Academics menu and choose <strong>New timetable</strong> for the session and term. Add lessons to the draft for each section, then publish the version. Teachers and families see it only after publication.</p></li>
  <li><strong>Mark attendance</strong> <span class="badge plain">Optional</span><p>Open <a href="#/module-attendance">Attendance</a> from the Teaching menu. Choose the section and date, use <strong>Mark everyone present</strong> when the whole class was in, change the exceptions, then <strong>Save register</strong>.</p></li>
  <li><strong>Find report cards</strong> <span class="badge plain">Optional</span><p>Open <a href="#/module-report-cards">Report cards</a> from the Teaching menu. Choose a student and a term, click <strong>Generate class results</strong> if needed, then use <strong>Download PDF</strong> or <strong>Print</strong>. Results need scores, a grade scale and the right permissions first.</p></li>
</ol>

<h3 id="group-learners">Group 6 &mdash; Students and fees</h3>
<ol class="steps" style="counter-reset: step 19">
  <li><strong>Enroll your students</strong><p>On <a href="#/module-students">Students</a>, choose <strong>Enroll student</strong>. Fill in the student's details, then choose the class section, session and term. For many students, use <strong>Bulk upload</strong> and start from its template. Add sections before students, because every student needs one.</p></li>
  <li><strong>Add your fees</strong> <span class="badge plain">Optional</span><p>In <a href="#/module-finance">Finance &rarr; Fees</a>, choose <strong>Add fee</strong>. Name it, set the amount and choose what it applies to. Mark it compulsory if every student's bill should include it; bills can then be created from the Bills page.</p></li>
</ol>

<h3 id="group-communication">Group 7 &mdash; Talk to your school</h3>
<ol class="steps" style="counter-reset: step 21">
  <li><strong>Post school news</strong> <span class="badge plain">Optional</span><p>Open <a href="#/module-news">News</a> from the Communication menu and choose <strong>New post</strong>. Write the message, set <strong>Who is it for?</strong> (leave as <strong>Everyone</strong> for the whole school), save it as a draft to check it, then publish when ready. News does not send email or SMS; use <a href="#/module-announcements">Announcements</a> for that.</p></li>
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
    <tr><td>Create most school records</td><td>At least one branch, created under Administration &rarr; Branches. The first branch becomes the active branch and gives other records somewhere to live.</td></tr>
    <tr><td>Sign in as the school owner after registration</td><td>Confirmation of the registration email address. Until then sign-in returns <code>EMAIL_NOT_VERIFIED</code>; staff accounts are not gated.</td></tr>
    <tr><td>Create a term</td><td>An academic session</td></tr>
    <tr><td>Create a section</td><td>A class, a session, and <code>CLASS_SECTION_CREATE</code> plus <code>CLASS_CREATE</code></td></tr>
    <tr><td>Assign a subject to a section</td><td>A subject, a staff member, <code>CURRICULUM_VIEW</code> and <code>CURRICULUM_MANAGE</code> plus <code>CLASS_CREATE</code></td></tr>
    <tr><td>Enroll a student</td><td>A session and term; a class section is strongly recommended but can be left empty and filled later</td></tr>
    <tr><td>Take a register or show a family schedule</td><td>Sections and enrolled students for the current session; a register has nowhere to put marks without students</td></tr>
    <tr><td>Enter scores</td><td>Assessment configs for that term, class and subject, and those configs must be <strong>locked</strong></td></tr>
    <tr><td>Generate report cards</td><td>Scores from locked assessments, generated results for the class and term, a grade scale covering 0&ndash;100, and <code>RESULT_GENERATE</code></td></tr>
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
    <tr><td><strong>API</strong></td><td><code>school-os-api</code> &mdash; Spring Boot, Flyway migrations</td><td>Owns authentication, authorization, validation, business rules and persistence. Every permission check that matters happens here.</td></tr>
    <tr><td><strong>Background worker</strong></td><td><code>AnnouncementWorker.java</code> and the <code>common/notification</code> package</td><td>Polls for due broadcasts, claims them safely across application instances, delivers each recipient once, recovers expired claims and finishes or retries a broadcast. It uses its own small scheduler so a long broadcast cannot block other scheduled jobs.</td></tr>
    <tr><td><strong>Database</strong></td><td>PostgreSQL schema in <code>V1__init_schema.sql</code> onward</td><td>Stores organisations, branches, users, students, academic structure, scores, results, finance, communication and audit records.</td></tr>
    <tr><td><strong>API contract</strong></td><td><code>school-os-api-openapi_V19.json</code> / <code>.yaml</code></td><td>Defines the endpoints and payloads the frontend is generated against. V19 adds school currency, payment settings and manual-payment operations; newer school modules still use hand-written clients.</td></tr>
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
  <p><strong>Verified:</strong> repository structure, route table, navigation rules, permission catalogue (198 codes), role seeds, core schema, and the UI strings of the screens documented in the module guides. Backend behaviour verified in source includes the announcement worker lifecycle and claim/recovery logic (<code>AnnouncementWorker</code>, <code>V40</code>), the owner email-verification gate and resend rules (<code>AuthService</code>, <code>V57</code>), assignment tables and permissions (<code>V60</code>), the one-active-term rule and organization dashboard (<code>V64</code>), gate movements and verified pickup (<code>V65</code>), report-card designer templates and custom data (<code>V69</code>), report-card fee policies (<code>V70</code> and <code>V71</code>), and the structured one-shot administrator bootstrap diagnostics (<code>BootstrapDiagnostics</code>).</p>
  <p><strong>Not verified:</strong> hosting topology, SMS/WhatsApp provider configuration, payment gateway account setup, backup and disaster-recovery arrangements, and any screen not present in the frontend route table. The worker's runtime settings are read from configuration, so enabled state, poll interval and batch size in a particular deployment are not claimed here.</p>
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
    <tr><td><code>school-os-frontend/src/lib/permissions/codes.ts</code></td><td>The 198-code frontend permission catalogue, module grouping and human labels.</td></tr>
    <tr><td><code>school-os-frontend/src/features/onboarding/onboarding-model.ts</code></td><td>The 21-step setup order, its seven groups, exact button labels, role bundles and completion signals.</td></tr>
    <tr><td><code>school-os-frontend/src/features/auth/login-page.tsx</code></td><td>The sign-in email gate, the confirmation banners and <strong>Resend verification email</strong> action.</td></tr>
    <tr><td><code>school-os-api/src/main/resources/db/migration/V22__dynamic_rbac.sql</code></td><td>Tenant roles, permission seeds and default role grants.</td></tr>
    <tr><td><code>V34</code> through <code>V71</code></td><td>Later permission codes and grants, the announcement worker lifecycle (<code>V40</code>), school registration email verification (<code>V57</code>), assignments (<code>V60</code>), teacher-scope backfill (<code>V61</code>), the organization dashboard and one-active-term rule (<code>V64</code>), gate and pickup safety (<code>V65</code>), student ID cards (<code>V67</code> and <code>V68</code>), the report-card designer (<code>V69</code>) and report-card fee visibility and access policy (<code>V70</code> and <code>V71</code>).</td></tr>
    <tr><td><code>V1__init_schema.sql</code></td><td>Core entity relationships and foreign keys.</td></tr>
    <tr><td><code>AuthService.java</code> and <code>BootstrapDiagnostics.java</code></td><td>Owner email confirmation and resend rules; structured one-shot platform administrator bootstrap logs.</td></tr>
    <tr><td><code>AnnouncementWorker.java</code> and the <code>common/notification</code> package</td><td>Broadcast claiming, delivery, retry, recovery and worker shutdown behaviour.</td></tr>
    <tr><td>Feature pages under <code>src/features/</code></td><td>Screen titles, tabs, fields, actions, statuses, empty states and validation messages.</td></tr>
    <tr><td><code>school-os-api-openapi_V19.json</code> / <code>.yaml</code></td><td>Endpoint and payload names used to confirm behaviour described in the UI.</td></tr>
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
  <p>Thirty screenshots in this build were taken from the running application in the Greenfield Academy demo workspace, using the school owner account and a verified parent session. Captions state the school, role and state shown. Ten module slots remain pending where the demo tenant has no suitable data, including assignments and subscription; the newer Gate, child safety, organization overview, designer and student ID card screens also have no genuine capture yet. Those slots were deliberately not filled with staged or unrelated images. The <a href="#/screenshots">screenshot coverage</a> page records the files and the remaining work.</p>
</div>

<h2 id="known-gaps">Known gaps and discrepancies</h2>
<ul>
  <li><strong>One database permission is not in the frontend catalogue.</strong> <code>NOTIFICATION_ADMIN_MANAGE</code> is seeded by <code>V48</code> and granted to the School Owner, but it does not appear in <code>codes.ts</code>. The dictionary documents the 198 frontend codes and calls out this extra code separately.</li>
  <li><strong>Role grants change over time.</strong> The role matrix merges the original V22 seeds with later default grants: the eight assignment codes from <code>V60</code>, the organization dashboard code from <code>V64</code>, the gate and pickup codes from <code>V65</code>, and the report-card designer codes from <code>V69</code>. Schools can edit built-in roles, so the matrix is a starting point, not a live view of any school.</li>
  <li><strong>Not every screen is in the exported contract.</strong> Gate, student ID cards, the report-card designer, signatories and the fee policy use hand-written API clients in the frontend; their paths and rules were read from the source modules and migrations rather than from the V19 export.</li>
  <li><strong>Backend-only behaviour.</strong> Some rules are enforced by the API without a dedicated screen. This handbook describes the user-visible consequence and labels the rule as server-enforced where the UI does not show it. The worker's poll interval, batch size and enabled flag are deployment settings, so exact runtime values are not claimed.</li>
  <li><strong>Remote content can replace this text.</strong> If the API publishes a handbook payload, <code>docs-remote.js</code> fetches <code>/api/v1/public/docs/articles</code> and swaps the articles after sanitising their HTML. If that request fails or the site is opened from disk, the bundled articles in these files remain the offline fallback.</li>
  <li><strong>Mobile and admin apps.</strong> Their screens are not documented here except where a public or platform endpoint is named. The web application is the reference.</li>
  <li><strong>Browser verification.</strong> Captured screens were signed in and clicked through in the running app. Other interactive states, including the email gate, worker lifecycle and bootstrap diagnostics, were read from source and remain labelled as source-verified rather than screenshot-verified.</li>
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
