/* Help: troubleshooting, FAQ, reference and screenshot coverage. */
(function () {
  'use strict';

  DOCS.add({
    slug: 'troubleshooting',
    title: 'Troubleshooting handbook',
    group: 'help',
    order: 2,
    summary: 'Symptom, likely cause, how to confirm it, and the shortest safe fix for the problems schools actually report.',
    evidence: 'Compiled from verified validation rules and access behaviour',
    body: `
<p class="lead">Most problems fall into four families: wrong branch, missing prerequisite, missing permission, or a locked state. Check those before assuming a defect. Where a fix needs a permission you do not hold, stop and ask rather than working around it.</p>

<div class="callout note">
  <p class="callout-title">How to use this page</p>
  <p>Find the symptom in the table, then read the matching section. Confirm the cause before changing anything. If the confirmation step fails, open a <a href="#/module-support">support ticket</a> with the exact screen, time and error text.</p>
</div>

<h2 id="quick">Quick triage</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Symptom</th><th>First check</th></tr></thead>
  <tbody>
    <tr><td>Menu is empty or short</td><td>Active branch and role assignment</td></tr>
    <tr><td>Button missing</td><td>Permission code for that action</td></tr>
    <tr><td>Button visible but action is refused</td><td>Assignment scope and server check</td></tr>
    <tr><td>List is empty</td><td>Filters, branch and prerequisite records</td></tr>
    <tr><td>Cannot create something</td><td>Its parent record and term state</td></tr>
    <tr><td>Cannot change something</td><td>Locked, finalised or archived state</td></tr>
    <tr><td>Family cannot see something</td><td>Published state and the parent-child link</td></tr>
    <tr><td>Owner cannot sign in</td><td>Unconfirmed registration email (<code>EMAIL_NOT_VERIFIED</code>)</td></tr>
    <tr><td>Add branch is hidden</td><td>Plan branch limit or missing <code>BRANCH_CREATE</code></td></tr>
    <tr><td>Announcement stays Queued or Sending</td><td>Worker poll, channel configuration or a failed delivery</td></tr>
    <tr><td>Admin bootstrap failed</td><td>The exact <code>BOOTSTRAP FAILED stage=...</code> log line</td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access and sign-in</h2>
<details class="faq" open><summary>The menu is almost empty after signing in</summary><div class="faq-body">
<p><strong>Likely cause:</strong> no role assignment that applies in the active branch, or a role with no permissions.</p>
<p><strong>Confirm:</strong> open the dashboard and read <em>Your access here</em>. If it says nothing is assigned, this is the cause. If a role is listed, open <a href="#/module-access">Roles &amp; permissions</a> and check what that role contains.</p>
<p><strong>Fix:</strong> a school administrator assigns a role with the correct branch scope. Refresh or sign in again after the change.</p>
</div></details>

<details class="faq"><summary>I am told I do not have permission on a screen I can see</summary><div class="faq-body">
<p><strong>Likely cause:</strong> the menu rule and the action use different permission codes, or your assignment is limited to a resource outside this record.</p>
<p><strong>Confirm:</strong> ask an administrator to run <strong>See full access</strong> on your account, or check your roles against the <a href="#/permissions">permission dictionary</a>.</p>
<p><strong>Fix:</strong> add the action permission to the role, or widen/replace the assignment. Do not share another person's account.</p>
</div></details>

<details class="faq"><summary>I can see another campus's data</summary><div class="faq-body">
<p><strong>Likely cause:</strong> a Whole school assignment where a One branch assignment was intended.</p>
<p><strong>Confirm:</strong> open your access summary and read the scope of each assignment.</p>
<p><strong>Fix:</strong> ask an administrator to replace the assignment. Switch to the correct branch in the top bar in the meantime; do not edit records outside your responsibility.</p>
</div></details>

<details class="faq"><summary>My temporary password does not work</summary><div class="faq-body">
<p><strong>Likely cause:</strong> it was copied with hidden spaces, or it has already been replaced.</p>
<p><strong>Confirm:</strong> try pasting into a plain text field first. Passwords are case-sensitive.</p>
<p><strong>Fix:</strong> a user administrator with <code>USER_RESET_PASSWORD</code> issues a new temporary password. It is shown once.</p>
</div></details>

<details class="faq"><summary>Sign-in says "Please confirm your school email before signing in"</summary><div class="faq-body">
<p><strong>Likely cause:</strong> this owner account was created by school registration and the confirmation link has not been used. The API returns <code>EMAIL_NOT_VERIFIED</code> (HTTP 403). Staff accounts created from the Staff page are never gated by this check, so a teacher seeing this message is using the wrong account.</p>
<p><strong>Confirm:</strong> look for the registration email and for the warning banner on the sign-in page. A second banner appears when a link has expired.</p>
<p><strong>Fix:</strong> open the confirmation link, or choose <strong>Resend verification email</strong> on the sign-in page. Links expire after 24 hours; a resend can be requested at most once every 60 seconds and invalidates earlier outstanding links.</p>
</div></details>

<details class="faq"><summary>My authenticator code is rejected</summary><div class="faq-body">
<p><strong>Likely cause:</strong> device clock drift, or a code from the wrong account.</p>
<p><strong>Confirm:</strong> set the device clock to automatic and try the next code. Then try one unused recovery code.</p>
<p><strong>Fix:</strong> if both fail, an administrator must help you regain access. Recovery codes work once and cannot be reused.</p>
</div></details>

<details class="faq"><summary>Two-factor setup will not complete</summary><div class="faq-body">
<p><strong>Likely cause:</strong> setup was started but no valid six-digit code was confirmed, or the server does not have two-factor available.</p>
<p><strong>Confirm:</strong> a 503-style message means the feature is unavailable on this server, not that your code is wrong.</p>
<p><strong>Fix:</strong> retry setup later, or report the message through <a href="#/module-support">Support</a>. Do not disable security controls to work around it.</p>
</div></details>

<h2 id="setup-problems">Setup and prerequisites</h2>
<details class="faq"><summary>There is no branch to work in, or Add branch is hidden</summary><div class="faq-body">
<p><strong>Likely cause:</strong> no branch has been created yet, your plan's branch limit is reached, or you lack <code>BRANCH_CREATE</code>.</p>
<p><strong>Confirm:</strong> open Administration &rarr; Branches. With a limit reached the page says the plan's branch limit has been reached; with no permission the button is absent. Check <a href="#/module-subscription">Subscription &amp; limits</a> for the current plan.</p>
<p><strong>Fix:</strong> create the first branch with Name, optional Branch code, Address and Time zone, or ask the owner to raise the plan limit or grant the permission. Most later records have nowhere to live until a branch exists.</p>
</div></details>

<details class="faq"><summary>Enrollment cannot find a class section</summary><div class="faq-body">
<p><strong>Likely cause:</strong> no section exists for the selected session.</p>
<p><strong>Confirm:</strong> open <a href="#/module-classes">Classes &amp; sections</a>, Sections tab, and filter by that session.</p>
<p><strong>Fix:</strong> create the section, then return to enrollment. Leaving the section empty is allowed but postpones attendance and scores.</p>
</div></details>

<details class="faq"><summary>Students are missing from a register</summary><div class="faq-body">
<p><strong>Likely cause:</strong> not enrolled in that session, or enrolled in a different section.</p>
<p><strong>Confirm:</strong> open the student record and read the enrollment history for the current session.</p>
<p><strong>Fix:</strong> enroll or transfer the student. A transfer changes placement but does not erase earlier attendance.</p>
</div></details>

<details class="faq"><summary>A new session exists, but records still land in the old year</summary><div class="faq-body">
<p><strong>Likely cause:</strong> the new session was created but never made current.</p>
<p><strong>Confirm:</strong> check which session is marked current in <a href="#/module-sessions">Sessions &amp; terms</a>.</p>
<p><strong>Fix:</strong> choose <strong>Make current</strong>, then re-check anything created in the meantime.</p>
</div></details>

<details class="faq"><summary>I cannot edit a section's class or session</summary><div class="faq-body">
<p><strong>Likely cause:</strong> this is a deliberate constraint. A section's class and session are fixed after creation.</p>
<p><strong>Confirm:</strong> the fields are not editable rather than merely refusing to save.</p>
<p><strong>Fix:</strong> create a new section for the correct class/session and move the students. Do not attempt to recreate history.</p>
</div></details>

<h2 id="teaching">Attendance, scores and results</h2>
<details class="faq"><summary>Score entry is unavailable</summary><div class="faq-body">
<p><strong>Likely cause:</strong> the assessment configuration for that term, class and subject is not locked.</p>
<p><strong>Confirm:</strong> open <a href="#/module-grading">Scores &amp; grading</a>, Assessment setup, and read the configuration state.</p>
<p><strong>Fix:</strong> check the weights total 100%, then lock the configuration or <strong>Lock this class</strong>.</p>
</div></details>

<details class="faq"><summary>The assessment setup will not save</summary><div class="faq-body">
<p><strong>Likely cause:</strong> weights do not total exactly 100%, or a component has no maximum score.</p>
<p><strong>Confirm:</strong> add the weights manually before saving.</p>
<p><strong>Fix:</strong> adjust the components. Locking an incorrect setup only hides the problem until results are generated.</p>
</div></details>

<details class="faq"><summary>A student has a total but no grade</summary><div class="faq-body">
<p><strong>Likely cause:</strong> the grade scale has a gap or does not reach 0&ndash;100.</p>
<p><strong>Confirm:</strong> open the Grade scale tab and compare the bands with the student's total.</p>
<p><strong>Fix:</strong> complete the scale, then regenerate the class results. Correct the result with a reason only if regeneration is not possible.</p>
</div></details>

<details class="faq"><summary>Report cards show the wrong numbers</summary><div class="faq-body">
<p><strong>Likely cause:</strong> results were generated before all scores were entered, a weight is wrong, or a score was changed afterwards.</p>
<p><strong>Confirm:</strong> compare the result with the score sheet for one student and one component.</p>
<p><strong>Fix:</strong> unpublish if families can see it, correct scores or setup with the right authority, regenerate and review. If an individual exception is genuine, use Correct this result with reason.</p>
</div></details>

<details class="faq"><summary>I cannot unlock an assessment configuration</summary><div class="faq-body">
<p><strong>Likely cause:</strong> <code>ASSESSMENT_CONFIG_UNLOCK</code> is intentionally restricted, normally to the owner.</p>
<p><strong>Confirm:</strong> check the permission dictionary and your access summary.</p>
<p><strong>Fix:</strong> escalate. Unlocking after results exist can invalidate published reports; it is not a routine correction.</p>
</div></details>

<details class="faq"><summary>A register cannot be corrected</summary><div class="faq-body">
<p><strong>Likely cause:</strong> missing <code>ATTENDANCE_UPDATE</code>, or the term is locked or archived.</p>
<p><strong>Confirm:</strong> try a different date in the same term; if that also fails, the state is the cause.</p>
<p><strong>Fix:</strong> ask an administrator. Do not create a second register to mask the first.</p>
</div></details>

<h2 id="money">Fees, bills and payments</h2>
<details class="faq"><summary>Bills are empty after generating</summary><div class="faq-body">
<p><strong>Likely cause:</strong> no compulsory fees for the session, no enrolled students, or the wrong term selected.</p>
<p><strong>Confirm:</strong> check the fee catalogue and the term selector.</p>
<p><strong>Fix:</strong> add compulsory fees and generate again for the correct term.</p>
</div></details>

<details class="faq"><summary>A fee added today is not on existing bills</summary><div class="faq-body">
<p><strong>Likely cause:</strong> bills are a snapshot taken at generation.</p>
<p><strong>Confirm:</strong> compare the bill date with the fee creation date.</p>
<p><strong>Fix:</strong> generate again for that term; existing fees are not duplicated.</p>
</div></details>

<details class="faq"><summary>The same student was charged twice</summary><div class="faq-body">
<p><strong>Likely cause:</strong> usually a duplicate manual payment, not a duplicate bill.</p>
<p><strong>Confirm:</strong> open the bill and inspect the payment allocations and timestamps.</p>
<p><strong>Fix:</strong> reverse the duplicate with a reason. Do not delete it; the trail is the evidence.</p>
</div></details>

<details class="faq"><summary>An online payment is stuck</summary><div class="faq-body">
<p><strong>Likely cause:</strong> the provider has not confirmed, or verification failed.</p>
<p><strong>Confirm:</strong> open the payment and read its status and reference.</p>
<p><strong>Fix:</strong> verify again. If it still fails, raise a support ticket with the reference. Do not record a manual payment as a shortcut.</p>
</div></details>

<details class="faq"><summary>A refund is not reflected in the bill balance</summary><div class="faq-body">
<p><strong>Likely cause:</strong> a refund records the return of money separately; it may not reopen the original allocation the way a reversal does.</p>
<p><strong>Confirm:</strong> open the bill and read the allocations and balance.</p>
<p><strong>Fix:</strong> if the balance is genuinely wrong, escalate with the payment reference rather than recording another payment.</p>
</div></details>

<h2 id="communication">Communication</h2>
<details class="faq"><summary>An announcement failed for everyone</summary><div class="faq-body">
<p><strong>Likely cause:</strong> the channel is not configured, or the provider rejected the send.</p>
<p><strong>Confirm:</strong> check whether another channel (in-app) succeeded, and read the failure details.</p>
<p><strong>Fix:</strong> report it through <a href="#/module-support">Support</a>. Do not resend repeatedly; retries are limited and can duplicate successful deliveries.</p>
</div></details>

<details class="faq"><summary>An announcement stays Queued or Sending</summary><div class="faq-body">
<p><strong>Likely cause:</strong> the background worker has not claimed it yet, is still delivering recipients, or a claim is being recovered after a worker stopped.</p>
<p><strong>Confirm:</strong> open the announcement detail and read the status badge: <strong>Queued</strong> is <code>PENDING</code>, <strong>Sending</strong> is <code>PROCESSING</code>. An open live view polls every five seconds; the list refreshes with <strong>Refresh</strong> on demand.</p>
<p><strong>Fix:</strong> wait for the next worker pass before escalating. If it ends as <strong>Partly failed</strong> or <strong>Failed</strong>, check channel configuration and use <strong>Retry</strong>, which only attempts recipients not yet sent. Create a second broadcast only if the first genuinely cannot be retried.</p>
</div></details>

<details class="faq"><summary>A parent says they received nothing</summary><div class="faq-body">
<p><strong>Likely cause:</strong> wrong contact detail, wrong audience, channel not configured, or delivery failure for that recipient.</p>
<p><strong>Confirm:</strong> compare the parent record's email/phone with the audience, then read the broadcast status.</p>
<p><strong>Fix:</strong> correct the contact detail and resend only to the affected group where the screen allows it.</p>
</div></details>

<details class="faq"><summary>A form will not publish</summary><div class="faq-body">
<p><strong>Likely cause:</strong> it has no active fields.</p>
<p><strong>Confirm:</strong> open the builder and check that at least one field is enabled.</p>
<p><strong>Fix:</strong> add or enable a field, preview, then publish.</p>
</div></details>

<h2 id="family">Family view</h2>
<details class="faq"><summary>A guardian sees no children</summary><div class="faq-body">
<p><strong>Likely cause:</strong> no student is linked to the guardian, or the guardian has no active account.</p>
<p><strong>Confirm:</strong> open the guardian record and read the linked students.</p>
<p><strong>Fix:</strong> link the student and enable the account. Ask the guardian to sign in again.</p>
</div></details>

<details class="faq"><summary>Schedules are missing for a child</summary><div class="faq-body">
<p><strong>Likely cause:</strong> the timetable or assessment schedule is not published for the term.</p>
<p><strong>Confirm:</strong> check the timetable version state in <a href="#/module-timetables">Timetables</a>.</p>
<p><strong>Fix:</strong> publish the version after review. Drafts are never shown to families.</p>
</div></details>

<details class="faq"><summary>Results are missing for a child</summary><div class="faq-body">
<p><strong>Likely cause:</strong> results are generated but not published, or not generated for that class.</p>
<p><strong>Confirm:</strong> check the result state in <a href="#/module-report-cards">Report cards</a>.</p>
<p><strong>Fix:</strong> finalise and publish after review. Unpublished results are deliberately invisible to families.</p>
</div></details>

<h2 id="data">Data and files</h2>
<details class="faq"><summary>A file will not delete</summary><div class="faq-body">
<p><strong>Likely cause:</strong> it is still in use, or it is a protected branding file, or you lack <code>ASSET_DELETE</code>.</p>
<p><strong>Confirm:</strong> check the row menu and the file's usage.</p>
<p><strong>Fix:</strong> replace the reference first. Replace a logo from Organization settings rather than deleting the underlying asset.</p>
</div></details>

<details class="faq"><summary>Storage is full</summary><div class="faq-body">
<p><strong>Likely cause:</strong> accumulated files, often duplicates or old exports.</p>
<p><strong>Confirm:</strong> read the storage card on <a href="#/module-files">Files</a>.</p>
<p><strong>Fix:</strong> remove files that are genuinely unused, largest first. Do not delete evidence needed for finance or legal records.</p>
</div></details>

<h2 id="bootstrap">Platform bootstrap diagnostics</h2>
<p>One-shot platform administrator provisioning writes structured lines to the API log through <code>BootstrapDiagnostics</code>: <code>BOOTSTRAP JVM MEMORY</code>, <code>BOOTSTRAP CONFIG validation=completed values_logged=none</code>, <code>BOOTSTRAP DATABASE connections=established pools=[school,admin]</code>, <code>BOOTSTRAP ADMIN CHECK</code>, <code>BOOTSTRAP PROVISIONING</code>, <code>BOOTSTRAP COMPLETED</code> and, on failure, <code>BOOTSTRAP FAILED stage=... exception=... message=...</code>. Messages are sanitised and no credential values are logged; logs are flushed before the process exits so a CI container keeps the failure.</p>
<ul>
  <li>The <strong>stage</strong> in the failure line identifies the step that failed. Quote it exactly when reporting the problem; do not guess from the last message you saw.</li>
  <li><code>BOOTSTRAP PROVISIONING skipped reason=administrator_already_exists</code> is not a failure. The one-shot bootstrap did nothing because the administrator was already present.</li>
  <li>This is server startup logging, not a screen in the school handbook. School users do not need it for daily work.</li>
</ul>

<h2 id="escalate">When to escalate</h2>
<ul>
  <li>The cause is confirmed but you lack the permission to fix it.</li>
  <li>Data is wrong in a way that cannot be corrected through the documented screens.</li>
  <li>A published result, receipt or legal acceptance is affected.</li>
  <li>You suspect unauthorized access. Disable the account if you can, preserve the audit history, and escalate immediately.</li>
</ul>
<p>Open a <a href="#/module-support">support ticket</a> with the screen path, the time, the exact error text and what you already checked. Never include passwords or student records.</p>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/faq">FAQ</a> &middot; <a href="#/reference">Reference</a> &middot; <a href="#/access-scopes">Branches, roles and scopes</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'faq',
    title: 'Frequently asked questions',
    group: 'help',
    order: 3,
    summary: 'Short answers to the questions new administrators, teachers, finance staff and families ask most often.',
    evidence: 'Answers constrained to verified product behaviour',
    body: `
<p class="lead">These answers summarise the handbook. Follow the links when the detail matters.</p>

<h2 id="general">General</h2>
<details class="faq"><summary>Was School OS previously called Aula?</summary><div class="faq-body"><p>Yes. Some earlier builds branded the product as <strong>Aula</strong>; the application, the repository and this handbook now call it <strong>School OS</strong>.</p></div></details>
<details class="faq"><summary>Does this handbook require a School OS login?</summary><div class="faq-body"><p>No. It is a static site that runs from a file or any static host. It contains no live school data.</p></div></details>
<details class="faq"><summary>Which screenshots are included?</summary><div class="faq-body"><p>Thirty genuine captures accompany the pages where the demo school has a suitable state. They were taken from the running application while signed in as the school owner or a verified parent. Ten module slots remain pending where the demo data is empty or unsuitable; nothing was fabricated. The <a href="#/screenshots">coverage page</a> records each captured and pending state.</p></div></details>
<details class="faq"><summary>Can I use this on a phone?</summary><div class="faq-body"><p>Yes. The layout collapses the navigation into a menu and keeps the content readable. The product itself is documented as a web application; mobile-only differences are not claimed.</p></div></details>
<details class="faq"><summary>Does the handbook fetch content from anywhere?</summary><div class="faq-body"><p>It first renders the articles bundled in these files. If the API publishes a handbook payload, it fetches <code>/api/v1/public/docs/articles</code> and swaps in sanitised published content. If that request fails or the site is opened from disk, the bundled articles remain the offline fallback.</p></div></details>
<details class="faq"><summary>Is confirming my school email the same as two-factor authentication?</summary><div class="faq-body"><p>No. Email confirmation is a one-time gate on the owner account created by school registration. Two-factor authentication is an optional per-account setting on the Security screen. See <a href="#/module-legal-security">Legal agreements and account security</a>.</p></div></details>

<h2 id="admin">Administrators</h2>
<details class="faq"><summary>Why does a role name not grant anything?</summary><div class="faq-body"><p>Authorization uses permission codes. A role is only a container. A role called Principal with no permissions can do nothing, and a differently named role with powerful codes can do a lot. See <a href="#/access-scopes">Branches, roles and scopes</a>.</p></div></details>
<details class="faq"><summary>What is the difference between One branch and Whole school?</summary><div class="faq-body"><p><strong>One branch</strong> applies only in the chosen campus. <strong>Whole school</strong> applies across every branch of the organisation. Use the narrowest scope that does the job.</p></div></details>
<details class="faq"><summary>Can I limit a teacher to specific classes?</summary><div class="faq-body"><p>Yes. The assignment dialog offers <strong>Limit to a class, subject or student</strong>. Resource limits restrict what the role can touch inside its scope.</p></div></details>
<details class="faq"><summary>Why do two people with the same role see different menus?</summary><div class="faq-body"><p>Their assignments differ in branch or resource scope, or one role has been edited. Menus are filtered by permission codes against the active branch.</p></div></details>
<details class="faq"><summary>How do I remove access for someone who left?</summary><div class="faq-body"><p>Revoke their role assignments and disable the account. Reassign their classes and subjects first so registers and scores have an owner. See <a href="#/workflow-access-review">Reviewing access</a>.</p></div></details>
<details class="faq"><summary>Can we edit the built-in roles?</summary><div class="faq-body"><p>Yes. Built-in roles are starting points owned by the school. Two schools may use Teacher differently. Document your local choices.</p></div></details>
<details class="faq"><summary>Why can I not add another campus?</summary><div class="faq-body"><p>Your plan may have reached its branch limit; the Branches page hides <strong>Add branch</strong> and asks you to upgrade. Check <a href="#/module-subscription">Subscription &amp; limits</a>, or ask an owner for the <code>BRANCH_CREATE</code> permission.</p></div></details>
<details class="faq"><summary>Why is the floating Setup guide not showing?</summary><div class="faq-body"><p>The guide appears only for people who can do at least three of its non-optional steps, so narrow roles see nothing. If you hid it, reopen it from the account menu with <strong>Setup guide</strong>.</p></div></details>

<h2 id="academics">Academics and teaching</h2>
<details class="faq"><summary>Why can I not create a term?</summary><div class="faq-body"><p>Terms belong to a session. Create the session first, then add terms inside it.</p></div></details>
<details class="faq"><summary>Why can I not change a section's class?</summary><div class="faq-body"><p>Class and session are fixed after creation. Create a new section and move the students instead.</p></div></details>
<details class="faq"><summary>Why can I not enter scores?</summary><div class="faq-body"><p>The assessment configuration for that term, class and subject must be locked. Check that weights total 100%, then lock it. See <a href="#/module-grading">Scores &amp; grading</a>.</p></div></details>
<details class="faq"><summary>Do weights have to total exactly 100%?</summary><div class="faq-body"><p>Yes. The setup enforces it. A total of 99% or 101% will not lock.</p></div></details>
<details class="faq"><summary>Why is a student's report missing a grade?</summary><div class="faq-body"><p>The grade scale probably has a gap or does not cover 0&ndash;100. Complete the scale and regenerate.</p></div></details>
<details class="faq"><summary>Can I change a published result?</summary><div class="faq-body"><p>Unpublish it, correct it with the proper authority, and publish again. Individual exceptions use <strong>Correct this result with reason</strong>. The reason is recorded.</p></div></details>
<details class="faq"><summary>Why is a draft timetable invisible to parents?</summary><div class="faq-body"><p>Only published versions are shown to families. Publish after reviewing the grid.</p></div></details>
<details class="faq"><summary>Where do I record homework and projects?</summary><div class="faq-body"><p>Under <a href="#/module-assignments">Assignments</a>. Create a draft, publish it to an audience, then mark students submitted or pending and add optional marks and feedback. Parents read the same work from their child's Assignments page.</p></div></details>

<h2 id="finance">Finance</h2>
<details class="faq"><summary>Why are bills empty?</summary><div class="faq-body"><p>There may be no compulsory fees for the session, no enrolled students, or the wrong term selected. Check all three before generating again.</p></div></details>
<details class="faq"><summary>Will generating bills twice double-charge students?</summary><div class="faq-body"><p>No. The same fee is not charged twice for the same student and term. A second run adds newly eligible compulsory fees.</p></div></details>
<details class="faq"><summary>Why did a new fee not appear on existing bills?</summary><div class="faq-body"><p>Bills are a snapshot. Generate again for the term so the new compulsory fee is applied.</p></div></details>
<details class="faq"><summary>Should I delete a wrong payment?</summary><div class="faq-body"><p>No. Reverse a duplicate with a reason, or refund money genuinely returned. The trail is intentional.</p></div></details>
<details class="faq"><summary>Are online payments recorded automatically?</summary><div class="faq-body"><p>They enter through the checkout flow and may need verification before a receipt is issued. Configuration of the payment provider is outside this handbook.</p></div></details>

<h2 id="family">Families</h2>
<details class="faq"><summary>How do I see my child's timetable?</summary><div class="faq-body"><p>Sign in and open <strong>My children</strong>. If nothing is linked, ask the school office to link your account to your child.</p></div></details>
<details class="faq"><summary>Why can I not see results yet?</summary><div class="faq-body"><p>The school may not have finalised and published them. Published results appear under Report cards.</p></div></details>
<details class="faq"><summary>How do I pay a bill?</summary><div class="faq-body"><p>Open Bills and use the payment action offered for your school. If online payment is unavailable, pay the school office and ask for a receipt.</p></div></details>
<details class="faq"><summary>How do I change my contact details?</summary><div class="faq-body"><p>Contact the school office. Guardian contact details feed announcements and account recovery, so the school controls them.</p></div></details>
<details class="faq"><summary>What is the data request button for?</summary><div class="faq-body"><p>It lets you ask to see, correct, move or delete the personal data held about you. It is available from Legal agreements without leaving the page.</p></div></details>

<h2 id="support">Getting help</h2>
<details class="faq"><summary>Where do I report a bug?</summary><div class="faq-body"><p>Open <a href="#/module-support">Support</a> and create a ticket with the screen, time and exact error text. Do not include passwords or student data.</p></div></details>
<details class="faq"><summary>What should I try before opening a ticket?</summary><div class="faq-body"><p>Check the branch, the prerequisite record and the locked state. The <a href="#/troubleshooting">troubleshooting handbook</a> walks through the common cases.</p></div></details>
`
  });

  DOCS.add({
    slug: 'reference',
    title: 'Reference',
    group: 'help',
    order: 4,
    summary: 'Statuses, routes and terminology in one place, for people who need the exact name rather than the narrative.',
    evidence: 'Compiled from routes, models and UI states',
    body: `
<p class="lead">This page is for lookup. It repeats facts from the guides in a compact form so you can check a status, path or term without rereading a whole module.</p>

<h2 id="routes">Route reference</h2>
<p>Every signed-in path is prefixed with the school address, <code>/{schoolSlug}</code>. Detail routes are shown with their parameter in braces.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Area</th><th>Label</th><th>Path</th></tr></thead>
  <tbody>
    <tr><td>Overview</td><td>Dashboard</td><td><code>/</code></td></tr>
    <tr><td>People</td><td>Students</td><td><code>/students</code></td></tr>
    <tr><td>People</td><td>Student record</td><td><code>/students/{studentId}</code></td></tr>
    <tr><td>People</td><td>Parents &amp; guardians</td><td><code>/parents</code></td></tr>
    <tr><td>People</td><td>Staff</td><td><code>/staff</code></td></tr>
    <tr><td>People</td><td>My children</td><td><code>/children</code></td></tr>
    <tr><td>People</td><td>Child schedule</td><td><code>/child-schedule</code></td></tr>
    <tr><td>People</td><td>Assignments (parent)</td><td><code>/child-assignments</code></td></tr>
    <tr><td>Academics</td><td>Sessions &amp; terms</td><td><code>/academics/sessions</code></td></tr>
    <tr><td>Academics</td><td>Classes &amp; sections</td><td><code>/academics/classes</code></td></tr>
    <tr><td>Academics</td><td>Subjects</td><td><code>/academics/subjects</code></td></tr>
    <tr><td>Academics</td><td>Timetables</td><td><code>/academics/timetables</code> &middot; <code>/academics/timetables/{timetableId}</code></td></tr>
    <tr><td>Academics</td><td>Timetable periods</td><td><code>/academics/timetable-periods</code></td></tr>
    <tr><td>Academics</td><td>Rooms &amp; venues</td><td><code>/academics/venues</code></td></tr>
    <tr><td>Academics</td><td>Assessments</td><td><code>/academics/assessments</code> &middot; <code>/academics/assessments/{assessmentId}</code></td></tr>
    <tr><td>Academics</td><td>Assessment calendar</td><td><code>/academics/assessment-calendar</code></td></tr>
    <tr><td>Academics</td><td>Public schedule access</td><td><code>/academics/schedule-public-settings</code></td></tr>
    <tr><td>Academics</td><td>Calendar</td><td><code>/calendar</code></td></tr>
    <tr><td>Teaching</td><td>My schedule</td><td><code>/my-schedule</code></td></tr>
    <tr><td>Teaching</td><td>Attendance</td><td><code>/attendance</code></td></tr>
    <tr><td>Teaching</td><td>Scores &amp; grading</td><td><code>/grading</code></td></tr>
    <tr><td>Teaching</td><td>Report cards</td><td><code>/report-cards</code></td></tr>
    <tr><td>Teaching</td><td>Assignments</td><td><code>/assignments</code> &middot; <code>/assignments/{assignmentId}</code></td></tr>
    <tr><td>Finance</td><td>Fees</td><td><code>/finance/fees</code></td></tr>
    <tr><td>Finance</td><td>Bills</td><td><code>/finance/bills</code></td></tr>
    <tr><td>Finance</td><td>Payments &amp; receipts</td><td><code>/finance/payments</code></td></tr>
    <tr><td>Finance</td><td>Financial reports</td><td><code>/finance/reports</code></td></tr>
    <tr><td>Communication</td><td>News</td><td><code>/communication/news</code></td></tr>
    <tr><td>Communication</td><td>Announcements</td><td><code>/communication/broadcasts</code></td></tr>
    <tr><td>Communication</td><td>Messages</td><td><code>/communication/messages</code></td></tr>
    <tr><td>Communication</td><td>Forms</td><td><code>/forms</code> &middot; <code>/forms/{formId}</code> &middot; <code>/forms/{formId}/fill</code> &middot; <code>/forms/{formId}/submissions</code></td></tr>
    <tr><td>Communication</td><td>Notifications</td><td><code>/notifications</code></td></tr>
    <tr><td>Library &amp; insights</td><td>Library</td><td><code>/library</code></td></tr>
    <tr><td>Library &amp; insights</td><td>Reports</td><td><code>/reports</code></td></tr>
    <tr><td>Library &amp; insights</td><td>Audit history</td><td><code>/audit</code></td></tr>
    <tr><td>Administration</td><td>Users</td><td><code>/admin/users</code> &middot; <code>/admin/users/{userId}</code></td></tr>
    <tr><td>Administration</td><td>Roles &amp; permissions</td><td><code>/admin/roles</code></td></tr>
    <tr><td>Administration</td><td>Branches</td><td><code>/admin/branches</code></td></tr>
    <tr><td>Administration</td><td>Organization settings</td><td><code>/admin/organization</code></td></tr>
    <tr><td>Administration</td><td>Payment settings</td><td><code>/admin/payment-settings</code></td></tr>
    <tr><td>Administration</td><td>Subscription &amp; limits</td><td><code>/subscription</code></td></tr>
    <tr><td>Administration</td><td>Custom fields</td><td><code>/admin/custom-fields</code></td></tr>
    <tr><td>Administration</td><td>Files</td><td><code>/files</code></td></tr>
    <tr><td>Administration</td><td>Legal agreements</td><td><code>/legal</code></td></tr>
    <tr><td>Help</td><td>Support</td><td><code>/support</code> &middot; <code>/support/{ticketId}</code></td></tr>
    <tr><td>Account</td><td>Security</td><td><code>/account/security</code></td></tr>
  </tbody>
</table>
</div>

<h3 id="public">Public routes</h3>
<div class="table-wrap">
<table>
  <thead><tr><th>Page</th><th>Path</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>School picker</td><td><code>/</code></td><td>Without a school slug.</td></tr>
    <tr><td>Registration</td><td><code>/register</code></td><td>Before a school exists.</td></tr>
    <tr><td>Sign in</td><td><code>/{schoolSlug}/login</code></td><td>Supports a redirect parameter.</td></tr>
    <tr><td>Forgot / reset password</td><td><code>/{schoolSlug}/forgot-password</code>, <code>/{schoolSlug}/reset-password</code></td><td>Reset uses a token parameter.</td></tr>
    <tr><td>Policies</td><td><code>/{schoolSlug}/policies</code>, <code>/{schoolSlug}/policies/{docKey}</code></td><td>Readable without signing in.</td></tr>
    <tr><td>Privacy request</td><td><code>/{schoolSlug}/privacy-request</code></td><td>Readable without signing in.</td></tr>
    <tr><td>Public timetable</td><td><code>/{schoolSlug}/public/timetable</code></td><td>Only when enabled and published.</td></tr>
    <tr><td>Public assessments</td><td><code>/{schoolSlug}/public/assessments</code></td><td>Only when enabled and published; no candidate names.</td></tr>
    <tr><td>Public form</td><td><code>/{schoolSlug}/public/forms/{formId}</code></td><td>Only when public forms are enabled and the form is published/open. Optional <code>?branchId=...</code>. Forms that do not allow multiple submissions require sign-in before submitting.</td></tr>
  </tbody>
</table>
</div>

<h3 id="public-endpoints">Public endpoints and notable responses</h3>
<div class="table-wrap">
<table>
  <thead><tr><th>Request</th><th>Response</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td><code>GET /api/v1/public/config</code></td><td>200</td><td>Platform theme used by the handbook and app shell. No school context or sign-in required.</td></tr>
    <tr><td><code>GET /api/v1/public/docs/articles</code></td><td>200 or 404</td><td>Published handbook payload. 404 means no published version exists; the bundled articles remain in use. Responses carry a SHA-256 ETag and a 60-second cache control. Drafts are never exposed.</td></tr>
    <tr><td><code>GET /{schoolSlug}/api/v1/public/legal/**</code></td><td>200</td><td>Public policies and privacy request pages; readable without an account.</td></tr>
    <tr><td><code>GET /{schoolSlug}/api/v1/public/timetable</code>, <code>/public/assessments</code></td><td>200</td><td>Only when the school enabled public access and published a version.</td></tr>
    <tr><td><code>POST /{schoolSlug}/api/v1/auth/login</code></td><td>403 <code>EMAIL_NOT_VERIFIED</code></td><td>Owner who has not confirmed the registration email. 401 covers a wrong email or password; staff accounts are not gated.</td></tr>
    <tr><td><code>POST /{schoolSlug}/api/v1/auth/resend-verification</code></td><td>200 or 429</td><td>Issues a fresh 24-hour link. 429 enforces the 60-second resend cooldown. Non-owner accounts are silently ignored.</td></tr>
  </tbody>
</table>
</div>

<h2 id="statuses">Status reference</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Thing</th><th>Statuses</th></tr></thead>
  <tbody>
    <tr><td>Academic term</td><td>Active &rarr; Soft-locked &rarr; Archived (one way)</td></tr>
    <tr><td>Attendance</td><td>Present, Absent, Late, Excused</td></tr>
    <tr><td>Form</td><td>Draft, Published, Closed, Archived</td></tr>
    <tr><td>News</td><td>Draft, Published, Archived</td></tr>
    <tr><td>Assignment</td><td>Draft, Published, Archived</td></tr>
    <tr><td>Assignment completion</td><td>Pending, Submitted (recorded by a teacher)</td></tr>
    <tr><td>Announcement (stored code)</td><td>DRAFT, SCHEDULED, PENDING, PROCESSING, COMPLETED, PARTIALLY_FAILED, FAILED</td></tr>
    <tr><td>Announcement (UI label)</td><td>Draft, Scheduled, Queued, Sending, Delivered, Partly failed, Failed</td></tr>
    <tr><td>Owner email gate</td><td>Confirmed, or <code>EMAIL_NOT_VERIFIED</code> (403) until the registration link is used</td></tr>
    <tr><td>Support ticket</td><td>Open, In progress, Waiting for customer, Waiting for support, Resolved, Closed</td></tr>
    <tr><td>Timetable version</td><td>Draft, Published (published versions are fixed)</td></tr>
    <tr><td>Assessment version</td><td>Draft, Published (published versions are fixed)</td></tr>
    <tr><td>Library book</td><td>Available, All copies out, Archived</td></tr>
    <tr><td>Library loan</td><td>Out, Overdue, Returned</td></tr>
    <tr><td>Report job</td><td>Queued, Processing, Completed, Failed</td></tr>
    <tr><td>Result</td><td>Not generated, Draft, Finalised, Published</td></tr>
    <tr><td>Legal acceptance</td><td>Accepted, Waiting for you, Not required, Needs an owner or administrator</td></tr>
  </tbody>
</table>
</div>

<h2 id="terms">Terminology</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Term</th><th>Plain meaning in School OS</th></tr></thead>
  <tbody>
    <tr><td>Organisation</td><td>The whole school as a legal entity, including all branches.</td></tr>
    <tr><td>Branch</td><td>A campus. Most operational records belong to one.</td></tr>
    <tr><td>Session</td><td>The academic year.</td></tr>
    <tr><td>Term</td><td>A period inside a session, with a one-way state.</td></tr>
    <tr><td>Class</td><td>A year group, such as JSS 1.</td></tr>
    <tr><td>Section</td><td>A teaching group in a class for one session.</td></tr>
    <tr><td>Curriculum</td><td>The subjects, and their teachers, attached to a section.</td></tr>
    <tr><td>Assessment configuration</td><td>The weighted components that produce a subject total for a term.</td></tr>
    <tr><td>Grade scale</td><td>The score bands that turn a total into a grade and remark.</td></tr>
    <tr><td>Result</td><td>The calculated, finalisable record behind a report card.</td></tr>
    <tr><td>Assignment (work)</td><td>A piece of homework, classwork or project work issued to students and tracked by a teacher. Not the same as a role assignment.</td></tr>
    <tr><td>Fee</td><td>A charge in the catalogue for a session.</td></tr>
    <tr><td>Bill</td><td>What one student owes for a session and term.</td></tr>
    <tr><td>Payment</td><td>Money recorded against a bill.</td></tr>
    <tr><td>Receipt</td><td>Evidence of a recorded payment.</td></tr>
    <tr><td>Broadcast</td><td>The backend name for an announcement sent over channels.</td></tr>
    <tr><td>Role</td><td>A named bundle of permission codes.</td></tr>
    <tr><td>Assignment</td><td>A role given to a person, with a scope.</td></tr>
    <tr><td>Scope</td><td>Whole school or one branch, optionally limited to resources.</td></tr>
    <tr><td>Permission code</td><td>The server's unit of authorization, such as <code>STUDENT_UPDATE</code>.</td></tr>
  </tbody>
</table>
</div>

<h2 id="actions">Permission action words</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Word</th><th>Generally means</th></tr></thead>
  <tbody>
    <tr><td><code>VIEW</code></td><td>Read records within scope.</td></tr>
    <tr><td><code>CREATE</code></td><td>Add a record.</td></tr>
    <tr><td><code>UPDATE</code></td><td>Change an existing record.</td></tr>
    <tr><td><code>DELETE</code></td><td>Remove or archive, depending on the module.</td></tr>
    <tr><td><code>MANAGE</code></td><td>Configure a subsystem, not necessarily delete it.</td></tr>
    <tr><td><code>PUBLISH</code></td><td>Make content visible to an audience.</td></tr>
    <tr><td><code>GENERATE</code></td><td>Produce a derived result or file.</td></tr>
    <tr><td><code>EXPORT</code></td><td>Take data out of the application.</td></tr>
    <tr><td><code>OVERRIDE</code></td><td>Change an official record outside the normal flow.</td></tr>
    <tr><td><code>UNLOCK</code></td><td>Reopen a deliberately fixed setup.</td></tr>
    <tr><td><code>REVERSE</code> / <code>REFUND</code></td><td>Undo a payment or return money, with a reason.</td></tr>
  </tbody>
</table>
</div>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/permissions">Permission dictionary</a> &middot; <a href="#/troubleshooting">Troubleshooting handbook</a> &middot; <a href="#/screenshots">Screenshot coverage</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'screenshots',
    title: 'Screenshot coverage',
    group: 'help',
    order: 5,
    summary: 'Genuine screenshots in this build and the standard for adding one without fabricating evidence.',
    evidence: 'Forty-seven genuine captures from the running application',
    body: `
<p class="lead">This build includes 47 genuine screenshots from the running application and the Greenfield Academy demo school. The set covers dashboard, people, academics, teaching, finance, communication, administration, gate and student safety, child safety, organization overview, report card designer, student ID cards, assignments and subscription. Every image in this build is a real capture; no screenshots are fabricated.</p>

<div class="callout warning">
  <p class="callout-title">Evidence boundary</p>
  <p>A screenshot is evidence only if it was captured from the running application. Do not illustrate a screen with a design mock-up, a competitor, or a recreated HTML approximation and label it as a screenshot. If a screen cannot be captured in the required state, leave the slot pending until it can be captured genuinely.</p>
</div>

<h2 id="standard">Capture standard</h2>
<ol class="steps">
  <li><strong>Use a documentation-only school.</strong><p>Create fictional students and staff, or use a demo tenant. Never capture real personal data.</p></li>
  <li><strong>State the context in the caption.</strong><p>School, branch, role and the state shown. A screenshot without context invites the wrong conclusion.</p></li>
  <li><strong>Capture the whole page at a readable width.</strong><p>1440&ndash;1600 px desktop width, browser zoom at 100%, no developer tools visible.</p></li>
  <li><strong>Show the state, not perfection.</strong><p>If the point is an empty state, capture the empty state. Do not populate fake data that hides the behaviour being documented.</p></li>
  <li><strong>Redact consistently.</strong><p>Blur or replace names, emails, phone numbers and payment references. Redaction must be irreversible.</p></li>
  <li><strong>Name the file predictably.</strong><p><code>screenshots/&lt;module&gt;-&lt;state&gt;.png</code>, for example <code>students-list.png</code>.</p></li>
  <li><strong>Keep alt text meaningful.</strong><p>Describe what the screen shows and the state, not "screenshot".</p></li>
</ol>

<h2 id="inventory">Captured assets</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Asset</th><th>Module</th><th>Route</th><th>State shown</th></tr></thead>
  <tbody>
    <tr><td><code>dashboard-admin.png</code></td><td>A</td><td>/</td><td>Owner headline counts, Where to next and Your access here</td></tr>
    <tr><td><code>students-list.png</code></td><td>A</td><td>/students</td><td>Search, filters and active student rows</td></tr>
    <tr><td><code>parents-list.png</code></td><td>A</td><td>/parents</td><td>Parents and guardians list with linked students and the row action menu open</td></tr>
    <tr><td><code>dashboard-parent.png</code></td><td>A</td><td>/</td><td>Parent banner, family snapshot, performance summary and child cards</td></tr>
    <tr><td><code>children-list.png</code></td><td>A</td><td>/children</td><td>Guardian's linked students with class, attendance and fee summaries</td></tr>
    <tr><td><code>child-schedule.png</code></td><td>A</td><td>/child-schedule</td><td>Child schedule with the current session and active term prefilled for one linked child</td></tr>
    <tr><td><code>staff-list.png</code></td><td>A</td><td>/staff</td><td>Role badges and row action menu</td></tr>
    <tr><td><code>sessions-terms.png</code></td><td>A</td><td>/academics/sessions</td><td>Active session with term status and row actions</td></tr>
    <tr><td><code>classes-list.png</code></td><td>A</td><td>/academics/classes</td><td>Class rows with capacity, sections and row action menu</td></tr>
    <tr><td><code>classes-sections.png</code></td><td>A</td><td>/academics/classes</td><td>Sections tab for one class, showing capacity and class teacher</td></tr>
    <tr><td><code>subjects-list.png</code></td><td>A</td><td>/academics/subjects</td><td>Subjects list with short codes and the row action menu open</td></tr>
    <tr><td><code>organization-overview.png</code></td><td>A</td><td>/organization-overview</td><td>Whole-school counts, needs attention, campus distribution and quick actions</td></tr>
    <tr><td><code>gate-dashboard.png</code></td><td>A</td><td>/gate</td><td>Gate dashboard showing campus presence, recent activity and gate controls</td></tr>
    <tr><td><code>child-safety.png</code></td><td>A</td><td>/child-safety</td><td>Child safety & pickup with linked child presence, authorizations and movement timeline</td></tr>
    <tr><td><code>student-id-card-tools.png</code></td><td>A</td><td>/students</td><td>Student detail profile with photo and ID card management tools</td></tr>
    <tr><td><code>timetables-published.png</code></td><td>B</td><td>/academics/timetables</td><td>Published timetable detail with weekly grid and version history</td></tr>
    <tr><td><code>assessments-detail.png</code></td><td>B</td><td>/academics/assessments</td><td>Published assessment with sessions, candidates and invigilators</td></tr>
    <tr><td><code>calendar-events.png</code></td><td>B</td><td>/calendar</td><td>Calendar showing school events in the current calendar view</td></tr>
    <tr><td><code>my-schedule.png</code></td><td>B</td><td>/my-schedule</td><td>Authenticated teacher weekly schedule grid</td></tr>
    <tr><td><code>attendance-mark.png</code></td><td>B</td><td>/attendance</td><td>Daily attendance with marked statuses and Save changes</td></tr>
    <tr><td><code>grading-setup.png</code></td><td>B</td><td>/grading</td><td>Assessment setup tab with grade bands and pass mark</td></tr>
    <tr><td><code>report-cards.png</code></td><td>B</td><td>/report-cards</td><td>Report cards page showing generated student results and available actions</td></tr>
    <tr><td><code>report-card-designer.png</code></td><td>B</td><td>/report-card-designer</td><td>Report card designer with template gallery and design controls</td></tr>
    <tr><td><code>assignments-list.png</code></td><td>B</td><td>/assignments</td><td>Assignments list showing status, type, audience and submission progress</td></tr>
    <tr><td><code>finance-overview.png</code></td><td>C</td><td>/finance/fees</td><td>Finance workspace with shared header and finance navigation</td></tr>
    <tr><td><code>finance-fees.png</code></td><td>C</td><td>/finance/fees</td><td>Fees catalogue showing active fee charges</td></tr>
    <tr><td><code>finance-bills.png</code></td><td>C</td><td>/finance/bills</td><td>Bills for one student showing billed, paid and balance totals</td></tr>
    <tr><td><code>finance-payments.png</code></td><td>C</td><td>/finance/payments</td><td>Payment record showing amount, method and allocation</td></tr>
    <tr><td><code>finance-reports.png</code></td><td>C</td><td>/finance/reports</td><td>Financial report with Generate report action</td></tr>
    <tr><td><code>announcements-compose.png</code></td><td>C</td><td>/communication/broadcasts</td><td>Announcement composer with audience and channel choices</td></tr>
    <tr><td><code>messages-thread.png</code></td><td>C</td><td>/communication/messages</td><td>Internal messages list with recipients and timestamps</td></tr>
    <tr><td><code>forms-builder.png</code></td><td>C</td><td>/forms</td><td>Archived form detail with fields and live preview</td></tr>
    <tr><td><code>news-list.png</code></td><td>C</td><td>/communication/news</td><td>News list showing school posts and their publication statuses</td></tr>
    <tr><td><code>notifications-list.png</code></td><td>C</td><td>/notifications</td><td>Notifications list showing school alerts and their read states</td></tr>
    <tr><td><code>library-books.png</code></td><td>D</td><td>/library</td><td>Library Books tab with one available title and Books/Loans/Report tabs</td></tr>
    <tr><td><code>reports-list.png</code></td><td>D</td><td>/reports</td><td>Reports list with one ready job and the row action menu</td></tr>
    <tr><td><code>audit-detail.png</code></td><td>D</td><td>/audit</td><td>Audit history with filters and the formatted change detail dialog</td></tr>
    <tr><td><code>access-user-detail.png</code></td><td>D</td><td>/admin/users</td><td>User detail showing a teacher role assignment scoped to Main Campus</td></tr>
    <tr><td><code>settings-organization.png</code></td><td>D</td><td>/admin/organization</td><td>Organization settings with six tabs and School details form</td></tr>
    <tr><td><code>settings-danger-zone.png</code></td><td>D</td><td>/admin/organization</td><td>Danger zone tab in the school owner context</td></tr>
    <tr><td><code>settings-custom-fields.png</code></td><td>D</td><td>/admin/custom-fields</td><td>Custom fields for Students with two fields and the live preview</td></tr>
    <tr><td><code>files-list.png</code></td><td>D</td><td>/files</td><td>Files page showing storage usage and uploaded school files</td></tr>
    <tr><td><code>legal-agreements.png</code></td><td>D</td><td>/legal</td><td>Legal agreements page showing agreement statuses</td></tr>
    <tr><td><code>support-list.png</code></td><td>D</td><td>/support</td><td>Support tickets page showing ticket statuses and available filters</td></tr>
    <tr><td><code>student-id-card-settings.png</code></td><td>D</td><td>/admin/organization</td><td>Organization Names & documents with student ID card design and report-card signatory controls</td></tr>
    <tr><td><code>subscription-plan.png</code></td><td>D</td><td>/subscription</td><td>Subscription & limits showing current plan, resource usage and payment history</td></tr>
  </tbody>
</table>
</div>

<h2 id="pending">Pending slots</h2>
<p>There are no pending screenshot slots in this build. If a future screen cannot be captured in a genuine, useful state, add a pending slot rather than fabricating an image.</p>

<h2 id="adding">Adding a screenshot</h2>
<ol class="steps">
  <li><strong>Capture the image</strong><p>to the standard above and save it under <code>assets/screenshots/</code>.</p></li>
  <li><strong>Add or replace the figure</strong><p>in the module article:</p></li>
</ol>
<pre><code>&lt;figure&gt;
  &lt;img class="diagram" src="assets/screenshots/students-list.png"
       alt="Students list showing search, filters and active student rows"&gt;
  &lt;figcaption&gt;Students list showing search, filters and active student rows.&lt;/figcaption&gt;
&lt;/figure&gt;</code></pre>
<ol class="steps" style="counter-reset: step 2">
  <li><strong>Update coverage.</strong><p>Update <code>content/screenshots.json</code> via the authored source, <code>screenshot-automation/SCREENSHOT_COVERAGE.md</code>, and <code>ROUTE_INVENTORY.md</code> in the same change.</p></li>
  <li><strong>Regenerate.</strong><p>Run <code>node scripts/extract-content.mjs</code>, <code>node scripts/validate.mjs</code>, and <code>python scripts/generate-user-guide.py</code>.</p></li>
</ol>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/about-docs">About this documentation</a> &middot; <a href="#/troubleshooting">Troubleshooting handbook</a></li>
</ul>
`
  });
})();
