/* Module guides B: timetables, assessments, calendar, my schedule, attendance, grading, report cards. */
(function () {
  'use strict';

  DOCS.add({
    slug: 'module-timetables',
    title: 'Timetables, periods and venues',
    group: 'modules',
    order: 9,
    summary: 'Build weekly lessons in a draft version, publish a fixed version, and control the periods and rooms every class shares.',
    evidence: 'Verified in timetables-page.tsx, timetable-detail-page.tsx, timetable-periods-page.tsx, venues-page.tsx and schedule-public-settings-page.tsx',
    body: `
<p class="lead">Timetabling has three layers: shared periods, shared rooms, and a timetable per branch, session and term. Lessons are edited in a draft and published as a fixed version, so staff never see a half-finished grid.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Academics</strong></td><td>Timetables</td><td><code>/{schoolSlug}/academics/timetables</code></td></tr>
    <tr><td><strong>Academics</strong></td><td>Timetable detail</td><td><code>/{schoolSlug}/academics/timetables/{timetableId}</code></td></tr>
    <tr><td><strong>Academics</strong></td><td>Timetable periods</td><td><code>/{schoolSlug}/academics/timetable-periods</code></td></tr>
    <tr><td><strong>Academics</strong></td><td>Rooms &amp; venues</td><td><code>/{schoolSlug}/academics/venues</code></td></tr>
    <tr><td><strong>Academics</strong></td><td>Public schedule access</td><td><code>/{schoolSlug}/academics/schedule-public-settings</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>See the Timetables menu</td><td><code>TIMETABLE_VIEW_ALL</code>, <code>TIMETABLE_CREATE</code>, <code>TIMETABLE_UPDATE</code> or <code>TIMETABLE_PUBLISH</code></td></tr>
    <tr><td>Create or edit lessons</td><td><code>TIMETABLE_CREATE</code> / <code>TIMETABLE_UPDATE</code></td></tr>
    <tr><td>Publish a version</td><td><code>TIMETABLE_PUBLISH</code></td></tr>
    <tr><td>Manage periods</td><td><code>TIMETABLE_MANAGE_PERIODS</code></td></tr>
    <tr><td>Manage rooms</td><td><code>TIMETABLE_MANAGE_ROOMS</code></td></tr>
    <tr><td>Change public access</td><td><code>TIMETABLE_MANAGE_PUBLIC_ACCESS</code></td></tr>
    <tr><td>See your own timetable</td><td><code>TIMETABLE_VIEW</code> via <a href="#/module-my-schedule">My schedule</a></td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>A session and term.</li>
  <li>Class sections, subjects and subject teachers assigned in <a href="#/module-classes">Classes &amp; sections</a>.</li>
  <li>Periods defined for the branch, and rooms if lessons use specific rooms.</li>
</ul>

<h2 id="understanding">Understanding the pages</h2>
<ul>
  <li><strong>Timetables</strong> lists one timetable per branch, session and term, with its current published state. <strong>New timetable</strong> starts a draft.</li>
  <li><strong>Timetable detail</strong> shows the grid. Lessons are added to the open draft; a published version is never edited.</li>
  <li><strong>Timetable periods</strong> defines the school day. Periods are shared by every section in the branch, and break periods are not offered when scheduling lessons. A lesson can span two consecutive periods.</li>
  <li><strong>Rooms &amp; venues</strong> defines classrooms, laboratories and halls shared by timetables and assessment sessions. Inactive rooms cannot be scheduled.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/timetables-published.png" alt="Timetable detail showing the published version, weekly grid, version history and draft/published states">
  <figcaption><strong>Published timetable.</strong> Timetable detail with the published version, weekly grid, version history and draft/published states.</figcaption>
</figure>

<h2 id="operations">Operations</h2>
<h3 id="setup-periods">Set up periods and rooms</h3>
<ol class="steps">
  <li><strong>Open Timetable periods and choose New period.</strong><p>Give it a name, start and end time, and mark breaks as breaks.</p></li>
  <li><strong>Create every teaching period.</strong><p>Do this before building a grid; lessons cannot be placed in a period that does not exist.</p></li>
  <li><strong>Open Rooms &amp; venues and add each room.</strong><p>Name it recognisably, such as Chemistry Lab. Deactivate rooms that are out of use instead of deleting history.</p></li>
</ol>

<h3 id="create-timetable">Create a timetable</h3>
<ol class="steps">
  <li><strong>Choose New timetable.</strong><p>One timetable per branch, session and term.</p></li>
  <li><strong>Open the timetable.</strong><p>If there is no version yet, create a draft version.</p></li>
  <li><strong>Add lessons.</strong><p>For each lesson choose the class section, subject, teacher, period and room. The application prevents obvious clashes, but review the whole grid before publishing.</p></li>
  <li><strong>Review the draft.</strong><p>Check double periods, break periods and rooms that are used twice at the same time.</p></li>
  <li><strong>Publish.</strong><p>The version is validated, then becomes the timetable everyone sees. It can no longer be edited. Earlier published versions remain as history.</p></li>
</ol>

<h3 id="change">Change a published timetable</h3>
<p>Create a new draft version, make the changes, and publish again. Editing the old version is deliberately impossible; this is what keeps a printed timetable and a parent's view consistent with what actually happened.</p>

<h3 id="public">Public schedule access</h3>
<p>The public timetable is off by default. When enabled, only the latest published version is shown. You can independently choose whether teacher names and room names appear and whether search engines may index the page. The public address is <code>/{schoolSlug}/public/timetable</code> and needs no sign-in. Manage this from <a href="#/module-public-schedule-access">Public schedule access</a>, where assessment and form public access are controlled separately.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Period name and times</td><td>Yes</td><td>Shared across the branch. Break periods are excluded from scheduling.</td></tr>
    <tr><td>Room name</td><td>Yes</td><td>Deactivation hides a room from new lessons without erasing history.</td></tr>
    <tr><td>Class section</td><td>Yes</td><td>Must belong to the timetable's session.</td></tr>
    <tr><td>Subject</td><td>Yes</td><td>Should be assigned to the section's curriculum.</td></tr>
    <tr><td>Teacher</td><td>Optional</td><td>Needed for My schedule to show the lesson to that teacher.</td></tr>
    <tr><td>Day and period</td><td>Yes</td><td>A lesson may span two consecutive periods.</td></tr>
    <tr><td>Room</td><td>Optional</td><td>Must be active and not double-booked.</td></tr>
  </tbody>
</table>
</div>

<h2 id="states">States and side effects</h2>
<ul>
  <li><strong>No version yet</strong> &mdash; create a draft before adding lessons.</li>
  <li><strong>Draft</strong> &mdash; editable, invisible to families.</li>
  <li><strong>Published</strong> &mdash; fixed, visible to staff and to the public if enabled.</li>
  <li>Publishing changes what <a href="#/module-my-schedule">My schedule</a> and <a href="#/module-children">My children</a> show immediately.</li>
  <li>Timetable changes are recorded in audit history.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-my-schedule">My schedule</a> &middot; <a href="#/module-assessments">Assessments</a> &middot; <a href="#/module-classes">Classes &amp; sections</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-assessments',
    title: 'Assessments & examinations',
    group: 'modules',
    order: 10,
    summary: 'Plan quizzes, tests and examinations with sessions, candidates and invigilators, then publish a fixed schedule.',
    evidence: 'Verified in assessments-page.tsx, assessment-detail-page.tsx, assessment-calendar-page.tsx and schedule-public-settings-page.tsx',
    body: `
<p class="lead">Assessments here are scheduled events, not score components. Use this module to plan when and where examinations happen; use <a href="#/module-grading">Scores &amp; grading</a> for the weights and marks that produce results.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Academics</strong></td><td>Assessments</td><td><code>/{schoolSlug}/academics/assessments</code></td></tr>
    <tr><td><strong>Academics</strong></td><td>Assessment detail</td><td><code>/{schoolSlug}/academics/assessments/{assessmentId}</code></td></tr>
    <tr><td><strong>Academics</strong></td><td>Assessment calendar</td><td><code>/{schoolSlug}/academics/assessment-calendar</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>See the menu and assessments</td><td><code>ASSESSMENT_VIEW</code> or <code>ASSESSMENT_VIEW_ALL</code></td></tr>
    <tr><td>Create or edit an assessment</td><td><code>ASSESSMENT_CREATE</code> / <code>ASSESSMENT_UPDATE</code></td></tr>
    <tr><td>Publish a version</td><td><code>ASSESSMENT_PUBLISH</code></td></tr>
    <tr><td>Manage candidates</td><td><code>ASSESSMENT_MANAGE_CANDIDATES</code></td></tr>
    <tr><td>Manage invigilators</td><td><code>ASSESSMENT_MANAGE_INVIGILATORS</code></td></tr>
    <tr><td>Manage venues</td><td><code>ASSESSMENT_MANAGE_VENUES</code></td></tr>
    <tr><td>Public access settings</td><td><code>ASSESSMENT_MANAGE_PUBLIC_ACCESS</code></td></tr>
    <tr><td>See your own assessment schedule</td><td><code>ASSESSMENT_SCHEDULE_VIEW</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>A session and term, class sections and students.</li>
  <li>Venues if sessions are held in specific rooms.</li>
  <li>Staff records for invigilators.</li>
  <li>At least one published timetable is not required, but periods and rooms should be defined so clashes are visible.</li>
</ul>

<h2 id="understanding">Understanding the pages</h2>
<ul>
  <li><strong>Assessments</strong> lists every assessment with its version state and filters.</li>
  <li><strong>Assessment detail</strong> holds the draft schedule. Sessions are added to the first draft version; classes can supply candidates in bulk, and individuals can be added.</li>
  <li><strong>Candidates</strong> come from class sections or from individual additions. Removing a candidate keeps the history in the version.</li>
  <li><strong>Invigilators</strong> are staff, and one person can be marked chief invigilator. Staff can hold more than one invigilation.</li>
  <li><strong>Assessment calendar</strong> shows every scheduled session on its date across the branch, in month or list view.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/assessments-detail.png" alt="Published assessment detail with its session, candidate count, invigilator and version history">
  <figcaption><strong>Assessment detail.</strong> Published assessment detail with its session, candidate count, invigilator and version history.</figcaption>
</figure>

<h2 id="operations">Operations</h2>
<h3 id="create">Create an assessment</h3>
<ol class="steps">
  <li><strong>Choose New assessment.</strong><p>Give it a name that identifies the event, such as First term examinations.</p></li>
  <li><strong>Set the term and scope.</strong><p>Assessments belong to the session and term context shown on the page.</p></li>
  <li><strong>Open the assessment.</strong><p>Add sessions to the draft version: subject, date, start and end time, venue and classes.</p></li>
  <li><strong>Add candidates.</strong><p>Derive them from the session's class sections, then add or remove individuals as needed.</p></li>
  <li><strong>Assign invigilators.</strong><p>At least one person is needed before an examination session can be published. Mark the chief invigilator where applicable.</p></li>
  <li><strong>Publish.</strong><p>The version is validated first. Once published it becomes the schedule everyone sees and cannot be edited. Earlier published versions remain as history.</p></li>
</ol>

<h3 id="change">Change a published assessment</h3>
<p>Create a new draft version and publish again. Published versions are never altered; this protects candidates, rooms and invigilators from silent changes.</p>

<h3 id="public">Public assessment schedule</h3>
<p>Public access is off by default and controlled independently of the timetable. When enabled, only published sessions are shown. Candidate names are never included. You can choose whether invigilator names and venues appear and whether search engines may index the page. The public address is <code>/{schoolSlug}/public/assessments</code>. Manage this from <a href="#/module-public-schedule-access">Public schedule access</a>.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Assessment name</td><td>Yes</td><td>Appears in lists, calendars and the public schedule.</td></tr>
    <tr><td>Session subject</td><td>Yes</td><td>The subject examined in that session.</td></tr>
    <tr><td>Date and time</td><td>Yes</td><td>Start must precede end and fit the school day sensibly.</td></tr>
    <tr><td>Venue</td><td>Recommended</td><td>Rooms must be active.</td></tr>
    <tr><td>Class sections</td><td>Recommended</td><td>Used to derive candidates in bulk.</td></tr>
    <tr><td>Invigilators</td><td>Yes to publish</td><td>At least one; one may be chief.</td></tr>
  </tbody>
</table>
</div>

<h2 id="states">States and side effects</h2>
<ul>
  <li><strong>Draft</strong> &mdash; editable, not visible to families or the public.</li>
  <li><strong>Published</strong> &mdash; fixed, visible in My schedule, My children and the public schedule if enabled.</li>
  <li>Assessments with a published version cannot be deleted; they are kept for history.</li>
  <li>Removing a session or candidate from a draft does not change a published version.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-grading">Scores &amp; grading</a> &middot; <a href="#/module-timetables">Timetables</a> &middot; <a href="#/module-my-schedule">My schedule</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-calendar',
    title: 'Calendar',
    group: 'modules',
    order: 11,
    summary: 'School events, holidays and closures, shown to everyone in the branch alongside academic dates.',
    evidence: 'Verified in calendar-page.tsx',
    body: `
<p class="lead">The calendar records events that shape the school day: holidays, breaks, examination weeks and closures. It is separate from the academic session dates and from the timetable.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Academics</strong></td><td>Calendar</td><td><code>/{schoolSlug}/calendar</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>Viewing requires <code>CALENDAR_VIEW</code>. Creating, editing and deleting require <code>CALENDAR_CREATE</code>, <code>CALENDAR_UPDATE</code> and <code>CALENDAR_DELETE</code>.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>None beyond a signed-in account and the calendar permission.</li>
  <li>Branch scoping requires at least one branch.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Upcoming and past</strong> events are grouped by month in a single scrolling list.</li>
  <li><strong>Each event</strong> shows its name, date or date range, and whether it applies to one branch only.</li>
  <li><strong>Branch scope</strong> is chosen per event in the event dialog (<strong>Applies to</strong>), not with a page-level branch selector. There is no month/list view switcher on this page.</li>
  <li><strong>School closed</strong> marks holidays and breaks so they are obvious.</li>
  <li><strong>Empty state</strong> appears when there is nothing on the calendar.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/calendar-events.png" alt="Calendar showing school events across the selected month range">
  <figcaption>Calendar showing school events in the current calendar view.</figcaption>
</figure>
</div>

<h2 id="operations">Operations</h2>
<h3 id="create">Add an event</h3>
<ol class="steps">
  <li><strong>Choose New event.</strong></li>
  <li><strong>Enter a name.</strong><p>For example Mid-term break.</p></li>
  <li><strong>Set the start and end dates.</strong><p>The end date must be on or after the start date.</p></li>
  <li><strong>Choose the scope.</strong><p>Leave <strong>Whole school</strong> unless only one branch is affected.</p></li>
  <li><strong>Mark School is closed if the school does not open.</strong><p>This makes holidays and breaks clear to everyone.</p></li>
  <li><strong>Save.</strong><p>The event appears in the appropriate month group.</p></li>
</ol>

<h3 id="edit">Edit or delete</h3>
<p>Use the event's row menu. Editing changes the visible calendar immediately. Deleting removes the event; it does not change session or term dates.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Name</td><td>Yes</td><td>Short and recognisable.</td></tr>
    <tr><td>Starts / Ends</td><td>Yes</td><td>End cannot precede start. A one-day event uses the same date twice.</td></tr>
    <tr><td>Applies to</td><td>Optional</td><td>Whole school by default; a branch can be chosen.</td></tr>
    <tr><td>School is closed</td><td>Optional</td><td>Marks closures and breaks.</td></tr>
  </tbody>
</table>
</div>

<h2 id="limits">Limits</h2>
<ul>
  <li>There is no month/list switcher and no page-level branch selector. Events are always grouped by month, and branch scope belongs to each event. The branch shown in the top bar is the working context, not the event's <strong>Applies to</strong> field.</li>
  <li>The calendar does not create attendance exceptions. A closure does not stop a register being taken; staff must still follow the school's attendance policy.</li>
  <li>It does not replace term dates. Term locking and report cards use the academic term, not the calendar.</li>
  <li>Calendar changes are recorded in audit history.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-sessions">Sessions &amp; terms</a> &middot; <a href="#/module-attendance">Attendance</a> &middot; <a href="#/module-announcements">Announcements</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-public-schedule-access',
    title: 'Public schedule access',
    group: 'modules',
    order: 11,
    summary: 'Control whether published timetables, assessment schedules, or forms can be viewed from public links, per branch.',
    evidence: 'Verified in schedule-public-settings-page.tsx and schedule-public-settings-controller routes',
    body: `
<p class="lead">Public schedule access decides what people who are not signed in can see. Timetable, assessment schedule, and form visibility are separate controls, and each is off by default.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Academics</strong></td><td>Public schedule access</td><td><code>/{schoolSlug}/academics/schedule-public-settings</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Control</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>Public regular timetable</td><td><code>TIMETABLE_MANAGE_PUBLIC_ACCESS</code></td></tr>
    <tr><td>Public assessment schedule</td><td><code>ASSESSMENT_MANAGE_PUBLIC_ACCESS</code></td></tr>
    <tr><td>Public forms</td><td><code>FORM_MANAGE_PUBLIC_ACCESS</code></td></tr>
  </tbody>
</table>
</div>
<p>Each card can be saved independently. If you do not hold a permission, that card is read-only.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>Select the correct branch in the workspace. Settings apply per branch.</li>
  <li>For timetables or assessments, publish a version first. Drafts are never shown publicly.</li>
  <li>For forms, publish/open the form you want to share and use the form's public link.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Public regular timetable</strong> shows only the latest published timetable version. You can choose whether teacher names, room names, and search-engine indexing are allowed.</li>
  <li><strong>Public assessment schedule</strong> shows only published assessment sessions. Candidate names are never included. You can choose whether invigilator names, venues, and search-engine indexing are shown.</li>
  <li><strong>Public forms</strong> allows published standalone forms that are open to be viewed and submitted from a shared link without signing in. Forms that do not allow multiple submissions still require sign-in before submitting.</li>
  <li><strong>Open public page / Copy link</strong> gives the public URL for the current branch. Public form links are copied from the Forms list.</li>
</ul>

<h2 id="operations">Operations</h2>
<ol class="steps">
  <li><strong>Open Public schedule access.</strong><p>Confirm the active branch is the one you intend to change.</p></li>
  <li><strong>Turn on only what should be public.</strong><p>Timetable, assessments, and forms are controlled separately.</p></li>
  <li><strong>Review the visibility options.</strong><p>For timetables and assessments, decide whether names/rooms/venues and search-engine indexing should be exposed.</p></li>
  <li><strong>Save the card.</strong><p>Each section has its own Save button.</p></li>
  <li><strong>Share the correct link.</strong><p>Use Open public page or Copy link for timetable/assessment schedules. For forms, copy the form's public link from <a href="#/module-forms">Forms</a>.</p></li>
</ol>

<h2 id="states">States and cautions</h2>
<ul>
  <li><strong>Off</strong> is the default. Nothing is public until enabled.</li>
  <li><strong>Publication and public visibility are separate decisions.</strong> Publishing does not make a timetable, assessment, or form public; turning public access off takes effect immediately.</li>
  <li>Public timetable/assessment pages show published content only; drafts and candidate names are not exposed.</li>
  <li>Public form availability also depends on the form being published/open and the form's own submission rules.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-timetables">Timetables</a> &middot; <a href="#/module-assessments">Assessments &amp; examinations</a> &middot; <a href="#/module-forms">Forms</a> &middot; <a href="#/module-my-schedule">My schedule</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-my-schedule',
    title: 'My schedule',
    group: 'modules',
    order: 12,
    summary: 'A personal view of your teaching timetable, the assessment sessions that concern you, and your invigilation duties.',
    evidence: 'Verified in my-schedule-page.tsx and personal-components.tsx',
    body: `
<p class="lead">My schedule collects the published schedule that belongs to you. It is the first screen a teacher should open each morning.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Teaching</strong></td><td>My schedule</td><td><code>/{schoolSlug}/my-schedule</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu appears with <code>TIMETABLE_VIEW</code> or <code>ASSESSMENT_SCHEDULE_VIEW</code>. Tabs are shown only when the matching permission is present:</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Tab</th><th>Shown when</th><th>Content</th></tr></thead>
  <tbody>
    <tr><td><strong>My timetable</strong></td><td><code>TIMETABLE_VIEW</code></td><td>Published lessons where you are the teacher.</td></tr>
    <tr><td><strong>My assessments</strong></td><td><code>ASSESSMENT_SCHEDULE_VIEW</code></td><td>Published assessment sessions that concern your classes or subjects.</td></tr>
    <tr><td><strong>Invigilation</strong></td><td><code>ASSESSMENT_SCHEDULE_VIEW</code></td><td>Sessions where you are assigned as an invigilator.</td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>A published timetable with lessons assigned to you, or a published assessment schedule with you as teacher or invigilator.</li>
  <li>Draft schedules never appear here.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Tabs</strong> separate lessons from assessments and invigilation.</li>
  <li><strong>Grouped lists</strong> organise entries by day or date so the next commitment is easy to find.</li>
  <li><strong>Empty states</strong> name what is missing, such as no lessons published for this term.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/my-schedule.png" alt="My schedule with one published lesson and the My timetable, My assessments and Invigilation tabs visible">
  <figcaption><strong>My schedule.</strong> My schedule with one published lesson and the My timetable, My assessments and Invigilation tabs visible.</figcaption>
</figure>

<h2 id="operations">How to use it</h2>
<ol class="steps">
  <li><strong>Check the branch.</strong><p>Schedules belong to the active branch. Switch branches if your day spans campuses.</p></li>
  <li><strong>Open My timetable.</strong><p>Confirm the rooms and periods for today's lessons.</p></li>
  <li><strong>Open Invigilation before examination weeks.</strong><p>Duties are easy to miss in a separate list.</p></li>
  <li><strong>Report a clash to the timetable owner.</strong><p>Schedules are published centrally; you cannot edit your own grid here.</p></li>
</ol>

<h2 id="limits">Limits</h2>
<ul>
  <li>This page is read-only.</li>
  <li>It shows only published versions. If a lesson is missing, the timetable may still be in draft or you may not be listed as its teacher.</li>
  <li>It does not show the registers you still need to mark. Use <a href="#/module-attendance">Attendance</a> for that.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-timetables">Timetables</a> &middot; <a href="#/module-assessments">Assessments</a> &middot; <a href="#/role-teaching">Teaching role guide</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-attendance',
    title: 'Attendance',
    group: 'modules',
    order: 13,
    summary: 'Take daily or subject registers, review reports, find missed registers and inspect one student\u2019s attendance.',
    evidence: 'Verified in attendance-page.tsx: four tabs, four statuses and section/date selection',
    body: `
<p class="lead">Attendance records who was present for a register. Daily registers cover the school day; subject registers cover a single lesson. Both belong to a class section and a date, inside the active branch.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Teaching</strong></td><td>Attendance</td><td><code>/{schoolSlug}/attendance</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>Open the page and see registers</td><td><code>ATTENDANCE_VIEW</code></td></tr>
    <tr><td>Save a register</td><td><code>ATTENDANCE_MARK</code></td></tr>
    <tr><td>Change a saved register</td><td><code>ATTENDANCE_UPDATE</code></td></tr>
    <tr><td>Delete an attendance record</td><td><code>ATTENDANCE_DELETE</code></td></tr>
    <tr><td>See attendance reports</td><td><code>ATTENDANCE_REPORT</code></td></tr>
    <tr><td>Export attendance</td><td><code>ATTENDANCE_EXPORT</code></td></tr>
  </tbody>
</table>
</div>
<p>Resource limits matter here. A teacher limited to two sections will see only those sections even though the permission is present.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>A class section for the current session with enrolled students.</li>
  <li>For a subject register, a subject assigned to that section.</li>
  <li>The date must fall in a term where attendance is still open for changes.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Tab</th><th>Purpose</th></tr></thead>
  <tbody>
    <tr><td><strong>Mark register</strong></td><td>Choose section, date and register type, then set each student's status and save.</td></tr>
    <tr><td><strong>Report</strong></td><td>Aggregated attendance for a section over a period.</td></tr>
    <tr><td><strong>Missed</strong></td><td>Registers that were expected but not taken, so you can catch up.</td></tr>
    <tr><td><strong>By student</strong></td><td>One student's attendance history across dates and subjects.</td></tr>
  </tbody>
</table>
</div>

<p>The four statuses are <strong>Present</strong>, <strong>Absent</strong>, <strong>Late</strong> and <strong>Excused</strong>. Excused is a recorded decision, not a synonym for absent; use it only when the school has accepted the reason.</p>

<figure>
  <img class="diagram" src="assets/screenshots/attendance-mark.png" alt="Attendance mark register for a real class section with mixed statuses and the Save register action">
  <figcaption><strong>Attendance mark register.</strong> Attendance mark register for a real class section with mixed statuses and the Save register action.</figcaption>
</figure>

<h2 id="mark">Take a register</h2>
<ol class="steps">
  <li><strong>Open Mark register.</strong></li>
  <li><strong>Choose the section.</strong><p>Only sections available to you are listed.</p></li>
  <li><strong>Choose the date.</strong><p>Use the actual teaching date, including when you are catching up.</p></li>
  <li><strong>Choose daily or subject.</strong><p>A subject register also needs the subject; only subjects assigned to the section should be offered.</p></li>
  <li><strong>Mark everyone present when the whole class was in.</strong><p>The exact button is <strong>Mark everyone present</strong>. Then change only the exceptions. The four statuses are Present, Absent, Late and Excused.</p></li>
  <li><strong>Save register.</strong><p>The exact button is <strong>Save register</strong>. A saved register becomes visible in reports and to families where the school exposes attendance; the page confirms <em>Saved for this date</em>.</p></li>
</ol>

<h2 id="correct">Correct a saved register</h2>
<p>Reopen the same section, date and register type. With <code>ATTENDANCE_UPDATE</code> you can change statuses; the change replaces the earlier record. Corrections should be rare, and the reason should be known to the school. Deletion is a separate, higher-impact permission and is normally reserved for mistakes made the same day.</p>

<h2 id="reports">Reports and missed registers</h2>
<ul>
  <li><strong>Report</strong> summarises a section over a date range. Use it to spot patterns, not to punish individual students without context.</li>
  <li><strong>Missed</strong> lists registers that should have been taken. Work through it weekly; a missing register distorts every report that follows.</li>
  <li><strong>By student</strong> shows one learner's history, which is the right view for a parent conversation.</li>
</ul>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Class section</td><td>Yes</td><td>Must be in the active branch and session.</td></tr>
    <tr><td>Date</td><td>Yes</td><td>The teaching date.</td></tr>
    <tr><td>Register type</td><td>Yes</td><td>Daily or subject.</td></tr>
    <tr><td>Subject</td><td>For subject registers</td><td>Must be assigned to the section.</td></tr>
    <tr><td>Student status</td><td>Yes per student</td><td>Present, Absent, Late or Excused.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Do not mark a register before the lesson if the school expects live attendance; late arrivals are then misrecorded.</li>
  <li>A daily register and a subject register for the same date are separate records. Filling one does not fill the other.</li>
  <li>Changing a status after a report was produced does not rewrite the report; regenerate it if the report must reflect the correction.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/workflow-attendance">Workflow: managing attendance</a></li>
  <li><a href="#/module-classes">Classes &amp; sections</a> &middot; <a href="#/module-my-schedule">My schedule</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-grading',
    title: 'Scores & grading',
    group: 'modules',
    order: 14,
    summary: 'Set assessment weights, lock the setup, enter or upload scores, and maintain the grade scale that turns totals into grades.',
    evidence: 'Verified in grading-page.tsx, scores and setup tabs, and grade-scale tab',
    body: `
<p class="lead">Grading has three parts: the grade scale, the assessment setup for each term/class/subject, and the scores themselves. Score entry only works after the assessment setup is locked.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Teaching</strong></td><td>Scores &amp; grading</td><td><code>/{schoolSlug}/grading</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu appears with any of <code>ASSESSMENT_VIEW</code>, <code>SCORE_VIEW</code> or <code>GRADE_SCALE_VIEW</code>. Each tab and action has its own permission.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>View setup and scores</td><td><code>ASSESSMENT_CONFIG_VIEW</code>, <code>SCORE_VIEW</code></td></tr>
    <tr><td>Create or change assessment setup</td><td><code>ASSESSMENT_CONFIG_MANAGE</code>, <code>ASSESSMENT_CONFIG_UPDATE</code></td></tr>
    <tr><td>Lock the setup</td><td><code>ASSESSMENT_CONFIG_LOCK</code></td></tr>
    <tr><td>Unlock the setup</td><td><code>ASSESSMENT_CONFIG_UNLOCK</code> (normally owner only)</td></tr>
    <tr><td>Enter, upload, change or delete scores</td><td><code>SCORE_CREATE</code>, <code>SCORE_UPLOAD</code>, <code>SCORE_UPDATE</code>, <code>SCORE_DELETE</code></td></tr>
    <tr><td>Submit scores</td><td><code>SCORE_SUBMIT</code></td></tr>
    <tr><td>View or manage the grade scale</td><td><code>GRADE_SCALE_VIEW</code>, <code>GRADE_SCALE_MANAGE</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>A term, class section and subject with students enrolled.</li>
  <li>Subjects assigned to the section, and a teacher where relevant.</li>
  <li>A grade scale covering 0 to 100 without gaps before report cards can be generated.</li>
</ul>

<h2 id="understanding">Understanding the tabs</h2>
<ul>
  <li><strong>Enter scores</strong> is the working grid for one group at a time. It becomes usable only when the relevant assessment configuration is locked.</li>
  <li><strong>Assessment setup</strong> defines the components for a term, class and subject: each component has a name, weight and maximum score. Weights must total exactly 100%. You can lock one configuration or <strong>Lock this class</strong> to lock the class's setup in one action.</li>
  <li><strong>Grade scale</strong> maps score bands to grades and remarks. The scale must cover every score from 0 to 100.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/grading-setup.png" alt="Scores and grading setup showing assessment component weights totalling 100 percent and the lock control">
  <figcaption><strong>Assessment setup.</strong> Assessment setup with component weights totalling 100% and the class lock control.</figcaption>
</figure>

<h2 id="setup">Set up assessments</h2>
<ol class="steps">
  <li><strong>Open Assessment setup and choose the term, class and subject.</strong></li>
  <li><strong>Choose Set up assessments.</strong></li>
  <li><strong>Add each component.</strong><p>For example CA 1, CA 2 and Exam. Give each a weight and a maximum score.</p></li>
  <li><strong>Make the weights total exactly 100%.</strong><p>The screen refuses a setup that does not. Do the arithmetic before saving, not after.</p></li>
  <li><strong>Review the maximum scores.</strong><p>A component cannot award more than its maximum. Keep maxima consistent with the way teachers mark.</p></li>
  <li><strong>Lock the configuration or the class.</strong><p>Locking is what enables score entry. It is not a draft state; check the weights first.</p></li>
</ol>

<h2 id="scores">Enter scores</h2>
<ol class="steps">
  <li><strong>Open Enter scores and choose the group.</strong><p>Pick the term, class section and subject whose configuration is locked.</p></li>
  <li><strong>Enter marks for each student and component.</strong><p>The grid shows the component columns and the students in the section.</p></li>
  <li><strong>Check totals and blanks.</strong><p>A blank is not zero. Decide the school's rule for missing work before saving.</p></li>
  <li><strong>Save or submit.</strong><p>Submitting with <code>SCORE_SUBMIT</code> moves the scores into the review flow. Further changes may need <code>SCORE_UPDATE</code>.</p></li>
</ol>

<h3 id="upload">Upload scores</h3>
<p>With <code>SCORE_UPLOAD</code> you can prepare a file instead of typing. Use the template, keep student identifiers exact, and test a small batch first. A failed row is usually an identifier that does not belong to the selected section or subject.</p>

<h2 id="scale">Maintain the grade scale</h2>
<ol class="steps">
  <li><strong>Open Grade scale.</strong></li>
  <li><strong>Choose Add grade.</strong></li>
  <li><strong>Define each band.</strong><p>Give the grade a label, a lower and upper bound, and a remark. Bands must not overlap.</p></li>
  <li><strong>Cover 0 to 100.</strong><p>A gap means some totals have no grade. Report cards will fail or show blanks.</p></li>
  <li><strong>Save and review.</strong><p>Changing the scale after results exist changes how totals are interpreted. Treat it as a policy change.</p></li>
</ol>

<h2 id="validation">Validation and cautions</h2>
<ul>
  <li>Weights must total exactly 100% per configuration.</li>
  <li>Scores cannot exceed a component's maximum.</li>
  <li>Score entry is unavailable until the configuration is locked.</li>
  <li>Unlocking is high impact and normally restricted to the owner. It can invalidate results already generated.</li>
  <li>A score change after results are finalised needs the correction flow in <a href="#/module-report-cards">Report cards</a>, with a reason.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/workflow-report-cards">Workflow: assessments and results</a></li>
  <li><a href="#/module-report-cards">Report cards</a> &middot; <a href="#/module-classes">Classes &amp; sections</a> &middot; <a href="#/module-assessments">Assessments</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-report-cards',
    title: 'Report cards',
    group: 'modules',
    order: 15,
    summary: 'Generate results, choose a template, add remarks and signatories, finalise and publish, and understand when a parent card is held by the fee-clearance policy.',
    evidence: 'Verified in report-cards-page.tsx, designer, signatory, fee-policy helpers, results flow and V69/V70/V71',
    body: `
<p class="lead">Report cards turn scores into results. Generation calculates class positions and totals; finalisation fixes a term; publishing makes results visible to families. Each step is separate so a mistake can be caught before it reaches a parent.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Teaching</strong></td><td>Report cards</td><td><code>/{schoolSlug}/report-cards</code></td></tr>
    <tr><td><strong>Teaching</strong></td><td>Report card designer</td><td><code>/{schoolSlug}/report-card-designer</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu appears with <code>RESULT_VIEW</code> or <code>RESULT_GENERATE</code>.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>View results</td><td><code>RESULT_VIEW</code></td></tr>
    <tr><td>Generate class results</td><td><code>RESULT_GENERATE</code></td></tr>
    <tr><td>Save draft remarks</td><td><code>RESULT_UPDATE</code> on a draft card</td></tr>
    <tr><td>Publish or unpublish</td><td><code>RESULT_PUBLISH</code> / <code>RESULT_UNPUBLISH</code></td></tr>
    <tr><td>Correct an individual result</td><td><code>RESULT_OVERRIDE</code></td></tr>
    <tr><td>Export or print</td><td><code>RESULT_EXPORT</code> / <code>RESULT_PRINT</code></td></tr>
    <tr><td>Choose or design a template</td><td><code>REPORT_CARD_TEMPLATE_*</code>; see <a href="#/module-report-card-designer">Report card designer</a></td></tr>
    <tr><td>Set the fee-clearance policy</td><td>School Owner only, in <a href="#/module-payments">Payment settings</a></td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>Scores entered against locked assessment configurations.</li>
  <li>A grade scale that covers 0 to 100 without gaps.</li>
  <li>The correct term selected; a soft-locked or archived term behaves differently from an active one.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Class and term selector</strong> chooses the group whose results you are working on. URL parameters <code>studentId</code> and <code>termId</code> prefill the selectors when you arrive from another page.</li>
  <li><strong>Generate class results</strong> computes totals, grades and positions from the scores.</li>
  <li><strong>Finalize term results</strong> fixes all generated results for the chosen term; the class selection is not used.</li>
  <li><strong>Report-card signatures</strong> appears at the top for staff and offers a generated cursive signature or an uploaded image for the class teacher and head teacher. Issued cards keep the version they were finalised with.</li>
  <li><strong>Per-result actions</strong> include <strong>Review remarks</strong> on a draft card and <strong>Correct this result with reason</strong>. There is no <strong>Return to draft</strong> button in this build.</li>
  <li><strong>Signatory summary</strong> flags a missing class teacher or principal with an <strong>Action needed</strong> badge and a link to the page where the assignment is made.</li>
  <li><strong>Publish</strong> makes results visible to parents and students; <strong>Unpublish</strong> withdraws them. A parent may instead see a fee-restriction card.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/report-cards.png" alt="Report cards page showing generated results and available report actions">
  <figcaption>Report cards page showing generated student results and available actions.</figcaption>
</figure>
</div>

<h2 id="generate">Generate and finalise</h2>
<ol class="steps">
  <li><strong>Choose the term and class.</strong></li>
  <li><strong>Generate class results.</strong><p>Confirm the scores are complete first. Generation uses what exists; missing scores are not invented.</p></li>
  <li><strong>Review the class list.</strong><p>Check totals, grades, positions and any student with missing components.</p></li>
  <li><strong>Correct individual problems.</strong><p>Save teacher and principal remarks on a draft card, fix the underlying scores where possible, and regenerate. Use <strong>Correct this result with reason</strong> only for a genuine exception; the reason is recorded.</p></li>
  <li><strong>Finalize term results.</strong><p>The confirmation says the whole term is finalised and the selected class is not used. Once finalised, routine recalculation stops; further changes need an audited correction.</p></li>
  <li><strong>Publish.</strong><p>Publishing makes the results available to families. Do this after review, not before.</p></li>
  <li><strong>Download PDF or Print.</strong><p>Once the card is ready, the student card offers the exact actions <strong>Download PDF</strong> and <strong>Print</strong>. They need <code>RESULT_EXPORT</code> and <code>RESULT_PRINT</code> respectively, so a user may see a card but not be able to produce a copy.</p></li>
</ol>

<h2 id="design">Templates, signatures and remarks</h2>
<p>The design comes from a template. Choose or customise one in the <a href="#/module-report-card-designer">Report card designer</a>: page size, colours, sections, fields, grading legend, attendance, remarks, signatures, stamp and watermark. Published template versions are immutable, and a finalised card keeps the version it was issued with. The preview in the designer uses clearly labelled sample data and is not a published report card; the downloaded or printed card uses the saved configuration.</p>
<p>Signature settings are available on the Report cards page: a class-teacher signature and a head-teacher signature, each either a generated cursive script or an uploaded PNG/JPEG image. A head-teacher signature can be locked by the school owner or delegated branch head teacher in Organization settings; a locked configuration cannot be changed until it is unlocked. The card also shows the school stamp configured in Organization settings. Missing signatories are flagged with an <strong>Action needed</strong> badge rather than silently omitted.</p>
<p>Teacher's and principal's remarks are saved from the draft card's remarks card. Once a card is finalised, remarks cannot be edited here; a correction with a reason is the audited route.</p>

<h2 id="fee-access">Fee clearance and parent access</h2>
<p>The School Owner can set a fee-clearance policy in Payment settings. Three independent switches decide whether a parent may still open a finalized report card when fees are part-paid, when school fees are outstanding, and when other fees are outstanding. Staff access is unaffected. A default school has all three switches on and no policy row; the page shows <strong>Default (Unrestricted)</strong> until a policy is saved.</p>
<p>When access is blocked, the parent does not load the report card at all. They see <strong>Report Card Temporarily Unavailable</strong> with the reason, applicable fees, total, outstanding balance, amount paid and each blocking bill. Where an online payment or manual payment is available, <strong>Pay Outstanding Fees</strong> carries the blocking bills to <a href="#/module-bills">Bills</a> with the student and term already selected, and returns to the card after verification. On <a href="#/module-children">My children</a> the average tile reads <strong>Locked</strong> and the summary reads <strong>Fee clearance required</strong>. Access is restored automatically once payment is verified and the policy's conditions are met.</p>

<h2 id="publish">Publishing and withdrawing</h2>
<p>Publishing is the point at which a parent can see a result. If something is wrong after publishing, unpublish first, correct the result, then publish again. Do not ask families to ignore what they saw; withdraw it.</p>

<h2 id="corrections">Corrections</h2>
<div class="callout warning">
  <p class="callout-title">Corrections need a reason</p>
  <p><strong>Correct this result with reason</strong> exists for verified mistakes, not for improving a grade quietly. The reason is part of the record and is visible in audit history. If the cause is a missing score, fix the score and regenerate instead.</p>
</div>

<h2 id="fields">States and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>State</th><th>Meaning</th><th>What you can do</th></tr></thead>
  <tbody>
    <tr><td><strong>Not generated</strong></td><td>No result exists for the class yet.</td><td>Generate class results.</td></tr>
    <tr><td><strong>Draft</strong></td><td>Calculated but not fixed.</td><td>Review, correct, finalise.</td></tr>
    <tr><td><strong>Finalised</strong></td><td>Fixed for the term.</td><td>Correct with an audited reason. There is no return-to-draft action in this build.</td></tr>
    <tr><td><strong>Published</strong></td><td>Visible to families.</td><td>Unpublish, then correct.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Generating before all scores are in produces a result that looks official but is incomplete.</li>
  <li>A grade-scale gap can leave a total without a grade; fix the scale before generating.</li>
  <li>Positions depend on the whole class. Adding a missing student and regenerating can change several positions.</li>
  <li>Printing and exporting are controlled separately from viewing; a user may see results but not print them.</li>
  <li>A saved fee-clearance policy applies immediately to subsequent parent views across all academic sessions. It never restricts staff.</li>
  <li>Images that fail to load (logo, stamp, signature or student photo) are skipped when building the PDF; the card is still produced.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/workflow-report-cards">Workflow: producing report cards</a></li>
  <li><a href="#/module-report-card-designer">Report card designer</a> &middot; <a href="#/module-payments">Payment settings</a> &middot; <a href="#/module-bills">Bills</a></li>
  <li><a href="#/module-grading">Scores &amp; grading</a> &middot; <a href="#/module-audit">Audit history</a> &middot; <a href="#/role-teaching">Teaching role guide</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-assignments',
    title: 'Assignments',
    group: 'modules',
    order: 36,
    summary: 'Create work for classes, publish it to a resolved audience, record submitted/pending completion, and add marks and feedback.',
    evidence: 'Verified in assignments-page.tsx, assignment-detail-page.tsx, assignment-dialog.tsx, child-assignments-page.tsx and V60',
    body: `
<p class="lead">An assignment is a piece of work issued by a teacher and tracked by a teacher. It starts as a private draft, becomes visible to the chosen audience when published, and can be archived when it is no longer current. Students do not submit through the app: a teacher records completion, marks and feedback manually.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Teaching</strong></td><td>Assignments</td><td><code>/{schoolSlug}/assignments</code></td></tr>
    <tr><td><strong>Teaching</strong></td><td>Assignment detail</td><td><code>/{schoolSlug}/assignments/{assignmentId}</code></td></tr>
    <tr><td><strong>People</strong> (parent portal)</td><td>Assignments</td><td><code>/{schoolSlug}/child-assignments</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The staff menu appears with <code>ASSIGNMENT_VIEW</code>, <code>ASSIGNMENT_CREATE</code>, <code>ASSIGNMENT_TRACK</code> or <code>ASSIGNMENT_VIEW_REPORTS</code>. Each action needs its own code:</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>Save a draft</td><td><code>ASSIGNMENT_CREATE</code>; edits to a draft need <code>ASSIGNMENT_UPDATE</code></td></tr>
    <tr><td>Publish a draft</td><td><code>ASSIGNMENT_PUBLISH</code></td></tr>
    <tr><td>Read the roster and record completion</td><td><code>ASSIGNMENT_TRACK</code></td></tr>
    <tr><td>Record optional marks and feedback</td><td><code>ASSIGNMENT_SCORE</code></td></tr>
    <tr><td>Archive</td><td><code>ASSIGNMENT_ARCHIVE</code></td></tr>
    <tr><td>See overview cards on the list</td><td><code>ASSIGNMENT_VIEW_REPORTS</code></td></tr>
  </tbody>
</table>
</div>
<p>Resource limits on the role assignment decide which classes, sections, subjects and students the person may use. The parent page needs a linked child; the server derives the list from the guardian links and never accepts a child ID from the page. Parents do not need a staff assignment permission to read their child's work.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>An academic session, the intended audience (branch, class, section, subject or named students) and enrolled students.</li>
  <li>Attachments, if used, must already exist in <a href="#/module-files">Files</a>; the picker searches that library.</li>
  <li>Publishing resolves the audience into a recipient snapshot at that moment. Students enrolled later are not added to an existing assignment.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Statuses</strong> are <strong>Draft</strong>, <strong>Published</strong> and <strong>Archived</strong>. Drafts are private; published work reaches families; archived work stops being current but keeps its completion record.</li>
  <li><strong>Types</strong> are Homework, Classwork, Project, Holiday project, Research, Revision and Other. Type and audience are independent fields.</li>
  <li><strong>Audiences</strong> are School, Branch, Class, Class section, Subject, Class sections and Students. The chosen audience decides which target selectors appear.</li>
  <li><strong>List cards</strong> show the title, status, type, audience, subject or branch, assigned and due dates, and <em>n of m submitted</em> once published.</li>
  <li><strong>Overview cards</strong> (with <code>ASSIGNMENT_VIEW_REPORTS</code>) show Published, Drafts, Students tracked and Submitted with a pending count.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/assignments-list.png" alt="Assignments page showing assignment statuses, audience and submission counts">
  <figcaption>Assignments list showing assignment status, type, audience and submission progress.</figcaption>
</figure>
</div>

<h2 id="create">Create and publish</h2>
<ol class="steps">
  <li><strong>Choose New assignment.</strong><p>The dialog says drafts are private and should be published when instructions and audience are ready.</p></li>
  <li><strong>Fill in Title, Type and Audience.</strong><p>Then choose the matching targets: branch, class, one or more sections, a subject taught in the chosen section, or individual students. The target selector required for the chosen audience must be filled in.</p></li>
  <li><strong>Add Instructions, the Academic session and the Assigned date.</strong><p>Due date and Allotted marks are optional. Leave marks blank if the work is not scored.</p></li>
  <li><strong>Attach files from the library if needed.</strong><p>Search by file name and pick existing assets; there is no upload control in this dialog.</p></li>
  <li><strong>Save the draft.</strong><p>The save message reminds you to publish when ready. Only a draft can be edited with <strong>Edit draft</strong>.</p></li>
  <li><strong>Choose Publish from the row menu.</strong><p>Publishing resolves the audience into eligible students and makes the work visible to families. Check the audience before this step; the recipient list is then a snapshot.</p></li>
</ol>

<h2 id="track">Track completion</h2>
<p>Open a published assignment to see its status, due date, marks, description, attachments and targets. With <code>ASSIGNMENT_TRACK</code>, the detail page shows a roster filtered by <strong>All</strong>, <strong>Pending</strong> or <strong>Submitted</strong>, with a student search. Each row offers <strong>Mark submitted</strong> and <strong>Mark pending</strong>, an optional Score field and Feedback field, and a <strong>Save marks &amp; feedback</strong> button. Summary cards show Students, Submitted, Pending and Completion percentage.</p>
<div class="callout note">
  <p class="callout-title">Completion is teacher-owned</p>
  <p>There is no student submission upload and no parent acknowledgement. A teacher records the status; score and feedback are both independent and optional. With <code>ASSIGNMENT_TRACK</code> absent, a published assignment opens read-only.</p>
</div>

<h2 id="archive">Archive</h2>
<p>Use <strong>Archive</strong> from the row menu to stop an assignment being current. The confirmation says it keeps the completion record. An archived assignment cannot be edited or archived again.</p>

<h2 id="parent-view">What families see</h2>
<p>Under <strong>Assignments</strong> in the parent portal, a guardian chooses a child and filters by <strong>All</strong>, <strong>Pending</strong> or <strong>Submitted</strong>. Cards show type, subject, status, assigned and due dates and the issuer. <strong>Details</strong> expands the instructions and any downloadable attachments. The page states that only teachers can change the record.</p>

<h2 id="limits">Limits</h2>
<ul>
  <li>One assignment row serves any number of targets; the product does not create a copy per student.</li>
  <li>Later enrollment changes do not rewrite the recipient snapshot made at publish time.</li>
  <li>Archiving keeps history; there is no delete action on this screen.</li>
  <li>No submission upload, student-owned completion or parent receipt is implemented.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-children">My children</a> &middot; <a href="#/module-files">Files</a> &middot; <a href="#/role-teaching">Teaching role guide</a> &middot; <a href="#/permissions">Permission dictionary</a></li>
</ul>
`
  });
})();
