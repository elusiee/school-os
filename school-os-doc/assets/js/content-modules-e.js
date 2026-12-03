/* Module guides E: gate, child safety and organization overview. */
(function () {
  'use strict';

  DOCS.add({
    slug: 'module-gate',
    title: 'Gate & student safety',
    group: 'modules',
    order: 38,
    summary: 'The staff gate dashboard, on-campus presence, movement recording and CSV exports, card scanning, verified pickup and exceptional release.',
    evidence: 'Verified in gate-page.tsx, gate.ts, GateService.java and GatePickupService.java (V65)',
    body: `
<p class="lead">The gate module records who is on campus and controls how a student is released. It combines a staff dashboard, movement recording, a card scanner and verified pickup in one page. Parents create the pickup authorizations on the <a href="#/module-child-safety">Child safety &amp; pickup</a> page.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Teaching</strong></td><td>Gate &amp; student safety</td><td><code>/{schoolSlug}/gate</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu item needs <strong>any one</strong> of the four view codes plus the plan entitlement <code>gate</code>. That entitlement is labelled "Gate &amp; student safety"; it is enabled by default but editable, see <a href="#/module-subscription">Subscription &amp; limits</a>.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>See the menu item</td><td><code>GATE_DASHBOARD_VIEW</code>, <code>GATE_CAMPUS_VIEW</code>, <code>GATE_HISTORY_VIEW</code> or <code>GATE_REPORT_VIEW</code>, plus entitlement <code>gate</code></td></tr>
    <tr><td>Record an arrival</td><td><code>GATE_ARRIVAL_RECORD</code></td></tr>
    <tr><td>Record a departure</td><td><code>GATE_DEPARTURE_RECORD</code></td></tr>
    <tr><td>Use the Scanner &amp; pickup tab</td><td><code>GATE_ARRIVAL_RECORD</code> or <code>GATE_DEPARTURE_RECORD</code> or <code>PICKUP_VERIFY</code></td></tr>
    <tr><td>Verify a pickup credential</td><td><code>PICKUP_VERIFY</code></td></tr>
    <tr><td>Confirm and release</td><td><code>PICKUP_RELEASE</code></td></tr>
    <tr><td>Exceptional release</td><td><code>PICKUP_EXCEPTIONAL_RELEASE</code></td></tr>
    <tr><td>Edit per-branch settings</td><td><code>GATE_SETTINGS_MANAGE</code></td></tr>
  </tbody>
</table>
</div>
<p>All ten codes belong to module <code>GATE</code>: <code>GATE_DASHBOARD_VIEW</code>, <code>GATE_ARRIVAL_RECORD</code>, <code>GATE_DEPARTURE_RECORD</code>, <code>GATE_CAMPUS_VIEW</code>, <code>GATE_HISTORY_VIEW</code>, <code>GATE_REPORT_VIEW</code>, <code>GATE_SETTINGS_MANAGE</code>, <code>PICKUP_VERIFY</code>, <code>PICKUP_RELEASE</code> and <code>PICKUP_EXCEPTIONAL_RELEASE</code>.</p>
<div class="callout"><p><strong>Owner grant.</strong> Migration V65 grants all ten gate and pickup permissions to <code>SCHOOL_OWNER</code>. Other roles receive none automatically and need an explicit grant; see <a href="#/roles">Roles</a> and <a href="#/permissions">Permissions</a>.</p></div>
<div class="callout"><p><strong>Narrow menu check.</strong> The navigation item checks only the four view codes. Someone holding only scanner or pickup permissions will not see the menu entry, even though those actions can be used once on the page.</p></div>

<figure>
  <img class="diagram" src="assets/screenshots/gate-dashboard.png" alt="Gate and student safety dashboard showing on-campus stats and recent gate activity">
  <figcaption>Gate &amp; student safety dashboard showing campus presence, recent activity and gate controls.</figcaption>
</figure>

<h2 id="understanding">Understanding the page</h2>
<p>There are eight tabs. Each is shown only with its permission; if the active tab is no longer permitted, the page falls back to the first available one.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Tab</th><th>Shown when</th><th>Content</th></tr></thead>
  <tbody>
    <tr><td><strong>Dashboard</strong></td><td><code>GATE_DASHBOARD_VIEW</code></td><td>Nine cards and the currently-on-campus list.</td></tr>
    <tr><td><strong>On campus</strong></td><td><code>GATE_CAMPUS_VIEW</code></td><td>Search, filters and departures.</td></tr>
    <tr><td><strong>Late arrivals</strong></td><td><code>GATE_HISTORY_VIEW</code></td><td>Late arrivals for today.</td></tr>
    <tr><td><strong>Early departures</strong></td><td><code>GATE_HISTORY_VIEW</code></td><td>Early departures for today.</td></tr>
    <tr><td><strong>Activity</strong></td><td><code>GATE_HISTORY_VIEW</code></td><td>Filtered movement history and CSV export.</td></tr>
    <tr><td><strong>Reports &amp; reconciliation</strong></td><td><code>GATE_REPORT_VIEW</code></td><td>Pickup report and open-arrival reconciliation.</td></tr>
    <tr><td><strong>Scanner &amp; pickup</strong></td><td><code>GATE_ARRIVAL_RECORD</code> or <code>GATE_DEPARTURE_RECORD</code> or <code>PICKUP_VERIFY</code></td><td>Card scanning and credential verification.</td></tr>
    <tr><td><strong>Settings</strong></td><td><code>GATE_SETTINGS_MANAGE</code></td><td>Per-branch gate rules.</td></tr>
  </tbody>
</table>
</div>
<h3 id="dashboard">Dashboard cards</h3>
<p><code>GET /gate/dashboard</code> returns nine cards for the active branch and the current school day: Eligible students, Arrived, Not yet arrived, On campus, Late arrivals, Departed, Early departures, Pickup activity and Exceptional releases.</p>
<p><strong>Currently on campus</strong> uses <code>GET /gate/campus?page=0&amp;size=5</code>. It shows a photo or initials, the name, admission number, class, an <code>INSIDE</code> badge, arrival time and a <strong>Depart</strong> action that needs <code>GATE_DEPARTURE_RECORD</code>. <strong>Record arrival</strong> needs <code>GATE_ARRIVAL_RECORD</code>, offers a student picker and posts to <code>POST /gate/arrivals</code>.</p>
<div class="callout"><p><strong>Today only.</strong> The dashboard and Late arrivals are tied to today in the active branch. The page offers no date picker for them.</p></div>
<h3 id="presence">On campus and Activity</h3>
<ul>
  <li><strong>On campus</strong> searches by name or admission number, filters by class (the class filter appears only with <code>CLASS_VIEW</code>) and by arrival date, and pages 20 rows at a time. Rows carry <code>LATE</code> and <code>EARLY_DEPARTURE</code> classification badges.</li>
  <li><strong>Activity</strong> filters by search, class, movement type (<code>ARRIVAL</code>, <code>DEPARTURE</code>, <code>EXCEPTIONAL_RELEASE</code>), method (<code>MANUAL</code>, <code>QR</code>, <code>CARD</code>, <code>OTHER</code>) and a from/to date range.</li>
</ul>

<h2 id="operations">Operations</h2>
<h3 id="movements">Record arrivals and departures</h3>
<ol class="steps">
  <li><strong>Record an arrival.</strong><p>With <code>GATE_ARRIVAL_RECORD</code>, choose a student in the picker and submit; the page posts to <code>POST /gate/arrivals</code>.</p></li>
  <li><strong>Depart a student.</strong><p>With <code>GATE_DEPARTURE_RECORD</code>, use Depart on the currently-on-campus card or in On campus.</p></li>
</ol>
<h3 id="scan">Scan a student card</h3>
<ol class="steps">
  <li><strong>Read the card QR.</strong><p>A student ID card carries <code>SCHOOL-OS-ID:&lt;40-64 char token&gt;</code>. Scan it with the camera or paste the value. Camera scanning needs a secure context, <code>getUserMedia</code> and <code>BarcodeDetector</code>; otherwise paste it manually.</p></li>
  <li><strong>Submit the scan.</strong><p>The page posts to <code>POST /gate/student-cards/scan</code>, and Record arrival then uses method <code>CARD</code>.</p></li>
  <li><strong>Legacy QR.</strong><p>A <code>GATE:&lt;studentId&gt;</code> value records an arrival with method <code>QR</code>.</p></li>
</ol>
<div class="callout"><p><strong>Card QR is identification only.</strong> It identifies the student and cannot authorize a release. A release always needs a pickup credential.</p></div>
<h3 id="pickup">Verify and release a pickup</h3>
<ol class="steps">
  <li><strong>Obtain the credential.</strong><p>The parent shows a pickup QR containing exactly <code>PICKUP:&lt;code&gt;:&lt;secret&gt;</code>. Submit it to <code>POST /gate/pickups/verify</code>.</p></li>
  <li><strong>Read the status.</strong><p>The result is <code>VALID</code>, <code>EXPIRED</code>, <code>CANCELLED</code>, <code>ALREADY_USED</code> or <code>INVALID</code>.</p></li>
  <li><strong>Check in person.</strong><p>After <code>VALID</code>, compare the child's photo with the collector in person, enter the collector name and record that verification was performed.</p></li>
  <li><strong>Confirm and release.</strong><p>With <code>PICKUP_RELEASE</code>, confirm to release with method <code>PICKUP_QR</code>.</p></li>
</ol>
<p>The backend revalidates the authorization, the collector, the one-time secret, the branch and that the latest movement is an arrival. Five failed secret attempts revoke the credential.</p>
<h3 id="exceptional">Exceptional release</h3>
<p>With <code>PICKUP_EXCEPTIONAL_RELEASE</code>, a staff member releases a child using an authorization ID, collector ID, collector name and reason. It is staff-only, uses a visual ID check and is audited.</p>
<h3 id="reports">Reports, reconciliation and exports</h3>
<ul>
  <li><strong>Pickup/collector report</strong> uses <code>GET /gate/reports/pickups</code> with date range, search, class and release type <code>COMPLETED</code> or <code>EXCEPTIONAL</code>. CSV export is capped at 10,000 rows and downloads as <code>gate-pickups-YYYY-MM-DD.csv</code>. No private contact details are shown.</li>
  <li><strong>Open-arrival reconciliation</strong> uses <code>GET /gate/reports/reconciliation</code> and lists students whose latest movement is an arrival before the chosen school day. The page explicitly does not change presence.</li>
  <li><strong>Movement CSV export</strong> walks pages of 200, stops at 10,000 rows, quotes cells and prefixes formula-looking cells with an apostrophe. The filename is <code>gate-movements-YYYY-MM-DD.csv</code>.</li>
</ul>
<h3 id="settings">Settings</h3>
<p>With <code>GATE_SETTINGS_MANAGE</code>, use <code>GET /gate/settings?branchId=...</code> and <code>PATCH /gate/settings/{branchId}</code> to edit one branch at a time. Inactive gates stop arrival and departure recording.</p>

<h2 id="fields">Fields and statuses</h2>
<h3 id="statuses">Pickup verification statuses</h3>
<div class="table-wrap">
<table>
  <thead><tr><th>Status</th><th>Meaning</th></tr></thead>
  <tbody>
    <tr><td><code>VALID</code></td><td>Accepted; continue with the in-person checks and release.</td></tr>
    <tr><td><code>EXPIRED</code></td><td>The credential's TTL has elapsed.</td></tr>
    <tr><td><code>CANCELLED</code></td><td>The credential was cancelled.</td></tr>
    <tr><td><code>ALREADY_USED</code></td><td>The one-time secret was already used.</td></tr>
    <tr><td><code>INVALID</code></td><td>The value does not match the expected credential format or is unknown.</td></tr>
  </tbody>
</table>
</div>
<h3 id="settings-fields">Gate settings fields</h3>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Rule</th></tr></thead>
  <tbody>
    <tr><td>Arrival start</td><td>Required in the form.</td></tr>
    <tr><td>Expected arrival and grace minutes</td><td>An arrival is late after expected arrival + grace.</td></tr>
    <tr><td>Dismissal time and early departure minutes</td><td>A departure is early before dismissal minus early departure minutes.</td></tr>
    <tr><td>Pickup credential TTL minutes</td><td>How long a pickup credential remains valid.</td></tr>
    <tr><td>School day start / end</td><td>The bounds of the school day.</td></tr>
    <tr><td>Exceptional release policy</td><td>Only <em>Staff only</em> is available.</td></tr>
    <tr><td>Switches</td><td>Pickup verification required, collector verification required, parent notifications enabled, gate active.</td></tr>
  </tbody>
</table>
</div>

<h2 id="limits">Limits to keep in mind</h2>
<ul>
  <li>The dashboard and Late arrivals are tied to today in the active branch; there is no date picker for them.</li>
  <li>The nav item checks only the four view codes, so a person with only scanner or pickup permissions will not see the menu.</li>
  <li>The authorization helper for gate pickup is not used by the UI.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-child-safety">Child safety &amp; pickup</a> &middot; <a href="#/module-dashboard">Dashboard</a> &middot; <a href="#/module-attendance">Attendance</a></li>
  <li><a href="#/module-access">Users, roles &amp; branches</a> &middot; <a href="#/roles">Roles</a> &middot; <a href="#/permissions">Permissions</a> &middot; <a href="#/module-subscription">Subscription &amp; limits</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-child-safety',
    title: 'Child safety & pickup',
    group: 'modules',
    order: 39,
    summary: 'Parent presence and pickup authorizations: view a linked child, name a collector, save a one-time credential and cancel an active authorization.',
    evidence: 'Verified in child-safety-page.tsx, ParentGateController.java and GatePickupService.java (V65)',
    body: `
<p class="lead">Child safety &amp; pickup is the parent-side view of presence and pickup. A guardian sees where a linked child is and can create a pickup authorization with a one-time credential; the school verifies that credential at the gate.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>People</strong> (parent portal)</td><td>Child safety &amp; pickup</td><td><code>/{schoolSlug}/child-safety</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>Open the page</td><td><code>PARENT_PORTAL_VIEW</code> plus plan entitlement <code>parent_portal</code></td></tr>
    <tr><td>Per-action checks in the page</td><td>Not shown by the page</td></tr>
    <tr><td>Links between a parent and a child, and portal access</td><td>Enforced by the backend, not by controls on the page</td></tr>
  </tbody>
</table>
</div>
<p>There are no per-action permission checks in this page. The backend enforces parent-to-child links and parent portal access, so a guardian only works with children linked to their own account.</p>

<figure>
  <img class="diagram" src="assets/screenshots/child-safety.png" alt="Child safety and pickup page showing a linked child presence, authorizations and movement timeline">
  <figcaption>Child safety &amp; pickup page showing a linked child’s presence, pickup authorizations and movement timeline.</figcaption>
</figure>

<h2 id="understanding">Understanding the page</h2>
<h3 id="selector">Choosing a child</h3>
<p>The child selector is filled from <code>GET /parents/me/children/summary</code>. It crosses branches and shows each child as <code>fullName &middot; branchName</code>. With no linked children the page says <em>No children linked yet</em> and asks you to have the school office link the account.</p>
<h3 id="presence">Presence card</h3>
<p>The card shows a photo from <code>GET /parents/me/gate/children/{studentId}/photo</code> or initials, the child's name, admission number, class and branch, and an <em>On campus</em> or <em>Not on campus</em> badge. Arrival and departure times and the arrival classification are shown in the child's campus timezone.</p>
<h3 id="history">Authorizations and timeline</h3>
<ul>
  <li><strong>Authorizations list</strong> is read from <code>GET /parents/me/gate/children/{studentId}/authorizations</code> and shows the collector, expiry and status.</li>
  <li><strong>Recent movement &amp; pickup history</strong> is a timeline with classification, collector and status. Authorization and release appear as separate events.</li>
  <li>Queries refresh after 15 seconds by default. There is no polling loop.</li>
</ul>

<h2 id="using">Using it</h2>
<h3 id="authorize">Authorize a pickup</h3>
<ol class="steps">
  <li><strong>Choose a type.</strong><p><em>I will collect</em> (<code>SELF</code>) or <em>A named collector</em> (<code>DELEGATED</code>).</p></li>
  <li><strong>Enter the details.</strong><p>For a delegated collector, give the full name (no more than 150 characters), relationship (no more than 80) and an optional phone (no more than 40). Choose a validity of 1 to 30 days.</p></li>
  <li><strong>Submit.</strong><p>The page posts to <code>POST /parents/me/gate/children/{studentId}/authorizations</code>.</p></li>
  <li><strong>Save the credential.</strong><p>The authorization code and QR <code>PICKUP:&lt;credentialCode&gt;:&lt;credentialSecret&gt;</code> are shown only immediately after creation.</p></li>
</ol>
<p>For <code>SELF</code>, the backend fills the parent's name, sets relationship <code>PARENT</code> and uses the parent's phone. The QR TTL comes from gate settings: the default is 30 minutes and it never extends beyond the authorization expiry.</p>
<div class="callout"><p><strong>One-time display.</strong> The code and QR appear only immediately after creation. The secret cannot be retrieved again.</p></div>
<h3 id="cancel">Cancel an authorization</h3>
<p>Only an <code>ACTIVE</code> authorization offers <strong>Cancel</strong>, which posts to <code>POST /parents/me/gate/authorizations/{id}/cancel</code>. Cancelling revokes the credential and deactivates the collector.</p>

<h2 id="fields">Fields and statuses</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field or value</th><th>Rule</th></tr></thead>
  <tbody>
    <tr><td>Authorization type</td><td><code>SELF</code> or <code>DELEGATED</code>.</td></tr>
    <tr><td>Collector full name</td><td>Required for <code>DELEGATED</code>, no more than 150 characters.</td></tr>
    <tr><td>Relationship</td><td>Required for <code>DELEGATED</code>, no more than 80 characters; <code>PARENT</code> is filled by the backend for <code>SELF</code>.</td></tr>
    <tr><td>Phone</td><td>Optional, no more than 40 characters.</td></tr>
    <tr><td>Validity</td><td>1 to 30 days.</td></tr>
    <tr><td>Credential QR</td><td><code>PICKUP:&lt;credentialCode&gt;:&lt;credentialSecret&gt;</code>; TTL from gate settings, default 30 minutes and never beyond the authorization expiry.</td></tr>
    <tr><td>Authorization status</td><td><code>ACTIVE</code>, <code>COMPLETED</code> or another status; only <code>ACTIVE</code> can be cancelled.</td></tr>
    <tr><td>Timeline event</td><td>Classification, collector and status; authorization and release are separate events.</td></tr>
  </tbody>
</table>
</div>

<h2 id="limits">Limits</h2>
<ul>
  <li>There are no per-action permission checks in this page; backend checks govern what a guardian can see and do.</li>
  <li>The credential is displayed once and the secret cannot be retrieved again.</li>
  <li>Queries refresh after 15 seconds by default; there is no polling loop.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-gate">Gate &amp; student safety</a> &middot; <a href="#/module-children">My children</a> &middot; <a href="#/module-dashboard">Dashboard</a></li>
  <li><a href="#/module-access">Users, roles &amp; branches</a> &middot; <a href="#/permissions">Permissions</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-organization-overview',
    title: 'Organization overview',
    group: 'modules',
    order: 40,
    summary: 'Whole-school metrics and alerts in one place: headline counts, a campus donut, recent terms and permission-gated quick actions.',
    evidence: 'Verified in organization-dashboard-page.tsx, OrganizationDashboardService.java and V64',
    body: `
<p class="lead">Organization overview is a whole-school snapshot: headline counts, backend alerts and quick actions. Unlike most module pages it is not branch-scoped; the backend check and the numbers cover the whole organization.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Overview</strong></td><td>Organization overview</td><td><code>/{schoolSlug}/organization-overview</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>Open the page</td><td><code>ORGANIZATION_DASHBOARD_VIEW</code> (module <code>DASHBOARD</code>)</td></tr>
    <tr><td>See the number on the Staff view card</td><td><code>STAFF_VIEW</code></td></tr>
    <tr><td>Plan entitlement</td><td>None</td></tr>
  </tbody>
</table>
</div>
<p>Migration V64 grants <code>ORGANIZATION_DASHBOARD_VIEW</code> to <code>SCHOOL_OWNER</code>. Other roles must be granted it in the role editor; see <a href="#/roles">Roles</a>. The backend check is organization-wide, not branch-scoped.</p>

<figure>
  <img class="diagram" src="assets/screenshots/organization-overview.png" alt="Organization overview showing school-wide counts, alerts, campus distribution and recent terms">
  <figcaption>Organization overview with whole-school counts, needs attention, campus distribution and quick actions.</figcaption>
</figure>

<h2 id="understanding">Understanding the page</h2>
<p>The page reads <code>GET /dashboard/organization-overview</code>. Its header reads <code>&lt;organizationName&gt; at a glance</code> and shows the current session and active term, or <em>no active term</em>.</p>
<h3 id="attention">Needs attention</h3>
<p>The card lists backend alerts verbatim. Examples the page can show are:</p>
<ul>
  <li>No academic session is marked as current.</li>
  <li>The current academic session has no active term.</li>
  <li>One or more campuses have no code for admission numbers.</li>
</ul>
<h3 id="cards">The eight cards</h3>
<div class="table-wrap">
<table>
  <thead><tr><th>Card</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td><strong>Students</strong></td><td>Count excludes archived records; an archived hint is shown.</td></tr>
    <tr><td><strong>Users</strong></td><td>Count excludes archived records; an archived hint is shown.</td></tr>
    <tr><td><strong>Campuses</strong></td><td>Campus count.</td></tr>
    <tr><td><strong>Active terms</strong></td><td>Non-archived terms with status <code>ACTIVE</code>.</td></tr>
    <tr><td><strong>Classes</strong></td><td>Class count.</td></tr>
    <tr><td><strong>Class sections</strong></td><td>Class section count.</td></tr>
    <tr><td><strong>Subjects</strong></td><td>Subject count.</td></tr>
    <tr><td><strong>Staff view</strong></td><td>Shows the users number only with <code>STAFF_VIEW</code>; otherwise 0 with the hint <em>STAFF_VIEW not granted</em>.</td></tr>
  </tbody>
</table>
</div>
<p>All counts exclude archived records; active terms are non-archived <code>ACTIVE</code> terms.</p>
<h3 id="breakdowns">Campus donut and recent terms</h3>
<ul>
  <li><strong>Students by campus</strong> is a donut with the total in the centre. The default branch is marked <em>(Main)</em>.</li>
  <li><strong>Recent terms</strong> lists up to six non-archived terms by start date descending, with status.</li>
  <li>When exactly one active term exists, a health line says the term lifecycle is healthy.</li>
</ul>
<div class="callout"><p><strong>No drill-down.</strong> The page offers no date range and no drill-down from the donut or from recent terms.</p></div>

<h2 id="using">Using it</h2>
<h3 id="quick-actions">Quick actions</h3>
<p>Quick actions appear only with the matching code:</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>Sessions &amp; terms</td><td><code>ACADEMIC_SESSION_VIEW</code></td></tr>
    <tr><td>Students</td><td><code>STUDENT_VIEW</code></td></tr>
    <tr><td>Campuses</td><td><code>BRANCH_VIEW</code></td></tr>
    <tr><td>People &amp; access</td><td><code>USER_VIEW</code></td></tr>
  </tbody>
</table>
</div>
<ol class="steps">
  <li><strong>Read the alerts first.</strong><p>They name setup gaps such as a missing current session or a campus without an admission-number code.</p></li>
  <li><strong>Check the headline cards</strong><p> for the current shape of the school.</p></li>
  <li><strong>Follow a quick action</strong><p> only when its permission is present; see <a href="#/module-sessions">Sessions &amp; terms</a> or <a href="#/module-students">Students</a>.</p></li>
</ol>

<h2 id="fields">Fields and statuses</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Element</th><th>Value or rule</th></tr></thead>
  <tbody>
    <tr><td>Header</td><td><code>&lt;organizationName&gt; at a glance</code>, current session and active term, or <em>no active term</em>.</td></tr>
    <tr><td>Alert text</td><td>Listed verbatim from the backend.</td></tr>
    <tr><td>Counts</td><td>Exclude archived records; active terms are non-archived <code>ACTIVE</code> terms.</td></tr>
    <tr><td>Campus donut</td><td>Total in the centre; default branch shown as <em>(Main)</em>.</td></tr>
    <tr><td>Recent terms</td><td>Up to six non-archived terms by start date descending, with status; one active term produces the healthy-lifecycle line.</td></tr>
    <tr><td>Staff view</td><td><code>STAFF_VIEW</code> reveals the users number; without it the card shows 0 and <em>STAFF_VIEW not granted</em>.</td></tr>
  </tbody>
</table>
</div>

<h2 id="limits">Limits</h2>
<ul>
  <li>There is no date range and no drill-down from the donut or recent terms.</li>
  <li>The Staff view card hides a number the API already returns.</li>
  <li>Access depends only on the grantable code, not on being the owner; other roles can be granted the same code.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-dashboard">Dashboard</a> &middot; <a href="#/module-students">Students</a> &middot; <a href="#/module-sessions">Sessions &amp; terms</a></li>
  <li><a href="#/module-access">Users, roles &amp; branches</a> &middot; <a href="#/module-settings">Organization settings</a> &middot; <a href="#/roles">Roles</a> &middot; <a href="#/permissions">Permissions</a></li>
</ul>
`
  });
})();
