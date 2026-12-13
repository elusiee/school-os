/* Module guides F: report card designer, student ID cards. */
(function () {
  'use strict';

  DOCS.add({
    slug: 'module-report-card-designer',
    title: 'Report card designer',
    group: 'modules',
    order: 41,
    summary: 'Design report card templates, manage assessments and custom sections, assign templates, and enter student-specific report data.',
    evidence: 'Verified in report-card-designer-page.tsx, report-card-designer.ts, BuiltInReportCardTemplates.java and V69',
    body: `
<p class="lead">The report card designer builds the document a result is printed on. It keeps template design, assessment content, custom sections, assignments and student-specific data in separate tabs so a design change cannot quietly rewrite a result.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Teaching</strong></td><td>Report card designer</td><td><code>/{schoolSlug}/report-card-designer</code></td></tr>
  </tbody>
</table>
</div>
<p>There is no separate address for each tab; the six tabs are sections of this one page.</p>

<h2 id="access">Access requirements</h2>
<p>The menu appears when the account holds any of the seven <code>REPORT_CARD_*</code> codes and also has the <code>report_card_generation</code> entitlement. Once inside, each action is checked separately.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>View templates and previews</td><td><code>REPORT_CARD_TEMPLATE_VIEW</code></td></tr>
    <tr><td>Create a template</td><td><code>REPORT_CARD_TEMPLATE_CREATE</code></td></tr>
    <tr><td>Change a template design</td><td><code>REPORT_CARD_TEMPLATE_UPDATE</code></td></tr>
    <tr><td>Activate or deactivate a template</td><td><code>REPORT_CARD_TEMPLATE_ACTIVATE</code></td></tr>
    <tr><td>Assign templates to classes or levels</td><td><code>REPORT_CARD_TEMPLATE_ASSIGN</code></td></tr>
    <tr><td>Manage traits, categories and rating scales</td><td><code>REPORT_CARD_ASSESSMENT_MANAGE</code></td></tr>
    <tr><td>Enter student-specific custom report information</td><td><code>REPORT_CARD_CUSTOM_DATA_ENTRY</code></td></tr>
  </tbody>
</table>
</div>
<p>In-page checks group the codes: <code>UPDATE</code>, <code>CREATE</code> and <code>ACTIVATE</code> allow design management; <code>ASSIGN</code> allows assignment; <code>ASSESSMENT_MANAGE</code> allows assessment configuration; <code>CUSTOM_DATA_ENTRY</code> opens the <strong>Student data</strong> tab. A reader with only <code>VIEW</code> sees the gallery, can use <strong>Preview</strong> and sees <em>Read-only access</em>. Without <code>CUSTOM_DATA_ENTRY</code> the Student data tab says <em>No data-entry access</em>. The header also shows a <strong>Fee clearance policy</strong> link to Payment settings when <code>SCHOOL_SETTINGS_UPDATE</code> is held.</p>

<h3 id="role-grants">Role grants</h3>
<p>All seven codes are module <em>RESULTS</em> permissions. V69 grants them as follows:</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Role</th><th>Codes granted</th></tr></thead>
  <tbody>
    <tr><td><strong>SCHOOL_OWNER</strong></td><td>All seven <code>REPORT_CARD_*</code> codes.</td></tr>
    <tr><td><strong>SCHOOL_ADMINISTRATOR</strong></td><td>VIEW, CREATE, UPDATE, ACTIVATE, ASSIGN and ASSESSMENT_MANAGE.</td></tr>
    <tr><td><strong>PRINCIPAL</strong> and <strong>VICE_PRINCIPAL</strong></td><td>VIEW, ASSESSMENT_MANAGE and CUSTOM_DATA_ENTRY.</td></tr>
    <tr><td><strong>TEACHER</strong> and <strong>CLASS_TEACHER</strong></td><td>VIEW and CUSTOM_DATA_ENTRY.</td></tr>
  </tbody>
</table>
</div>

<figure>
  <img class="diagram" src="assets/screenshots/report-card-designer.png" alt="Report card designer showing template gallery and design controls">
  <figcaption>Report card designer with template gallery and design controls for report card layouts.</figcaption>
</figure>

<h2 id="understanding">Understanding the page</h2>
<p>The six tabs separate design, assessment content, custom fields, assignment and data entry:</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Tab</th><th>What it holds</th></tr></thead>
  <tbody>
    <tr><td><strong>Templates</strong></td><td>The gallery of built-in and custom templates.</td></tr>
    <tr><td><strong>Designer</strong></td><td>Draft and published versions of the selected template.</td></tr>
    <tr><td><strong>Assessments</strong></td><td>Trait categories, traits and rating scales.</td></tr>
    <tr><td><strong>Custom sections</strong></td><td>Reusable sections with their own fields and scope.</td></tr>
    <tr><td><strong>Assignments</strong></td><td>Which template applies to the school, a branch, a class or a section.</td></tr>
    <tr><td><strong>Student data</strong></td><td>Per-trait ratings, remarks and student-specific custom fields.</td></tr>
  </tbody>
</table>
</div>

<h3 id="templates">Templates gallery</h3>
<p>Each template card shows its name, description, an <strong>Active</strong> badge where applicable, its version and whether it is <strong>Built in</strong> or <strong>Custom</strong>. Actions are <strong>Preview</strong>, <strong>Design</strong>, <strong>Duplicate</strong>, <strong>Rename</strong> (custom templates only) and <strong>Activate</strong> / <strong>Deactivate</strong>.</p>
<ul>
  <li><strong>Use Modern</strong> duplicates the <code>MODERN</code> built-in template as a starting point.</li>
  <li><strong>Create my own</strong> starts from a blank template.</li>
</ul>

<h3 id="designer">Designer and versions</h3>
<p>The designer shows the draft version number next to the active version number. <strong>Save draft</strong> is available only while the design is dirty. <strong>Publish version</strong> creates a new immutable version, <strong>Preview</strong> renders the current design without publishing it, and the version list marks the published version with a <strong>PUBLISHED</strong> badge.</p>
<div class="callout">
  <p class="callout-title">Published versions are immutable</p>
  <p>Finalised report cards keep the version they were issued with. A later design change is a new version, not a rewrite of one already in use.</p>
</div>

<h3 id="appearance">Appearance settings</h3>
<p>Appearance covers page size (<code>A4</code> / <code>LETTER</code>), orientation and margins, a layout preset and section spacing, font (<code>INTER</code> / <code>BRICOLAGE</code> / <code>SERIF</code>) and font size, header (<code>BANNER</code> / <code>MINIMAL</code> / <code>CENTERED</code>), footer (<code>SIMPLE</code> / <code>DETAILED</code> / <code>NONE</code>), table style (<code>PLAIN</code> / <code>STRIPED</code> / <code>BORDERED</code>), borders (<code>NONE</code> / <code>LIGHT</code> / <code>STRONG</code>) and signatures (<code>TWO_COLUMN</code> / <code>THREE_COLUMN</code> / <code>STACKED</code>). Primary, secondary and accent colours are set here too.</p>

<h3 id="sections">Sections and fields</h3>
<p>Seventeen sections can be toggled and reordered, each with an optional custom heading:</p>
<ul>
  <li>school identity, session/term, student profile, academic results, academic summary, grading legend, attendance;</li>
  <li>affective assessment, psychomotor assessment, teacher remarks, principal remarks, signatures, stamp;</li>
  <li>next term, custom sections, footer, watermark.</li>
</ul>
<p>Disabled sections are hidden from the card and from the PDF. Within the enabled sections you choose the student fields (name, admission number, photo, class, section, gender, date of birth, age, session, term), the summary fields (total, average, percentage, position, class size, subject count, GPA) and the result columns (assessment, total, grade, grade remark, teacher name). Watermark text, next-term text and footer text are configurable.</p>

<h3 id="assessments">Assessments</h3>
<p>Trait categories are marked <strong>Affective</strong>, <strong>Psychomotor</strong> or <strong>Custom</strong>. Traits are entered one per line and rating scales use <code>value = description</code> lines. Saving under a name that already exists creates a new version rather than overwriting the earlier one.</p>

<h3 id="custom-sections">Custom sections</h3>
<p>A custom section has a name, a heading and a scope: <strong>Student-specific</strong>, <strong>Term-specific</strong> or <strong>Template static</strong>. Fields are declared as <code>key | label | type | required</code>. Supported types are <code>SHORT_TEXT</code>, <code>LONG_TEXT</code>, <code>NUMBER</code>, <code>RATING</code>, <code>SELECT</code>, <code>DATE</code>, <code>CHECKBOX</code>, <code>TABLE</code> and <code>RICH_TEXT</code>. A <code>RATING</code> field binds to the first available scale. Static values attach to a template version, term values to a term, and student values are entered on the Student data tab.</p>

<h3 id="assignments">Assignments</h3>
<p>Assignment scope is <strong>Entire school</strong>, <strong>Branch</strong>, <strong>Class</strong> or <strong>Class section</strong>. The most specific match wins: class section, then class, then branch, then the school default. <em>A school-wide default is used until you assign templates.</em> Removing an assignment needs <code>REPORT_CARD_TEMPLATE_ASSIGN</code>.</p>

<h3 id="student-data">Student data</h3>
<p>This tab selects a session, term and student, then shows one <strong>Rating</strong> and <strong>Remark</strong> per trait alongside the student's custom fields. <strong>Save student information</strong> stores them. Required markers are shown, but they are not enforced in the browser.</p>

<h2 id="using">Using the designer</h2>
<ol class="steps">
  <li><strong>Start from a template.</strong><p>Use <strong>Use Modern</strong> to duplicate <code>MODERN</code>, or <strong>Create my own</strong> for a blank design.</p></li>
  <li><strong>Set appearance and sections.</strong><p>Enable the sections and fields the report needs, then set headings, colours and signature layout.</p></li>
  <li><strong>Save a draft.</strong><p>The button becomes available once the design has changed.</p></li>
  <li><strong>Configure assessments and custom sections.</strong><p>Enter traits, scales and custom fields before entering any student data.</p></li>
  <li><strong>Preview the design.</strong><p>Check the layout before publishing; the preview shows sample data only.</p></li>
  <li><strong>Publish a version.</strong><p>Publishing fixes the design. Further changes produce a new version.</p></li>
  <li><strong>Assign the template.</strong><p>Choose the scope at which it should be used; the school default applies until you do.</p></li>
  <li><strong>Enter student data.</strong><p>Add ratings, remarks and student-specific values on the Student data tab.</p></li>
</ol>

<h3 id="preview">Preview and the printed PDF</h3>
<p><strong>Preview</strong> builds a PDF in the browser from clearly labelled <em>SAMPLE STUDENT</em> data. It is not a published report card. The designer preview uses a registry of eleven distinct renderers selected by built-in template key, with <code>LEGACY</code> as the fallback for unknown keys. The downloaded and printed PDF uses the configurable document renderer with the saved configuration instead. Both honour colours, sections, fields, signatures and the stamp.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Built-in key</th><th>Built-in name</th></tr></thead>
  <tbody>
    <tr><td><code>LEGACY</code></td><td>School OS Classic (migrated)</td></tr>
    <tr><td><code>MODERN</code></td><td>School OS Modern</td></tr>
    <tr><td><code>CLASSIC_NIGERIAN</code></td><td>Classic Nigerian School Report</td></tr>
    <tr><td><code>NURSERY_EARLY_YEARS</code></td><td>Nursery &amp; Early Years Development</td></tr>
    <tr><td><code>PRIMARY_HOLISTIC</code></td><td>Primary School Holistic Report</td></tr>
    <tr><td><code>SECONDARY_ACADEMIC</code></td><td>Secondary School Academic Report</td></tr>
    <tr><td><code>EDITORIAL_ACADEMIC</code></td><td>Editorial Academic</td></tr>
    <tr><td><code>NIGERIAN_CLASSIC</code></td><td>Nigerian Classic</td></tr>
    <tr><td><code>EARLY_YEARS_LEARNING_STORY</code></td><td>Early Years Learning Story</td></tr>
    <tr><td><code>MINIMAL_EXECUTIVE</code></td><td>Minimal Executive</td></tr>
    <tr><td><code>PERFORMANCE_DASHBOARD</code></td><td>Performance Dashboard</td></tr>
  </tbody>
</table>
</div>
<p>The eleven-renderer registry applies to the in-page preview. Do not assume each of these named renderers is also used for the downloaded or printed PDF; that path uses the configured document renderer.</p>

<h2 id="fields">Fields and statuses</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Status or value</th><th>Meaning</th></tr></thead>
  <tbody>
    <tr><td><strong>Active</strong></td><td>The chosen template at its scope; shown as a badge in the gallery.</td></tr>
    <tr><td><strong>Draft</strong></td><td>Unpublished edits, saved while the design is dirty.</td></tr>
    <tr><td><strong>PUBLISHED</strong></td><td>An immutable version in the version list.</td></tr>
    <tr><td><strong>Built in</strong> / <strong>Custom</strong></td><td>Template origin; only custom templates can be renamed.</td></tr>
    <tr><td><em>Read-only access</em></td><td>A viewer with only <code>VIEW</code> may preview but not change the design.</td></tr>
    <tr><td><em>No data-entry access</em></td><td>The Student data tab is visible without <code>CUSTOM_DATA_ENTRY</code>.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Publishing is not assigning: a published version still needs an assignment before it is selected for a class.</li>
  <li>The most specific assignment wins, so a class-section assignment overrides the school default.</li>
  <li>Preview data is a labelled sample; it is not evidence that a student's real card has been issued.</li>
  <li>Required markers on student custom fields are display-only in the browser.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-report-cards">Report cards</a> &middot; <a href="#/module-fees">Fees</a> &middot; <a href="#/module-bills">Bills</a> &middot; <a href="#/module-settings">Organization settings</a> &middot; <a href="#/permissions">Permissions</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-student-id-cards',
    title: 'Student ID cards',
    group: 'modules',
    order: 42,
    summary: 'Manage student photos and ID cards: design the card, issue, replace, revoke and print it, and understand what the QR code proves.',
    evidence: 'Verified in student-id-card-tools.tsx, student-id-card-settings.tsx, student-id-cards.ts and V65/V67/V68',
    body: `
<p class="lead">A student ID card is an identity document for the school day. It is issued from the student's own record, carries a versioned QR token, and is scanned at the Gate for arrivals and departures. The QR identifies the student; it is not an authorisation to release a child.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>People</strong></td><td>Student record &rarr; <strong>Profile</strong> tab &rarr; <strong>Student photo &amp; ID card</strong></td><td><code>/{schoolSlug}/students/{studentId}</code></td></tr>
    <tr><td><strong>Administration</strong></td><td>Organization settings &rarr; Names &amp; documents &rarr; <strong>Student ID card design</strong></td><td><code>/{schoolSlug}/admin/organization</code></td></tr>
  </tbody>
</table>
</div>
<p>There is no standalone navigation item for ID cards. Both locations are sections of screens that already exist.</p>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>View card status and assets on the student record</td><td><code>STUDENT_VIEW</code></td></tr>
    <tr><td>Issue, view or revoke a card</td><td><code>STUDENT_UPDATE</code></td></tr>
    <tr><td>Upload a photo</td><td><code>ASSET_UPLOAD</code> and <code>STUDENT_UPDATE</code></td></tr>
    <tr><td>Remove a photo</td><td><code>STUDENT_UPDATE</code></td></tr>
    <tr><td>View the card design settings</td><td><code>SCHOOL_SETTINGS_VIEW</code></td></tr>
    <tr><td>Change the card design settings</td><td><code>SCHOOL_SETTINGS_UPDATE</code></td></tr>
    <tr><td>Scan a card at the Gate</td><td><code>GATE_ARRIVAL_RECORD</code> or <code>GATE_DEPARTURE_RECORD</code></td></tr>
  </tbody>
</table>
</div>
<p>Viewing card status and assets needs only <code>STUDENT_VIEW</code>; viewing the card itself, issuing and revoking need <code>STUDENT_UPDATE</code>. A user who can see the student record may therefore still be unable to produce a card.</p>

<h2 id="understanding">Understanding the page</h2>
<p>Card actions live in the <strong>Student photo &amp; ID card</strong> card on a student's <strong>Profile</strong> tab. The whole-school appearance is set in <strong>Organization settings &rarr; Names &amp; documents</strong> under <strong>Student ID card design</strong>.</p>

<figure>
  <img class="diagram" src="assets/screenshots/student-id-card-settings.png" alt="Organization settings Names and documents tab showing student ID card design and report card signatory controls">
  <figcaption>Organization Names &amp; documents settings showing student ID card design and report-card signatory controls.</figcaption>
</figure>

<h3 id="tools">Card tools</h3>
<p>The tools are <strong>Upload photo</strong>, <strong>Remove photo</strong>, <strong>Issue ID card</strong>, <strong>Replace card vN</strong> while a card is active, <strong>View/reprint current card</strong> and <strong>Revoke card</strong>. Photos accept JPG, PNG and WebP only. Only <strong>ACTIVE</strong>, non-archived students can hold a card.</p>

<figure>
  <img class="diagram" src="assets/screenshots/student-id-card-tools.png" alt="Student detail profile showing student photo and ID card management tools">
  <figcaption>Student detail profile with photo and ID card management tools.</figcaption>
</figure>

<h3 id="eligibility">Eligibility</h3>
<p>A card is available only while the student record is <strong>ACTIVE</strong> and not archived. The Gate rejects an inactive or archived student even when the token has not been revoked.</p>
<p>Issuing does not leave the earlier QR valid: it revokes the previous token and raises the version. Replacement invalidates the old card at the Gate in the same way.</p>

<h2 id="operations">Issuing, replacing and printing</h2>
<ol class="steps">
  <li><strong>Add a photo (optional).</strong><p>Upload accepts JPG, PNG or WebP and needs <code>ASSET_UPLOAD</code> as well as <code>STUDENT_UPDATE</code>; removal needs <code>STUDENT_UPDATE</code>.</p></li>
  <li><strong>Issue the card.</strong><p>Issuing revokes the previous QR and increments the version number. Printing uses a pop-up, so pop-ups must be allowed for the site.</p></li>
  <li><strong>Replace when needed.</strong><p><strong>Replace card vN</strong> appears while a card is active. Replacement invalidates the old card at the Gate.</p></li>
  <li><strong>View or reprint.</strong><p><strong>View/reprint current card</strong> shows the current version. A legacy card without a reprint token must be replaced once before it can be reprinted.</p></li>
  <li><strong>Revoke the card.</strong><p><strong>Revoke card</strong> disables the QR; the card can no longer be scanned.</p></li>
</ol>

<h3 id="print">What is printed</h3>
<p>Front and back are printed together on one letter-size sheet. The front carries the school logo and name, the student name and admission number, an optional class section and branch, the version, and the photo or initials. The back carries a <code>SCHOOL-OS-ID:&lt;token&gt;</code> QR, return instructions, the school address, phone and email, the class-teacher and head-teacher signatories, signature images or a cursive fallback, and the school stamp.</p>
<div class="callout">
  <p class="callout-title">The QR identifies the student, not a pickup authorisation</p>
  <p>The ID card QR identifies the student only; it never replaces a verified pickup authorization. It is scanned at the Gate with <code>POST /gate/student-cards/scan</code> for arrivals and departures. Revoked or replaced tokens and inactive or archived students are rejected.</p>
</div>

<h2 id="design">Design settings</h2>
<p>Design settings are whole-school, not per student. Viewing them needs <code>SCHOOL_SETTINGS_VIEW</code>; changing them needs <code>SCHOOL_SETTINGS_UPDATE</code>.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Setting</th><th>Values and defaults</th></tr></thead>
  <tbody>
    <tr><td><strong>Layout</strong></td><td><code>CLASSIC</code> (default) or <code>COMPACT</code>.</td></tr>
    <tr><td><strong>Primary colour</strong></td><td>6-digit hex; default <code>#164E63</code>.</td></tr>
    <tr><td><strong>Accent colour</strong></td><td>6-digit hex; default <code>#38BDF8</code>.</td></tr>
    <tr><td><strong>Show branch</strong></td><td>On by default.</td></tr>
    <tr><td><strong>Show class section</strong></td><td>On by default.</td></tr>
    <tr><td><strong>Back-of-card instructions</strong></td><td>Maximum 180 characters; default <em>If found, please return this card to the school office.</em></td></tr>
  </tbody>
</table>
</div>
<p>Changes apply to newly issued and reprinted cards.</p>

<h2 id="audit">Auditing</h2>
<p>Issuing, viewing and revoking a card are audited. The Gate scan is used for arrivals and departures, and rejects revoked or replaced tokens as well as inactive or archived students.</p>

<h2 id="fields">Fields and statuses</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>State or token</th><th>Meaning</th></tr></thead>
  <tbody>
    <tr><td><strong>ACTIVE</strong>, non-archived student</td><td>Eligible to hold a card.</td></tr>
    <tr><td><code>vN</code></td><td>The current card version; issuing increments it.</td></tr>
    <tr><td><code>SCHOOL-OS-ID:&lt;token&gt;</code></td><td>The QR payload that identifies the student at the Gate.</td></tr>
    <tr><td>Revoked token</td><td>QR disabled; the card is rejected at the Gate.</td></tr>
    <tr><td>Replaced token</td><td>Invalidated by a later issue or replacement.</td></tr>
    <tr><td>Legacy card without a reprint token</td><td>Must be replaced once before reprinting.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>A photo upload needs two permissions, <code>ASSET_UPLOAD</code> and <code>STUDENT_UPDATE</code>; either alone is not enough.</li>
  <li>Replacing or revoking a card affects the Gate immediately: the old token no longer records an arrival or departure.</li>
  <li>A card QR is not a pickup authorisation; releasing a child still needs a verified check.</li>
  <li>Printing relies on pop-ups being allowed for the site.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-students">Students</a> &middot; <a href="#/module-gate">Gate</a> &middot; <a href="#/module-child-safety">Child safety</a> &middot; <a href="#/module-settings">Organization settings</a> &middot; <a href="#/module-access">Users, roles &amp; branches</a></li>
</ul>
`
  });


  DOCS.add({
    slug: 'module-recruitment-vacancies',
    title: 'Recruitment: Vacancies',
    group: 'modules',
    order: 46,
    summary: 'Create, publish and manage job vacancies for your school.',
    evidence: 'Verified in recruitment-vacancies-page.tsx and navigation rules',
    body: `
<p class="lead">The Vacancies page lets authorised staff create job openings, manage their status, and keep listings up to date for candidates.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Recruitment</strong></td><td>Vacancies</td><td><code>/{schoolSlug}/careers/recruitment/vacancies</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access</h2>
<p>Requires <code>CAREER_VACANCY_VIEW</code> to view. Vacancy management actions (create, edit, publish, close, archive as allowed) require <code>CAREER_VACANCY_MANAGE</code>.</p>

<figure>
  <img class="diagram" src="assets/screenshots/recruitment-vacancies.png" alt="Recruitment vacancies page showing job openings and actions">
  <figcaption><strong>Recruitment: Vacancies.</strong> Job openings list with management actions (permissions permitting).</figcaption>
</figure>
`
  });

  DOCS.add({
    slug: 'module-recruitment-applications',
    title: 'Recruitment: Applications',
    group: 'modules',
    order: 47,
    summary: 'Review candidate applications and move them through the hiring workflow.',
    evidence: 'Verified in recruitment-applications-page.tsx and navigation rules',
    body: `
<p class="lead">Applications shows candidates who applied to vacancies, with tools to review details and update status according to permissions.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Recruitment</strong></td><td>Applications</td><td><code>/{schoolSlug}/careers/recruitment/applications</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access</h2>
<p>Requires <code>CAREER_APPLICATION_VIEW</code> to view. Status updates, notes, and review actions require <code>CAREER_APPLICATION_MANAGE</code>.</p>

<figure>
  <img class="diagram" src="assets/screenshots/recruitment-applications.png" alt="Recruitment applications page showing candidate applications">
  <figcaption><strong>Recruitment: Applications.</strong> Candidate applications review screen.</figcaption>
</figure>
`
  });

  DOCS.add({
    slug: 'module-recruitment-interviews',
    title: 'Recruitment: Interviews',
    group: 'modules',
    order: 48,
    summary: 'View and coordinate interviews scheduled as part of recruitment.',
    evidence: 'Verified in recruitment-interviews-page.tsx and navigation rules',
    body: `
<p class="lead">The Interviews page provides a calendar or list view of interviews so staff can track scheduling and outcomes.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Recruitment</strong></td><td>Interviews</td><td><code>/{schoolSlug}/careers/recruitment/interviews</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access</h2>
<p>View access may be granted via <code>CAREER_INTERVIEW_VIEW</code>, <code>CAREER_INTERVIEW_ASSIGNED_VIEW</code>, or <code>CAREER_INTERVIEW_MANAGE</code> depending on role. Scheduling, inviting, rescheduling, cancelling, and completing interviews require <code>CAREER_INTERVIEW_MANAGE</code>.</p>

<figure>
  <img class="diagram" src="assets/screenshots/recruitment-interviews.png" alt="Recruitment interviews page showing scheduled interviews">
  <figcaption><strong>Recruitment: Interviews.</strong> Interview scheduling and tracking view.</figcaption>
</figure>
`
  });

  DOCS.add({
    slug: 'module-recruitment-evaluation-templates',
    title: 'Recruitment: Evaluation templates',
    group: 'modules',
    order: 49,
    summary: 'Create and manage evaluation templates and versions used in interviews.',
    evidence: 'Verified in recruitment-evaluation-templates-page.tsx and navigation rules',
    body: `
<p class="lead">Evaluation templates define structured criteria for interview evaluations; versions allow controlled updates over time.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Recruitment</strong></td><td>Evaluation templates</td><td><code>/{schoolSlug}/careers/recruitment/evaluation-templates</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access</h2>
<p>Requires <code>CAREER_EVALUATION_TEMPLATE_MANAGE</code>.</p>

<figure>
  <img class="diagram" src="assets/screenshots/recruitment-evaluation-templates.png" alt="Recruitment evaluation templates page">
  <figcaption><strong>Recruitment: Evaluation templates.</strong> Templates used for structured interview evaluations.</figcaption>
</figure>
`
  });

  DOCS.add({
    slug: 'module-recruitment-onboarding',
    title: 'Recruitment: Onboarding',
    group: 'modules',
    order: 50,
    summary: 'Track onboarding handoffs created from accepted offers.',
    evidence: 'Verified in recruitment-onboarding-page.tsx and navigation rules',
    body: `
<p class="lead">Onboarding tracks the handoff process for candidates who have accepted offers, helping HR and administrators coordinate next steps.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Recruitment</strong></td><td>Onboarding</td><td><code>/{schoolSlug}/careers/recruitment/onboarding</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access</h2>
<p>Requires any of <code>CAREER_ONBOARDING_VIEW</code>, <code>CAREER_ONBOARDING_MANAGE</code>, or <code>CAREER_ONBOARDING_APPROVE</code> depending on the action.</p>

<figure>
  <img class="diagram" src="assets/screenshots/recruitment-onboarding.png" alt="Recruitment onboarding page showing onboarding handoffs">
  <figcaption><strong>Recruitment: Onboarding.</strong> Onboarding handoffs for accepted offers.</figcaption>
</figure>
`
  });

  DOCS.add({
    slug: 'module-recruitment-onboarding-templates',
    title: 'Recruitment: Onboarding templates',
    group: 'modules',
    order: 51,
    summary: 'Manage onboarding templates and versions used to standardize onboarding steps.',
    evidence: 'Verified in recruitment-onboarding-templates-page.tsx and navigation rules',
    body: `
<p class="lead">Onboarding templates define reusable checklists or steps for new hires; versions allow controlled updates.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Recruitment</strong></td><td>Onboarding templates</td><td><code>/{schoolSlug}/careers/recruitment/onboarding-templates</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access</h2>
<p>Management typically requires <code>CAREER_ONBOARDING_TEMPLATE_MANAGE</code>; viewing may also be allowed with onboarding view/manage/approve permissions depending on screen rules.</p>

<figure>
  <img class="diagram" src="assets/screenshots/recruitment-onboarding-templates.png" alt="Recruitment onboarding templates page">
  <figcaption><strong>Recruitment: Onboarding templates.</strong> Reusable onboarding templates and versions.</figcaption>
</figure>
`
  });

})();
