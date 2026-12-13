/* Module guides D: library, reports, audit, access, settings, custom fields, files, legal and security, support. */
(function () {
  'use strict';

  DOCS.add({
    slug: 'module-library',
    title: 'Library',
    group: 'modules',
    order: 27,
    summary: 'Catalogue books, lend and return copies, and review library activity.',
    evidence: 'Verified in library-page.tsx: Books, Loans and Report tabs',
    body: `
<p class="lead">The library tracks titles and physical copies, who has borrowed them, and what is overdue. It is a branch operation: the catalogue you see belongs to the active branch.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Library &amp; insights</strong></td><td>Library</td><td><code>/{schoolSlug}/library</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu appears with <code>BOOK_VIEW</code> or <code>LIBRARY_REPORT_VIEW</code>.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>See the catalogue and loans</td><td><code>BOOK_VIEW</code></td></tr>
    <tr><td>Add or edit a book</td><td><code>BOOK_CREATE</code> / <code>BOOK_UPDATE</code></td></tr>
    <tr><td>Archive a book</td><td><code>BOOK_DELETE</code> (the action is Archive, not erase)</td></tr>
    <tr><td>Lend a copy</td><td><code>BOOK_ISSUE</code></td></tr>
    <tr><td>Mark a loan returned</td><td><code>BOOK_RETURN</code></td></tr>
    <tr><td>See library reports</td><td><code>LIBRARY_REPORT_VIEW</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>Books must exist before they can be lent.</li>
  <li>A borrower must be a student or staff member the school can identify.</li>
  <li>The branch must be the one that owns the copies.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Tab</th><th>Content</th></tr></thead>
  <tbody>
    <tr><td><strong>Books</strong></td><td>Title, author, category, ISBN, year, copies and shelf status.</td></tr>
    <tr><td><strong>Loans</strong></td><td>Book, borrower, lent date, due date and status.</td></tr>
    <tr><td><strong>Report</strong></td><td>Library totals, including titles, copies, copies on shelf, out and overdue.</td></tr>
  </tbody>
</table>
</div>
<p>Book status badges are <strong>Available</strong>, <strong>All copies out</strong> and <strong>Archived</strong>. Loan badges are <strong>Out</strong>, <strong>Overdue</strong> and <strong>Returned</strong>.</p>

<figure>
  <img class="diagram" src="assets/screenshots/library-books.png" alt="Library Books tab showing one available title and the Books, Loans and Report tabs">
  <figcaption><strong>Library books.</strong> Library Books tab with one available title and the Books, Loans and Report tabs.</figcaption>
</figure>

<h2 id="operations">Operations</h2>
<h3 id="add">Add a book</h3>
<ol class="steps">
  <li><strong>Open the Books tab and choose Add book.</strong></li>
  <li><strong>Enter the title and author.</strong><p>Title is required; author and category help people find it.</p></li>
  <li><strong>Add ISBN and publication year if known.</strong><p>These are optional but make identification unambiguous.</p></li>
  <li><strong>Set the number of copies.</strong><p>Copies are what can actually be lent. Adding a title with zero copies makes it visible but not lendable.</p></li>
  <li><strong>Save.</strong><p>The book appears with <strong>Available</strong> or <strong>All copies out</strong>.</p></li>
</ol>

<h3 id="lend">Lend a book</h3>
<ol class="steps">
  <li><strong>Open the book's row menu and choose Lend book.</strong><p>Lend is only offered when a copy is free.</p></li>
  <li><strong>Choose the borrower.</strong></li>
  <li><strong>Set the due date.</strong><p>Use the school's lending period. An unrealistic due date makes overdue reporting useless.</p></li>
  <li><strong>Confirm.</strong><p>The copy count on shelf decreases and the loan appears under Loans as <strong>Out</strong>.</p></li>
</ol>

<h3 id="return">Return a book</h3>
<p>Open Loans, find the loan and choose <strong>Mark as returned</strong>. The loan becomes <strong>Returned</strong> with a return date, and the copy returns to the shelf. Do not edit a book's copy count to simulate a return; the loan record is the evidence.</p>

<h3 id="archive">Archive a book</h3>
<p>Archiving hides the title from the default list and prevents new loans. Use <strong>Show archived</strong> to see it again. Existing loan history is retained.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Title</td><td>Yes</td><td>Primary identifier in lists.</td></tr>
    <tr><td>Author</td><td>Optional</td><td>Shown under the title.</td></tr>
    <tr><td>Category</td><td>Optional</td><td>Useful for reports and shelf arrangement.</td></tr>
    <tr><td>ISBN</td><td>Optional</td><td>Exact edition identifier.</td></tr>
    <tr><td>Published year</td><td>Optional</td><td>Four-digit year.</td></tr>
    <tr><td>Copies</td><td>Yes</td><td>Physical copies available to lend.</td></tr>
    <tr><td>Borrower</td><td>For a loan</td><td>Student or staff member.</td></tr>
    <tr><td>Due date</td><td>For a loan</td><td>Drives overdue status.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>An overdue badge is calculated from the due date; extending a due date changes what counts as overdue.</li>
  <li>Archiving is not deletion. Do not archive a title with copies still out unless the school accepts that the loan will remain in history.</li>
  <li>Library actions are recorded in audit history.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/role-operations">Operations role guide</a> &middot; <a href="#/module-reports">Reports</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-reports',
    title: 'Reports',
    group: 'modules',
    order: 28,
    summary: 'Request a generated report, wait for it to finish, then print or export it.',
    evidence: 'Verified in reports-page.tsx and report-job statuses',
    body: `
<p class="lead">Reports are generated in the background. You request one, the screen lists its status, and when the file is ready you can print or export it. This avoids freezing the page while a large report is built.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Library &amp; insights</strong></td><td>Reports</td><td><code>/{schoolSlug}/reports</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu requires <code>REPORT_VIEW</code>. Requesting requires <code>REPORT_GENERATE</code>; printing and export use <code>REPORT_PRINT</code> and <code>REPORT_EXPORT</code>. Buttons are hidden when the permission or the file state does not allow the action.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>Data for the report period must exist in the active branch.</li>
  <li>The branch context decides the data set. Switch branch before requesting a report for another campus.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Report list</strong> shows the report type, status, request time and finish time.</li>
  <li><strong>Request report</strong> chooses the report and its parameters.</li>
  <li><strong>Refresh</strong> updates statuses; the page also polls while reports are queued.</li>
  <li><strong>Row menu</strong> offers Print and Export once the file is ready.</li>
  <li><strong>Empty state</strong> means no reports have been requested yet.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/reports-list.png" alt="Reports list showing one ready report job and the row action menu">
  <figcaption><strong>Reports.</strong> Reports list with one ready job and the row action menu.</figcaption>
</figure>

<h2 id="operations">Operations</h2>
<ol class="steps">
  <li><strong>Choose Request report.</strong></li>
  <li><strong>Choose the report type and parameters.</strong><p>Parameters usually include a period or class. Choose before requesting; a wrong parameter means requesting again.</p></li>
  <li><strong>Submit the request.</strong><p>The report appears with a queued or processing status.</p></li>
  <li><strong>Wait or refresh.</strong><p>Do not request the same report repeatedly while one is queued. Duplicates clutter the list and change nothing.</p></li>
  <li><strong>Open the finished report.</strong><p>Print or export when the file is ready. Print and export are separate permissions.</p></li>
</ol>

<h2 id="states">States</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Status</th><th>Meaning</th></tr></thead>
  <tbody>
    <tr><td><strong>Queued</strong></td><td>Waiting to be generated.</td></tr>
    <tr><td><strong>Processing</strong></td><td>Being generated.</td></tr>
    <tr><td><strong>Completed</strong></td><td>File is ready to print or export.</td></tr>
    <tr><td><strong>Failed</strong></td><td>Generation did not finish. Open the details for the reason, then request again if appropriate.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Reports capture data at generation time. A later correction does not rewrite an already completed report.</li>
  <li>Exported files contain school data. Store and share them according to the school's policy.</li>
  <li>This module is for generated report jobs; use <a href="#/module-financial-reports">Financial reports</a> for money summaries and <a href="#/module-report-cards">Report cards</a> for student results.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-financial-reports">Financial reports</a> &middot; <a href="#/module-report-cards">Report cards</a> &middot; <a href="#/module-audit">Audit history</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-audit',
    title: 'Audit history',
    group: 'modules',
    order: 29,
    summary: 'A filtered record of who changed what, when, and in which branch.',
    evidence: 'Verified in audit-page.tsx and audit-model.ts',
    body: `
<p class="lead">Audit history answers "who changed this?" without relying on memory. It records the action, the record type, the actor, the branch and a detail payload. It is read-only.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Library &amp; insights</strong></td><td>Audit history</td><td><code>/{schoolSlug}/audit</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>Requires <code>AUDIT_LOG_VIEW</code>. The results are scoped to the active branch and your assignment. There is no create, edit or delete action.</p>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Filters</strong>: Action, Record type, From and To. Choose them, then choose <strong>Apply</strong>.</li>
  <li><strong>Clear</strong> resets both the draft and applied filters.</li>
  <li><strong>Rows</strong> show the time, action, record type and a short identifier, actor identifier and a one-line detail.</li>
  <li><strong>Entry dialog</strong> shows full identifiers and the formatted details payload.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/audit-detail.png" alt="Audit history with its filters and the formatted change detail dialog">
  <figcaption><strong>Audit history.</strong> Audit history with its filters and the formatted change detail dialog.</figcaption>
</figure>

<h2 id="use">Investigating a change</h2>
<ol class="steps">
  <li><strong>Ask a precise question.</strong><p>For example: who changed a student's section last Tuesday?</p></li>
  <li><strong>Set a narrow date range.</strong><p>Start narrower than you think you need. The start date must not be after the end date.</p></li>
  <li><strong>Add the action or record type if known.</strong><p>This turns a long list into a short one.</p></li>
  <li><strong>Apply, then open the entry.</strong><p>Read the full identifiers and details. A short identifier is enough to locate the dialog's full value.</p></li>
  <li><strong>Compare with the record.</strong><p>Audit says what happened; the current record says what the state is now. Check both before drawing a conclusion.</p></li>
</ol>

<h2 id="fields">What each column means</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Column</th><th>Meaning</th></tr></thead>
  <tbody>
    <tr><td>When</td><td>Server time of the action.</td></tr>
    <tr><td>Action</td><td>The operation name, such as a create or update.</td></tr>
    <tr><td>Record</td><td>The record type and a shortened identifier.</td></tr>
    <tr><td>Done by</td><td>The actor's identifier, shortened in the list.</td></tr>
    <tr><td>Details</td><td>A one-line summary; the dialog shows the full payload.</td></tr>
  </tbody>
</table>
</div>

<h2 id="limits">Limits</h2>
<ul>
  <li>Audit history is not a report and does not export.</li>
  <li>It records actions, not reasons. A correction with a reason stores that reason in the result record, not necessarily in the audit line.</li>
  <li>Branch scope applies: a whole-school change may be recorded against the organisation rather than a branch.</li>
  <li>Do not use audit history to reconstruct deleted personal data; it is not a backup.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/role-leadership">Leadership role guide</a> &middot; <a href="#/workflow-access-review">Workflow: reviewing access</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-access',
    title: 'Users, roles & branches',
    group: 'modules',
    order: 30,
    summary: 'Manage accounts, design permission bundles, assign scopes, and define the campuses people work in.',
    evidence: 'Verified in users-page.tsx, user-detail-page.tsx, roles-page.tsx, branches-page.tsx and assign-role-dialog.tsx',
    body: `
<p class="lead">Access is three things: an <strong>account</strong>, a <strong>role</strong> made of permissions, and an <strong>assignment</strong> that connects the two in a place. Branches define those places. Understanding this separation prevents most access mistakes.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Administration</strong></td><td>Users</td><td><code>/{schoolSlug}/admin/users</code></td></tr>
    <tr><td><strong>Administration</strong></td><td>User detail</td><td><code>/{schoolSlug}/admin/users/{userId}</code></td></tr>
    <tr><td><strong>Administration</strong></td><td>Roles &amp; permissions</td><td><code>/{schoolSlug}/admin/roles</code></td></tr>
    <tr><td><strong>Administration</strong></td><td>Branches</td><td><code>/{schoolSlug}/admin/branches</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Area</th><th>Typical permissions</th></tr></thead>
  <tbody>
    <tr><td>Users list and detail</td><td><code>USER_VIEW</code>; create, update, disable/enable and reset password have their own codes</td></tr>
    <tr><td>Roles</td><td><code>ROLE_VIEW</code>, <code>ROLE_CREATE</code>, <code>ROLE_UPDATE</code>, <code>ROLE_DELETE</code>, <code>PERMISSION_VIEW</code></td></tr>
    <tr><td>Assignments</td><td><code>ROLE_ASSIGN</code>, <code>ROLE_REVOKE</code>, and <code>STAFF_ASSIGN_ROLE</code> from the staff screen</td></tr>
    <tr><td>Branches</td><td><code>BRANCH_VIEW</code>, <code>BRANCH_CREATE</code>, <code>BRANCH_UPDATE</code>, <code>BRANCH_DELETE</code> (archive is a branch action; the main branch cannot be archived)</td></tr>
  </tbody>
</table>
</div>

<h2 id="understanding">Understanding the model</h2>
<figure>
  <img class="diagram" src="assets/diagrams/org-branch.svg" alt="One organisation containing three branches. Staff assignments point either to the organisation as a whole or to a single branch.">
  <figcaption><strong>Organisation and branches.</strong> A whole-school assignment applies in every branch. A branch assignment applies only where it was made.</figcaption>
</figure>
<div class="table-wrap">
<table>
  <thead><tr><th>Idea</th><th>What it is</th><th>Where it is managed</th></tr></thead>
  <tbody>
    <tr><td><strong>User account</strong></td><td>The sign-in identity.</td><td>Users</td></tr>
    <tr><td><strong>Role</strong></td><td>A named bundle of permission codes.</td><td>Roles &amp; permissions</td></tr>
    <tr><td><strong>Assignment</strong></td><td>A role given to an account with a scope.</td><td>User detail, Staff, or Assign a role</td></tr>
    <tr><td><strong>Scope</strong></td><td>Whole school or one branch, optionally limited to resources.</td><td>Assignment dialog</td></tr>
    <tr><td><strong>Branch</strong></td><td>A campus that records belong to.</td><td>Branches</td></tr>
  </tbody>
</table>
</div>

<h2 id="users">Users</h2>
<ul>
  <li><strong>List</strong> shows accounts with their status and assignments.</li>
  <li><strong>Disable</strong> stops sign-in without deleting history. <strong>Enable</strong> restores it.</li>
  <li><strong>Reset password</strong> issues a new temporary password; it does not reveal the old one.</li>
  <li><strong>User detail</strong> is where assignments are added or revoked and where the effective access can be reviewed.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/access-user-detail.png" alt="User detail showing a teacher role assignment scoped to one branch">
  <figcaption><strong>User detail.</strong> User detail showing a teacher role assignment scoped to Main Campus.</figcaption>
</figure>

<h3 id="assign">Assign a role</h3>
<ol class="steps">
  <li><strong>Open the user's record or the staff row menu and choose Assign a role.</strong></li>
  <li><strong>Choose the role.</strong><p>Read its permissions if you are unsure; the name alone is not a promise.</p></li>
  <li><strong>Choose the scope.</strong><p><strong>One branch</strong> applies only in the selected branch. <strong>Whole school</strong> applies across the organisation.</p></li>
  <li><strong>Optionally limit the assignment.</strong><p>Choose <strong>Limit to a class, subject or student</strong> to restrict what the role can touch inside its scope. Available resource types include class section, class, subject and student.</p></li>
  <li><strong>Save, then verify.</strong><p>Open the user's access summary. Ask the person to sign in and confirm the intended menus appear and unintended ones do not.</p></li>
</ol>

<h3 id="revoke">Revoke access</h3>
<p>Remove the assignment rather than editing the role to remove a permission for everyone. Disable the account when the person leaves. Revocation takes effect on the next request; the person may need to refresh or sign in again to see the menu change.</p>

<h2 id="roles">Roles &amp; permissions</h2>
<ul>
  <li><strong>New role</strong> creates a custom bundle owned by the school.</li>
  <li>The editor can tick a whole area or search for a single permission, then save.</li>
  <li>Built-in roles are editable. Two schools can use "Teacher" differently.</li>
  <li>Deleting a role that is still assigned should be avoided; revoke assignments first.</li>
</ul>
<p>Use the <a href="#/permissions">permission dictionary</a> to check a code's module, impact and seeded roles before adding it.</p>

<h2 id="branches">Branches</h2>
<ul>
  <li><strong>Add branch</strong> defines a campus inside the organisation. It requires <code>BRANCH_CREATE</code> and appears on the Branches page.</li>
  <li>The dialog fields are <strong>Name</strong> (required), <strong>Branch code</strong> (optional, uppercased; letters, numbers and hyphens up to 20 characters, used in admission numbers when the <code>{BRANCH}</code> format is chosen), <strong>Address</strong> (optional) and <strong>Time zone</strong> (optional, used for dates and times in that branch). The existing branch can be edited with <strong>Edit branch</strong>.</li>
  <li>The table marks the default campus <strong>Main</strong>. <strong>Set as main</strong> changes which branch is the default and warns that the previous main loses the badge. Only one default branch is allowed per organisation.</li>
  <li>Branches can be <strong>Archived</strong> and <strong>Restored</strong>. Archived branches are hidden from active lists; their records stay intact. The main branch cannot be archived &mdash; choose another main branch first.</li>
  <li>If your plan's branch limit is reached, the <strong>Add branch</strong> button is hidden and the page shows: <em>Your plan's branch limit has been reached. Upgrade to add more campuses.</em> See <a href="#/module-subscription">Subscription &amp; limits</a>.</li>
  <li>The branch switcher in the top bar lists branches you can enter.</li>
  <li>Most operational records belong to a branch. Moving a record between branches is a deliberate operation, not a filter.</li>
  <li>There is no delete action in the branch row menu on this screen. Removing a branch with records is not offered here; use the correct branch from the start and ask an owner if a campus must be retired.</li>
</ul>

<h2 id="cautions">Cautions</h2>
<ul>
  <li><strong>Visibility is not security.</strong> Hiding a button is convenience; the server checks the permission and scope on every request.</li>
  <li><strong>A menu can appear while an action fails</strong> if the menu rule and the action require different codes. Read the <a href="#/access-scopes">access model</a>.</li>
  <li><strong>Role names are labels.</strong> A role called Principal with no permissions can do nothing.</li>
  <li>Every assignment change is recorded in audit history.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/access-scopes">Branches, roles and scopes</a> &middot; <a href="#/permissions">Permission dictionary</a> &middot; <a href="#/workflow-access-review">Workflow: reviewing access</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-settings',
    title: 'Organization settings',
    group: 'modules',
    order: 31,
    summary: 'School identity, appearance, document names, regional formats, admissions rules and the danger zone.',
    evidence: 'Verified in organization-page.tsx: six tabs and their controls',
    body: `
<p class="lead">Organization settings shape how the school presents itself and how some records are created. Changes here reach documents, the sign-in experience and every branch.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Administration</strong></td><td>Organization settings</td><td><code>/{schoolSlug}/admin/organization</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>Viewing <strong>School details</strong> requires <code>SCHOOL_VIEW</code>; editing it needs <code>SCHOOL_UPDATE</code>. The other tabs require <code>SCHOOL_SETTINGS_VIEW</code> to see and <code>SCHOOL_SETTINGS_UPDATE</code> to change; branding changes may additionally need <code>BRANDING_MANAGE</code>. The <strong>Danger zone</strong> tab appears only with <code>SCHOOL_EXPORT</code> or <code>SCHOOL_DELETE</code>, which are owner-level codes.</p>

<h2 id="tabs">The six tabs</h2>
<p>The tab strip itself is permission-dependent. A person without <code>SCHOOL_VIEW</code> sees only the settings tabs, and one without <code>SCHOOL_SETTINGS_VIEW</code> sees only School details (if permitted) and the Danger zone (if permitted). With no qualifying code the page shows a forbidden state. Tabs you can see but not change are read-only, with a note asking a school administrator for updates; controls are disabled or inert rather than hidden.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Tab</th><th>What it controls</th></tr></thead>
  <tbody>
    <tr><td><strong>School details</strong></td><td>School name, contact details and logo. These appear on documents and in the app shell.</td></tr>
    <tr><td><strong>Appearance</strong></td><td>Brand colours and visual identity used across the application and family-facing pages.</td></tr>
    <tr><td><strong>Names &amp; documents</strong></td><td>How people's names are displayed, how documents are headed, the school logo, student ID card design, report-card signatories and stamp, and a link to the report-card fee-clearance policy.</td></tr>
    <tr><td><strong>Language &amp; region</strong></td><td>Language and regional formats used for dates, numbers and currency displays.</td></tr>
    <tr><td><strong>Admissions</strong></td><td>Admissions behaviour, including whether admission numbers are allocated automatically or entered by hand.</td></tr>
    <tr><td><strong>Danger zone</strong></td><td>Organisation-level export and deletion. These are irreversible and restricted to the owner.</td></tr>
  </tbody>
</table>
</div>

<figure>
  <img class="diagram" src="assets/screenshots/settings-organization.png" alt="Organization settings showing the six tab labels and School details form">
  <figcaption><strong>Organization settings.</strong> Organization settings with the six tabs and the School details form.</figcaption>
</figure>

<figure>
  <img class="diagram" src="assets/screenshots/settings-danger-zone.png" alt="Organization settings Danger zone tab in the school owner context">
  <figcaption><strong>Danger zone.</strong> Danger zone tab in the school owner context.</figcaption>
</figure>

<h2 id="identity">Set the school identity</h2>
<ol class="steps">
  <li><strong>Open School details.</strong></li>
  <li><strong>Check the school name and contact details.</strong><p>These appear on family-facing documents. Correct spelling matters more here than anywhere else.</p></li>
  <li><strong>Upload the logo.</strong><p>Use a clear image on a plain background. The logo is also available in <a href="#/module-files">Files</a> and is marked there as the school logo.</p></li>
  <li><strong>Save.</strong><p>Refresh a printed document to confirm the new identity appears.</p></li>
</ol>

<h2 id="documents">Names, documents and report-card controls</h2>
<p>The <strong>Names &amp; documents</strong> tab also holds <strong>Student ID card design</strong> (layout, colours, branch/class visibility and back-of-card instructions) and the branch head-teacher signatory plus the organisation-wide report-card stamp. A locked head-teacher signature cannot be changed until the school owner or delegated branch head teacher unlocks it. A <strong>Report card fee clearance policy</strong> panel links to <a href="#/module-report-cards">Payment settings</a>, where only the School Owner can change the three fee-clearance switches. See <a href="#/module-student-id-cards">Student ID cards</a> and <a href="#/module-report-cards">Report cards</a>.</p>

<h2 id="appearance">Appearance and regional formats</h2>
<p>Appearance controls brand colours. Language &amp; region controls how dates, numbers and currency are displayed; it does not translate the documentation or change the underlying data. Choose formats that match what families and staff expect, then check one report and one bill.</p>

<h2 id="admissions">Admissions rules</h2>
<p>The Admissions tab decides whether admission numbers are generated by the system or entered manually during enrollment. Change it deliberately: existing students keep their numbers, but new enrollments follow the new rule. Tell the front desk before changing it.</p>

<h2 id="danger">Danger zone</h2>
<div class="callout danger">
  <p class="callout-title">Irreversible organisation actions</p>
  <p>Exporting the school produces a complete copy of organisation data. Deleting the school schedules destruction of that data. Both are owner-level actions. Confirm exports are stored securely, and treat deletion as a last resort with a written decision behind it.</p>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Settings apply across branches, not just the active one.</li>
  <li>A logo or colour change propagates to documents that are generated after the change; already printed documents keep their appearance.</li>
  <li>Changes are recorded in audit history.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-files">Files</a> &middot; <a href="#/module-student-id-cards">Student ID cards</a> &middot; <a href="#/module-report-cards">Report cards</a> &middot; <a href="#/module-payment-settings">Payment settings</a> &middot; <a href="#/module-access">Users, roles &amp; branches</a> &middot; <a href="#/role-leadership">Leadership role guide</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-payment-settings',
    title: 'Payment settings',
    group: 'modules',
    order: 32,
    summary: 'Set the school bank transfer details, online payment provider keys, and the school-wide base currency used by finance.',
    evidence: 'Verified in payment-settings-page.tsx, payment-settings.ts, navigation.ts/router.ts, and finance manual-payment/checkout flow',
    body: `
<p class="lead">Payment settings tell parents where to pay and tell School OS how online fee payments should be charged. It also holds the school's base currency, which finance screens and parent payment screens use everywhere.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Administration</strong></td><td>Payment settings</td><td><code>/{schoolSlug}/admin/payment-settings</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Requirement</th></tr></thead>
  <tbody>
    <tr><td>Open Payment settings</td><td><code>SCHOOL_SETTINGS_UPDATE</code></td></tr>
    <tr><td>Plan/subscription</td><td>Available only while the school subscription is active (organization-settings entitlement gate).</td></tr>
  </tbody>
</table>
</div>
<p>If the school subscription is inactive, the Payment settings menu item is hidden and the page is not available.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>An active school subscription.</li>
  <li>The school's official bank transfer details, if you want parents to pay by transfer.</li>
  <li>Paystack keys from your Paystack account, if you want online checkout to use this school's own provider keys.</li>
  <li>A deliberate decision on the school base currency before creating fees and sharing bills.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/settings-payment-settings.png" alt="Payment settings page showing manual bank transfer details, Paystack provider fields and base currency">
  <figcaption><strong>Payment settings.</strong> Manual bank transfer details, online provider configuration and the school base currency.</figcaption>
</figure>

<h2 id="manual">Manual bank payment</h2>
<p>The <strong>Manual bank payment</strong> card controls the bank-transfer option parents see on <a href="#/module-bills">Bills</a>.</p>
<ul>
  <li><strong>Enable manual bank payment</strong> shows or hides the transfer option for parents.</li>
  <li><strong>Transfer details</strong> is a free-form box. Write everything parents need: bank name, account name, account number, routing/branch code, and any transfer instruction. The text is shown exactly as typed on the Bills page.</li>
  <li>After transferring, parents upload a receipt from Bills. An accountant verifies or rejects the submitted proof in <a href="#/module-payments">Payments &amp; receipts</a>.</li>
</ul>

<h2 id="provider">Online payment provider</h2>
<p>The <strong>Online payment provider</strong> card configures Paystack for this school.</p>
<ul>
  <li><strong>Provider</strong> selects the online provider (Paystack).</li>
  <li><strong>Paystack public key</strong> is stored for checkout.</li>
  <li><strong>Paystack secret key</strong> is write-only. Leave it blank to keep the stored key; enter a new key to replace it. Keys are encrypted at rest and are never shown again after saving.</li>
  <li>The badge shows <strong>Secret key configured</strong> when this school has its own stored secret key, or <strong>Using the deployment-wide key</strong> when no school-specific secret key is stored.</li>
</ul>

<h2 id="currency">Base currency</h2>
<p>The <strong>Base currency</strong> card sets one currency for the whole school.</p>
<ul>
  <li>Fees, bills, payments, receipts and every parent screen use this currency automatically.</li>
  <li>Online checkout charges in this currency too.</li>
  <li>Use <strong>Save currency</strong> to apply it. The preview shows how amounts will be formatted.</li>
</ul>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Manual bank payment and online checkout are different flows. A transfer receipt does not settle a bill until it is reviewed in Payments &amp; receipts.</li>
  <li>Do not paste secret keys into chat or tickets. The secret key field is intentionally hidden after save.</li>
  <li>Changing currency affects how finance amounts are displayed/charged across the school. Set it deliberately before rolling out fees.</li>
  <li>Payment settings are separate from Organization settings; use <a href="#/module-settings">Organization settings</a> for school identity and regional display formats.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-bills">Bills</a> &middot; <a href="#/module-payments">Payments &amp; receipts</a> &middot; <a href="#/module-fees">Fees</a> &middot; <a href="#/module-settings">Organization settings</a> &middot; <a href="#/module-subscription">Subscription &amp; limits</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-custom-fields',
    title: 'Custom fields',
    group: 'modules',
    order: 33,
    summary: 'Add the extra information your school collects when creating users, staff and students.',
    evidence: 'Verified in custom-fields-settings-page.tsx and field-manager',
    body: `
<p class="lead">Custom fields extend the built-in forms. They appear under <strong>Additional information</strong> on the relevant screens, so the school can collect what it needs without a code change.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Administration</strong></td><td>Custom fields</td><td><code>/{schoolSlug}/admin/custom-fields</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu requires <code>FORM_UPDATE</code>. Viewing without that permission is possible where the page is reachable, but the fields are read-only and the screen says so.</p>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Tabs</strong>: <strong>Users and staff</strong> and <strong>Students</strong>. Each has its own field set.</li>
  <li><strong>Field manager</strong> adds, edits, reorders and switches fields on or off.</li>
  <li><strong>Preview</strong> shows the resulting form beside the manager.</li>
  <li><strong>Switching a field off</strong> hides it from new records. Values already saved are kept.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/settings-custom-fields.png" alt="Custom fields for Students with two fields and the live preview">
  <figcaption><strong>Custom fields.</strong> Custom fields for Students with two fields and the live preview.</figcaption>
</figure>

<h2 id="operations">Operations</h2>
<ol class="steps">
  <li><strong>Choose the tab</strong> for the people you are extending.</li>
  <li><strong>Add a field.</strong><p>Give it a clear label and choose the field type. Use help text where the expected format is not obvious.</p></li>
  <li><strong>Mark it required if the school cannot operate without it.</strong><p>Required fields block record creation for everyone, so be conservative.</p></li>
  <li><strong>Order the fields.</strong><p>Group related questions together; the order is the order people will see.</p></li>
  <li><strong>Check the preview.</strong><p>Confirm the field reads sensibly in context.</p></li>
  <li><strong>Save.</strong><p>The field appears on new records. Existing records show it empty until edited.</p></li>
</ol>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Do not use custom fields for sensitive data unless the school has agreed how it will be protected and retained.</li>
  <li>Turning a field off does not delete existing values, and turning it back on reveals them again.</li>
  <li>Renaming a field changes the label, not the meaning of the data already stored. Tell staff before renaming.</li>
  <li>Custom fields appear in forms but are not a substitute for a <a href="#/module-forms">Form</a>, which is for one-off collection.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-forms">Forms</a> &middot; <a href="#/module-students">Students</a> &middot; <a href="#/module-staff">Staff</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-files',
    title: 'Files',
    group: 'modules',
    order: 34,
    summary: 'The school media library: upload, find, download and delete documents and images, with storage usage visible.',
    evidence: 'Verified in files-page.tsx, upload-dialog.tsx and files-model.ts',
    body: `
<p class="lead">Files holds documents and images used across the school, including the school logo. Storage is finite, so the page shows how much is used and lets you remove what is no longer needed.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Administration</strong></td><td>Files</td><td><code>/{schoolSlug}/files</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu requires <code>ASSET_VIEW</code>. Uploading requires <code>ASSET_UPLOAD</code>; deleting requires <code>ASSET_DELETE</code>. Branding changes may require <code>BRANDING_MANAGE</code>.</p>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Storage card</strong> shows used space, and the limit where the school has one.</li>
  <li><strong>Search by name</strong> and a <strong>category</strong> filter narrow the list.</li>
  <li><strong>Columns</strong>: Name, Category, Size, Uploaded (with uploader) and actions.</li>
  <li><strong>School logo</strong> is marked with a badge.</li>
  <li><strong>Empty state</strong> distinguishes no files yet from no matches.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/files-list.png" alt="Files page showing storage usage and uploaded school files">
  <figcaption>Files page showing storage usage and uploaded school files.</figcaption>
</figure>
</div>

<h2 id="operations">Operations</h2>
<h3 id="upload">Upload a file</h3>
<ol class="steps">
  <li><strong>Choose Upload a file.</strong></li>
  <li><strong>Select the file and category.</strong><p>The category controls where the file is offered elsewhere, such as branding or documents.</p></li>
  <li><strong>Upload.</strong><p>The file appears with its size and your name as uploader.</p></li>
  <li><strong>Check storage.</strong><p>If the bar is near its limit, remove unused files before uploading more.</p></li>
</ol>

<h3 id="use">Use a file</h3>
<p>Open a row to view details and download. Files used as the school logo are also managed from <a href="#/module-settings">Organization settings</a>. Replacing a logo should be done from the settings that own that purpose, not by deleting the file from here.</p>

<h3 id="delete">Delete a file</h3>
<div class="callout warning">
  <p class="callout-title">Deleting can break what uses the file</p>
  <p>The confirmation warns that anything still using the file may lose it. Check the file's usage before deleting. If a file is referenced by a news post, form or document, replace the reference first.</p>
</div>
<p>Some files cannot be deleted even with the permission, for example those the system treats as part of branding or history.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>File</td><td>Yes</td><td>Size limits apply. Images used as logos should be clear at small sizes.</td></tr>
    <tr><td>Name</td><td>Optional</td><td>Defaults to the file name; a descriptive name makes search useful.</td></tr>
    <tr><td>Category</td><td>Yes</td><td>Controls how the file is grouped and where it can be used.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Files are visible to anyone with <code>ASSET_VIEW</code>; do not store confidential documents here as a private folder.</li>
  <li>Uploaded personal data is still personal data. Remove files when the purpose ends.</li>
  <li>Deletion is recorded in audit history.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-settings">Organization settings</a> &middot; <a href="#/module-news">News</a> &middot; <a href="#/module-forms">Forms</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-legal-security',
    title: 'Legal agreements and account security',
    group: 'modules',
    order: 35,
    summary: 'Accept the terms that apply to you, review acceptance history, request your data, and protect your account with two-factor authentication.',
    evidence: 'Verified in legal-page.tsx, security-page.tsx and two-factor flows',
    body: `
<p class="lead">This guide covers two related screens: Legal agreements, which records consent, and Security, which protects your account. Neither replaces the other, and neither is the same as the school owner's one-time email confirmation at registration.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Administration</strong></td><td>Legal agreements</td><td><code>/{schoolSlug}/legal</code></td></tr>
    <tr><td><strong>Account</strong></td><td>Security</td><td><code>/{schoolSlug}/account/security</code></td></tr>
  </tbody>
</table>
</div>
<p>Public policy pages are readable without signing in: <code>/{schoolSlug}/policies</code>, <code>/{schoolSlug}/policies/{docKey}</code> and <code>/{schoolSlug}/privacy-request</code>.</p>

<h2 id="legal-access">Legal access requirements</h2>
<p>Viewing agreements requires <code>LEGAL_VIEW</code> or <code>LEGAL_ACCEPT</code>. Accepting requires <code>LEGAL_ACCEPT</code>. Acceptance history requires <code>LEGAL_VIEW</code>.</p>

<h2 id="legal-understanding">Understanding Legal agreements</h2>
<ul>
  <li><strong>Agreements tab</strong> lists each document with its version, effective date and who must accept it.</li>
  <li><strong>Accepted by</strong> can be <strong>Each person</strong>, <strong>The school</strong> or <strong>Not required</strong>.</li>
  <li><strong>Status</strong> shows Accepted with a date, Waiting for you, Not required, or that an owner or administrator must act.</li>
  <li><strong>Acceptance history</strong> lists who accepted which version, when, and from which address.</li>
  <li><strong>Data request</strong> opens a privacy request form without leaving the page.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/legal-agreements.png" alt="Legal agreements page showing agreement statuses">
  <figcaption>Legal agreements page showing the statuses of school legal documents.</figcaption>
</figure>
</div>

<h2 id="accept">Read and accept an agreement</h2>
<ol class="steps">
  <li><strong>Open Legal agreements.</strong><p>If a gate appeared at sign-in, it leads here as well.</p></li>
  <li><strong>Find the agreement marked Waiting for you.</strong></li>
  <li><strong>Choose Read and accept.</strong></li>
  <li><strong>Read the document in the dialog.</strong><p>Do not accept on someone else's behalf; the record includes who accepted and when.</p></li>
  <li><strong>Accept.</strong><p>The status becomes Accepted with a date, and the acceptance appears in history.</p></li>
</ol>

<h2 id="email-confirmation-vs-2fa">Email confirmation is not two-factor authentication</h2>
<p>These are separate checks and neither substitutes for the other:</p>
<ul>
  <li><strong>School email confirmation</strong> is a one-time gate on the owner account created by school registration. A link is emailed at registration; until it is used, sign-in returns <code>EMAIL_NOT_VERIFIED</code> and the sign-in page offers <strong>Resend verification email</strong>. Links expire after 24 hours and resends have a 60-second cooldown. Staff accounts created from the Staff page are not gated.</li>
  <li><strong>Two-factor authentication</strong> is an optional, per-account setting managed on the Security screen and applied at every sign-in for anyone who turns it on. It uses an authenticator app plus one-time recovery codes; a challenge expires after five minutes.</li>
</ul>
<p>Confirming your email does not enable two-factor authentication, and setting up two-factor authentication does not satisfy the registration gate for an owner. If you are locked out by <code>EMAIL_NOT_VERIFIED</code>, use the confirmation link; if your authenticator code is rejected, use a recovery code or ask an administrator for help.</p>

<h2 id="security">Account security</h2>
<p>Security manages two-factor authentication. The screen shows whether it is on and when it was enabled.</p>
<h3 id="enable-2fa">Turn on two-factor authentication</h3>
<ol class="steps">
  <li><strong>Open Security and choose the setup action.</strong></li>
  <li><strong>Scan the QR code with an authenticator app.</strong><p>If scanning is impossible, enter the displayed secret manually.</p></li>
  <li><strong>Enter the six-digit code to confirm.</strong><p>Setup is not complete until a code is confirmed.</p></li>
  <li><strong>Save the recovery codes.</strong><p>They are shown once. Download or copy them and keep them offline. Each code works once.</p></li>
  <li><strong>Acknowledge that you have stored them.</strong><p>You cannot leave the panel without confirming.</p></li>
</ol>

<h3 id="disable-2fa">Turn it off or regenerate codes</h3>
<p>Disabling requires your password and a current code. The server deliberately does not say which one was wrong; the message asks you to check both. Regenerating recovery codes invalidates the old set immediately, so replace your stored copy.</p>

<div class="callout warning">
  <p class="callout-title">Lost authenticator and no recovery codes</p>
  <p>A school administrator must help you regain access. Do not create a second account to work around it; that fragments the audit trail and may breach the school's policy.</p>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Recovery codes are equivalent to your password. Do not email them to yourself or store them in a shared drive.</li>
  <li>Acceptance history is evidence. Do not attempt to recreate an acceptance by asking someone else to click on your behalf.</li>
  <li>Two-factor challenges expire after five minutes; if yours lapses, sign in again.</li>
  <li>The public policy pages must remain reachable without an account; do not assume a signed-in user is required to read them.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/getting-started">Getting started</a> &middot; <a href="#/role-family">Family &amp; learner guide</a> &middot; <a href="#/troubleshooting">Troubleshooting</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-support',
    title: 'Support',
    group: 'modules',
    order: 36,
    summary: 'Open a support ticket, follow its status, reply, and reopen a resolved issue.',
    evidence: 'Verified in support-page.tsx, ticket-detail-page.tsx and support-model.ts',
    body: `
<p class="lead">Support is the route to the product team. A ticket has a subject, a category, a priority and a status, and keeps the conversation in one place so nothing depends on a private email thread.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Help</strong></td><td>Support</td><td><code>/{schoolSlug}/support</code></td></tr>
    <tr><td><strong>Help</strong></td><td>Ticket detail</td><td><code>/{schoolSlug}/support/{ticketId}</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu appears with <code>SUPPORT_TICKET_CREATE</code>, <code>SUPPORT_TICKET_VIEW_OWN</code> or <code>SUPPORT_TICKET_VIEW</code>. Replying requires <code>SUPPORT_TICKET_REPLY</code>; reopening requires <code>SUPPORT_TICKET_REOPEN</code>.</p>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Search</strong> by subject or ticket number.</li>
  <li><strong>Filters</strong>: Status, About (category), Priority, and an opened-from/opened-to date range.</li>
  <li><strong>List</strong> shows tickets with status and priority.</li>
  <li><strong>Ticket detail</strong> holds the conversation and the reply box.</li>
  <li><strong>Empty state</strong> distinguishes no tickets from no matches.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/support-list.png" alt="Support tickets page showing ticket statuses and filters">
  <figcaption>Support tickets page showing ticket statuses and available filters.</figcaption>
</figure>
</div>

<h2 id="statuses">Statuses</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Status</th><th>Meaning</th></tr></thead>
  <tbody>
    <tr><td><strong>Open</strong></td><td>Submitted and awaiting triage or work.</td></tr>
    <tr><td><strong>In progress</strong></td><td>Being worked on.</td></tr>
    <tr><td><strong>Waiting for customer</strong></td><td>Support needs information or an action from you.</td></tr>
    <tr><td><strong>Waiting for support</strong></td><td>You have replied; support needs to respond.</td></tr>
    <tr><td><strong>Resolved</strong></td><td>The issue is answered or fixed.</td></tr>
    <tr><td><strong>Closed</strong></td><td>The ticket is finished and no longer active.</td></tr>
  </tbody>
</table>
</div>

<h2 id="operations">Operations</h2>
<h3 id="create">Open a ticket</h3>
<ol class="steps">
  <li><strong>Choose the new-ticket action.</strong></li>
  <li><strong>Write a specific subject.</strong><p>Name the screen and the action, such as "Cannot publish timetable for First term".</p></li>
  <li><strong>Choose the category.</strong><p>Pick the closest area. A wrong category slows triage.</p></li>
  <li><strong>Choose the priority honestly.</strong><p>Reserve the highest priority for work that stops the school.</p></li>
  <li><strong>Describe what you did, what you expected and what happened.</strong><p>Include the exact error text and the approximate time. Do not include passwords or personal student data.</p></li>
  <li><strong>Submit.</strong><p>The ticket appears with an Open status and a ticket number.</p></li>
</ol>

<h3 id="reply">Reply and follow up</h3>
<p>Open the ticket and reply in the thread. If support asks for information, answering moves the ticket back to Waiting for support. Do not open a second ticket for the same issue; it splits the history.</p>

<h3 id="reopen">Reopen or close</h3>
<p>If a resolved issue returns, reopen the same ticket where permitted and explain what changed. Closing is not the same as deleting: the conversation remains available for reference.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Subject</td><td>Yes</td><td>Specific and searchable.</td></tr>
    <tr><td>Category</td><td>Yes</td><td>From the support categories offered.</td></tr>
    <tr><td>Priority</td><td>Yes</td><td>Use the school's agreed definition of urgent.</td></tr>
    <tr><td>Description</td><td>Yes</td><td>Steps, expectation, actual result, error text.</td></tr>
    <tr><td>Reply</td><td>To respond</td><td>Adds to the existing thread.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Never include passwords, recovery codes, full card numbers or student records in a ticket.</li>
  <li>Screenshots attached to tickets must be redacted; Crop to the relevant area and blur names.</li>
  <li>Support cannot change your school's data without authorization. A ticket is a request, not a permission grant.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/troubleshooting">Troubleshooting handbook</a> &middot; <a href="#/faq">FAQ</a> &middot; <a href="#/module-audit">Audit history</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-subscription',
    title: 'Subscription & limits',
    group: 'modules',
    order: 37,
    summary: 'See the current plan, change it, check resource limits and follow payment history.',
    evidence: 'Verified in subscription-page.tsx, navigation rules and branches-page.tsx plan gate',
    body: `
<p class="lead">The subscription page shows what the school is entitled to use. It is a plan and limits screen, not the school's fee module: tuition, bills and payments from families live under <a href="#/module-finance">Finance</a>.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Administration</strong></td><td>Subscription &amp; limits</td><td><code>/{schoolSlug}/subscription</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu item requires <code>SCHOOL_SETTINGS_UPDATE</code>. Without it the page is not offered in navigation; this is a setting about the whole school, not a branch-scoped action.</p>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Current plan</strong> shows the plan name and status badge, a validity date or <em>No end date recorded</em>, and a warning that some features may be limited when the subscription is inactive. With no subscription yet, the page says <em>No active subscription yet</em>.</li>
  <li><strong>Choose a plan</strong> has Plan, Duration (months, default 12), Payment provider (blank uses the default) and Billing email. The action reads <strong>Subscribe now</strong> or <strong>Change plan</strong>.</li>
  <li><strong>Your limits</strong> lists plan resources. Flags show <strong>Enabled</strong> or <strong>Disabled</strong>; limits show <em>used / limit</em> or <strong>Unlimited</strong>, with a progress bar for numeric limits. If no restrictions are configured the page says so.</li>
  <li><strong>Payment history</strong> lists each payment's reference, currency, amount, date and status, with a <strong>Continue</strong> link when a checkout URL is still available. An empty history reads <em>No payments yet</em>.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/subscription-plan.png" alt="Subscription and limits page showing the current plan, resource usage and payment history">
  <figcaption>Subscription &amp; limits showing the current plan, resource usage and payment history.</figcaption>
</figure>
</div>

<h2 id="change">Choose or change a plan</h2>
<ol class="steps">
  <li><strong>Pick a Plan.</strong><p>Options show the name, currency, price and billing interval.</p></li>
  <li><strong>Set Duration (months) and, if needed, Payment provider.</strong><p>Leaving the provider blank uses the default. Provider configuration is outside this handbook.</p></li>
  <li><strong>Add a Billing email if the provider needs one.</strong></li>
  <li><strong>Choose Subscribe now or Change plan.</strong><p>The page confirms checkout was initialized and opens the provider's checkout URL. If no redirect URL is returned, the page reports that the payment is pending verification.</p></li>
  <li><strong>Check the result in Payment history.</strong><p>A successful payment is marked <code>SUCCESS</code>; a failed one is marked <code>FAILED</code>. Use <strong>Continue</strong> for a checkout that still needs completing.</p></li>
</ol>

<h2 id="limits">Limits in daily work</h2>
<p>Plan limits are enforced beyond this page. The clearest example is <a href="#/module-access">Branches</a>: when the plan's branch limit is reached, <strong>Add branch</strong> is hidden and the page asks the school to upgrade. Check <strong>Your limits</strong> here first when an expected action is missing.</p>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>The school does not handle card details in this screen; checkout happens at the provider.</li>
  <li>Inactive subscriptions may limit features. Do not assume a missing action is a permission problem until the plan status is checked.</li>
  <li>Subscription payments are separate from family fee payments and do not create student bills or receipts.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-access">Users, roles &amp; branches</a> &middot; <a href="#/module-settings">Organization settings</a> &middot; <a href="#/troubleshooting">Troubleshooting</a></li>
</ul>
`
  });
})();
