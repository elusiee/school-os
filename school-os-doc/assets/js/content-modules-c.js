/* Module guides C: finance and communication. */
(function () {
  'use strict';

  DOCS.add({
    slug: 'module-finance',
    title: 'Finance overview',
    group: 'modules',
    order: 16,
    summary: 'How fees, bills, payments and financial reports fit together, and the order that keeps them consistent.',
    evidence: 'Verified across fees, bills, payments and reports pages',
    body: `
<p class="lead">Finance runs in a chain. A <strong>fee</strong> describes what is charged. A <strong>bill</strong> applies compulsory fees to a student for a session and term. A <strong>payment</strong> settles part or all of a bill. <strong>Reports</strong> read the result. Skipping a link is the usual cause of "the bill is wrong".</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Finance</strong></td><td>Fees</td><td><code>/{schoolSlug}/finance/fees</code></td></tr>
    <tr><td><strong>Finance</strong></td><td>Bills</td><td><code>/{schoolSlug}/finance/bills</code></td></tr>
    <tr><td><strong>Finance</strong></td><td>Payments &amp; receipts</td><td><code>/{schoolSlug}/finance/payments</code></td></tr>
    <tr><td><strong>Finance</strong></td><td>Financial reports</td><td><code>/{schoolSlug}/finance/reports</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="order">The order that works</h2>
<ol class="steps">
  <li><strong>Confirm the session and term.</strong><p>Fees belong to a session; bills belong to a session and term. Use the current year unless you are deliberately working ahead.</p></li>
  <li><strong>Set payment details.</strong><p>In <a href="#/module-payment-settings">Payment settings</a>, confirm the school base currency, bank transfer details, and online payment provider before families start paying.</p></li>
  <li><strong>Build the fee catalogue.</strong><p>Add each charge once, with the correct class scope and compulsory flag. See <a href="#/module-fees">Fees</a>.</p></li>
  <li><strong>Generate bills.</strong><p>Bills are generated for a session and term from compulsory fees. See <a href="#/module-bills">Bills</a>.</p></li>
  <li><strong>Collect and record payments.</strong><p>Families may pay online or submit a bank-transfer receipt from Bills. Staff record manual payments, review uploaded proofs, verify/reject them, and issue receipts. See <a href="#/module-payments">Payments &amp; receipts</a>.</p></li>
  <li><strong>Review the numbers.</strong><p>Use <a href="#/module-financial-reports">Financial reports</a> to see collection and outstanding balances.</p></li>
</ol>

<h2 id="rules">Rules that catch people out</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Rule</th><th>Consequence</th></tr></thead>
  <tbody>
    <tr><td>Bills are a snapshot</td><td>Adding a fee after bills exist does not add it to those bills. Generate again for the new fee to be included where eligible.</td></tr>
    <tr><td>No double-billing</td><td>Generating again does not charge the same fee twice for the same student and term.</td></tr>
    <tr><td>Compulsory only</td><td>Mass billing uses compulsory fees. Optional fees must be added deliberately, not by regenerating.</td></tr>
    <tr><td>Reversal is not deletion</td><td>Reversing or refunding a payment keeps the trail and requires a reason. It does not erase the transaction.</td></tr>
    <tr><td>Receipts follow payments</td><td>A receipt is evidence of a recorded payment, not a way to create one.</td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>Each screen has its own permission: <code>FEE_STRUCTURE_VIEW</code> for the catalogue, <code>FEE_VIEW</code> for bills, <code>PAYMENT_VIEW</code> for payments and <code>FINANCIAL_REPORT_VIEW</code> for reports. Recording, reversing, refunding and exporting are separate, higher-impact permissions. The <a href="#/role-operations">Operations role guide</a> describes the accountant's defaults.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>Students enrolled in the session and term you are billing.</li>
  <li>A fee catalogue for the session.</li>
  <li>Class sections if fees are class-specific.</li>
  <li>Payment settings configured if families will pay online or by bank transfer (currency, transfer details, provider keys).</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/finance-overview.png" alt="Finance workspace showing the shared header and the Fees, Bills, Payments and Financial reports navigation entries">
  <figcaption><strong>Finance workspace.</strong> Finance workspace with the shared header and the four finance screens visible in the sidebar.</figcaption>
</figure>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/workflow-fees">Workflow: billing and collecting fees</a></li>
  <li><a href="#/module-fees">Fees</a> &middot; <a href="#/module-bills">Bills</a> &middot; <a href="#/module-payments">Payments &amp; receipts</a> &middot; <a href="#/module-financial-reports">Financial reports</a> &middot; <a href="#/module-payment-settings">Payment settings</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-fees',
    title: 'Fees',
    group: 'modules',
    order: 17,
    summary: 'The fee catalogue for a session: what is charged, how much, which classes, whether every student must pay it, and which fee category it belongs to.',
    evidence: 'Verified in fees-page.tsx and the setup guide wording',
    body: `
<p class="lead">A fee is a reusable charge, not a bill. You add each charge once per session, say who it applies to, and mark whether it is compulsory. Bills are generated from this catalogue.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Finance</strong></td><td>Fees</td><td><code>/{schoolSlug}/finance/fees</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu requires <code>FEE_STRUCTURE_VIEW</code>. Creating, editing and deleting use <code>FEE_STRUCTURE_MANAGE</code>; individual fee actions may also check <code>FEE_CREATE</code>, <code>FEE_UPDATE</code> and <code>FEE_DELETE</code>.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>An academic session. The catalogue is per session, so last year's fees do not silently apply to this year.</li>
  <li>Classes if a fee applies to only one class.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Session context</strong> decides which catalogue you are viewing.</li>
  <li><strong>Add fee</strong> creates a charge.</li>
  <li><strong>Rows</strong> show the fee name, amount, class scope, category and whether it is compulsory.</li>
  <li><strong>Empty state</strong> means the session has no fees yet; it is not a permission failure.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/finance-fees.png" alt="Fees catalogue showing six active fee charges for demo class sections">
  <figcaption><strong>Fees catalogue.</strong> Fees catalogue showing six active fee charges for demo class sections.</figcaption>
</figure>

<h2 id="operations">Operations</h2>
<h3 id="add">Add a fee</h3>
<ol class="steps">
  <li><strong>Choose Add fee.</strong></li>
  <li><strong>Name the charge.</strong><p>Use the wording that will appear on a bill, such as Tuition &mdash; First term.</p></li>
  <li><strong>Set the amount.</strong><p>Use the school's currency. Do not include symbols in the amount field unless the field asks for them.</p></li>
  <li><strong>Choose the fee category.</strong><p><strong>School fees</strong> or <strong>Other fees</strong>. The report-card fee-clearance policy uses this category to decide whether a parent may open a finalized report card.</p></li>
  <li><strong>Choose the class scope.</strong><p>Apply to every class, or choose one class when the charge only applies there.</p></li>
  <li><strong>Mark it compulsory if every eligible student's bill should include it.</strong><p>Optional fees are not added by mass billing.</p></li>
  <li><strong>Save.</strong><p>The fee is now available when bills are generated.</p></li>
</ol>

<h3 id="edit">Edit a fee</h3>
<p>Editing changes the catalogue. Bills already generated keep the amount they were created with; they are a snapshot. If a wrong fee has already been billed, correct the bills or issue an adjustment rather than assuming the edit flows backwards.</p>

<h3 id="delete">Delete a fee</h3>
<p>Deleting removes the charge from future billing. Bills that already include it are historical records. If the fee was simply not needed this term, consider leaving it and regenerating nothing rather than deleting evidence.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Name</td><td>Yes</td><td>Shown on bills and receipts.</td></tr>
    <tr><td>Amount</td><td>Yes</td><td>Must be a positive amount in the school's currency.</td></tr>
    <tr><td>Fee category</td><td>Yes</td><td><code>SCHOOL_FEES</code> or <code>OTHER_FEES</code>; used by the report-card fee-clearance policy.</td></tr>
    <tr><td>Class scope</td><td>Yes</td><td>Every class or one class.</td></tr>
    <tr><td>Compulsory</td><td>Yes</td><td>Controls whether mass billing includes the fee.</td></tr>
    <tr><td>Session</td><td>Yes</td><td>Fees belong to the selected session.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Adding a fee after bills were generated does not update those bills.</li>
  <li>Changing an amount does not rewrite issued bills.</li>
  <li>Compulsory means "include by default", not "impossible to waive". Waivers and adjustments belong to the billing/payment process.</li>
  <li>The category feeds the report-card fee-clearance policy. See <a href="#/module-report-cards">Report cards</a> before changing a long-standing fee to a different category.</li>
  <li>Changes are recorded in audit history.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-bills">Bills</a> &middot; <a href="#/workflow-fees">Workflow: billing and collecting fees</a> &middot; <a href="#/role-operations">Operations role guide</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-bills',
    title: 'Bills',
    group: 'modules',
    order: 18,
    summary: 'Generate and inspect student bills for a session and term, collect online/manual payments, and track balances.',
    evidence: 'Verified in bills-page.tsx, student-picker.tsx, payment-settings.ts and billing/payment flow',
    body: `
<p class="lead">A bill is what a student owes for a session and term. Bills are generated from compulsory fees in the catalogue and then behave as fixed records: a later fee edit does not silently rewrite them.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Finance</strong></td><td>Bills</td><td><code>/{schoolSlug}/finance/bills</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu requires <code>FEE_VIEW</code>. Generating bills depends on the finance management permissions used by the page. Online payment uses the payment flow, and manual transfer submission is available to parent/guardian bill payers when the school has manual bank payment enabled in <a href="#/module-payment-settings">Payment settings</a>.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>Enrolled students in the session and term.</li>
  <li>At least one compulsory fee in the catalogue for the session.</li>
  <li>The correct session and term selected. Bills are per session and term.</li>
  <li>For online checkout or bank transfer, configure <a href="#/module-payment-settings">Payment settings</a> (currency, provider keys, and/or transfer details).</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Staff filters</strong> (staff view) narrow the student picker by Session, Term, Class and Class section. Changing a filter clears the selected student and any selected amounts.</li>
  <li><strong>Student/child picker</strong> selects whose bills to show. Staff search by name or number; parents choose a linked child.</li>
  <li><strong>Generate bills</strong> applies compulsory fees for the chosen session and term.</li>
  <li><strong>Bill rows</strong> show the fee, category (<strong>School fees</strong> or <strong>Other fees</strong>), amount billed, amount paid, status and balance due. You can tick bills and enter the amount to pay.</li>
  <li><strong>Pay online</strong> starts online checkout for the selected bill amounts.</li>
  <li><strong>Pay by transfer</strong> (parent view, when manual bank payment is enabled) opens receipt upload for the selected amount.</li>
  <li><strong>Back to report card</strong> appears when you arrive from a restricted parent report card.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/finance-bills.png" alt="Bills page showing session and class filters, a selected student, bill totals and unpaid fee lines">
  <figcaption><strong>Bills.</strong> Bills for a selected student with session/class filters, totals and fee lines.</figcaption>
</figure>

<h2 id="generate">Generate bills</h2>
<ol class="steps">
  <li><strong>Choose the session and term.</strong><p>Bills are term-specific. Generating for the wrong term is the most common finance mistake.</p></li>
  <li><strong>Choose Generate bills.</strong><p>The application collects compulsory fees that apply to each student's class.</p></li>
  <li><strong>Read the result.</strong><p>Students who already hold a fee are not charged it twice. A second run is therefore safe but adds only what is missing or newly eligible.</p></li>
  <li><strong>Check a sample of bills.</strong><p>Open two or three students and confirm the amounts match the catalogue and the class scope.</p></li>
</ol>

<div class="callout warning">
  <p class="callout-title">Bills are a snapshot</p>
  <p>If you add a fee after generating, the existing bills do not change. Generate again to add the new compulsory fee. If you change an amount, existing bills keep the old amount by design.</p>
</div>

<h2 id="inspect">Inspect a bill</h2>
<p>Select a student to see their bills, billed/paid/balance totals, and each fee line. This is the right place to answer a parent's question about what they are being charged for. Do not reconstruct a bill from memory or from the fee catalogue alone.</p>

<h2 id="manual-transfer">Pay by bank transfer (manual proof)</h2>
<p>When manual bank payment is enabled, parents see the school's transfer details on Bills and can submit proof after paying.</p>
<ol class="steps">
  <li><strong>Review the transfer details.</strong><p>The card shows the school's transfer details/instructions exactly as configured in Payment settings.</p></li>
  <li><strong>Select the bill(s) and amount.</strong><p>Tick the bill you are paying and confirm the amount.</p></li>
  <li><strong>Choose Pay by transfer.</strong><p>Enter the transfer reference (bank reference or teller number) and upload the receipt (PDF or image, up to 5 MB).</p></li>
  <li><strong>Submit receipt.</strong><p>The payment is submitted for school verification. It does not count as settled until an accountant verifies it in <a href="#/module-payments">Payments &amp; receipts</a>.</p></li>
</ol>
<div class="callout">
  <p><strong>Manual submission limit.</strong> If more than one bill is selected, the manual receipt submission uses the first selected bill. Submit separate proofs when paying multiple bills separately.</p>
</div>

<h2 id="report-card">Report-card pay and return</h2>
<p>If a parent reached Bills from a restricted report card, the page preselects the blocking bill balances and carries the student and term in the address. After an online payment, it can verify the <code>reference</code>/<code>trxref</code> against the payment gateway, show a pending, confirmed or not-completed banner, and offer <strong>View report card</strong> or <strong>Back to report card</strong> when verification succeeds. This does not override the policy: the report card becomes available only when the fee-clearance conditions are satisfied.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Session / Term</td><td>Yes</td><td>Determines the catalogue and the bills shown. Bills belong to a term.</td></tr>
    <tr><td>Class / Class section</td><td>No</td><td>Staff filters for narrowing the student picker.</td></tr>
    <tr><td>Student</td><td>Yes to view bills</td><td>Only enrolled students should be billed.</td></tr>
    <tr><td>Amount to pay</td><td>When paying</td><td>Cannot be negative or greater than the bill balance due.</td></tr>
    <tr><td>Transfer reference</td><td>For manual transfer</td><td>Bank reference or teller number.</td></tr>
    <tr><td>Receipt file</td><td>For manual transfer</td><td>PDF or image, up to 5 MB.</td></tr>
  </tbody>
</table>
</div>

<h2 id="states">States and side effects</h2>
<ul>
  <li><strong>Unpaid</strong>, <strong>partly paid</strong> and <strong>paid</strong> are derived from payments, not typed in by hand.</li>
  <li>Online payments are verified through the payment gateway; manual transfer proofs stay pending until reviewed.</li>
  <li>Payments are recorded on the Payments screen; a bill is never marked paid by editing it.</li>
  <li>Reversing a payment can reopen a balance. Check the bill after any reversal or refund.</li>
  <li>A verified payment can restore a parent's report-card access when the fee-clearance policy allows it; the parent still needs to refresh or follow the return link.</li>
  <li>Bill generation is recorded in audit history.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-payments">Payments &amp; receipts</a> &middot; <a href="#/module-fees">Fees</a> &middot; <a href="#/module-payment-settings">Payment settings</a> &middot; <a href="#/workflow-fees">Workflow: billing and collecting fees</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-payments',
    title: 'Payments & receipts',
    group: 'modules',
    order: 19,
    summary: 'Record, verify, reject, reverse and refund payments, review uploaded transfer proofs, and print receipts.',
    evidence: 'Verified in payments-page.tsx, bills-page.tsx, receipt actions and checkout/manual-payment flow',
    body: `
<p class="lead">Payments settle bills. Manual payments are recorded by staff; bank-transfer proofs can be submitted by parents from Bills; online payments arrive through checkout. Every payment can produce a receipt, and mistakes are corrected by reversal or refund rather than deletion.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Finance</strong></td><td>Payments &amp; receipts</td><td><code>/{schoolSlug}/finance/payments</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>View payments</td><td><code>PAYMENT_VIEW</code></td></tr>
    <tr><td>Record a payment</td><td><code>PAYMENT_RECORD</code></td></tr>
    <tr><td>Change / verify / reject a pending manual payment</td><td><code>PAYMENT_UPDATE</code></td></tr>
    <tr><td>Reverse a payment</td><td><code>PAYMENT_REVERSE</code></td></tr>
    <tr><td>Refund a payment</td><td><code>PAYMENT_REFUND</code></td></tr>
    <tr><td>View, generate or print receipts</td><td><code>RECEIPT_VIEW</code>, <code>RECEIPT_GENERATE</code>, <code>RECEIPT_PRINT</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>A student with a bill for the relevant session and term.</li>
  <li>A payment method the school recognises, such as cash, transfer or online checkout.</li>
  <li>For online payment or parent bank-transfer instructions, configure <a href="#/module-payment-settings">Payment settings</a>.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Search and filters</strong> find transactions by payment reference, student, and status. The list can be sorted by newest/oldest, highest/lowest amount, or status.</li>
  <li><strong>Record payment</strong> captures a manual payment against a student's bill.</li>
  <li><strong>Row menu</strong> offers actions your permissions allow: view receipt, view uploaded proof, verify/reject pending payments, reverse, or refund.</li>
  <li><strong>Manual transfer proofs</strong> submitted from Bills appear as payments awaiting review. Verify them only after confirming the transfer.</li>
  <li><strong>Online payments</strong> start from the bill view and return to the same records once settled.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/finance-payments.png" alt="Payments list showing status filters, sorting and the payment row action menu">
  <figcaption><strong>Payments.</strong> Payments list with filters, sorting and row actions for receipts and review.</figcaption>
</figure>

<h2 id="record">Record a payment</h2>
<ol class="steps">
  <li><strong>Choose Record payment.</strong></li>
  <li><strong>Find the student.</strong><p>Select the student and the bill being settled.</p></li>
  <li><strong>Enter the amount and method.</strong><p>The amount cannot exceed the outstanding balance where the screen enforces it. Record the reference the school uses, such as a transfer reference.</p></li>
  <li><strong>Set the payment date.</strong><p>Use the date the money was received, not the date you are typing it.</p></li>
  <li><strong>Save.</strong><p>The bill balance changes immediately and the payment appears in the list.</p></li>
  <li><strong>Print the receipt.</strong><p>With <code>RECEIPT_PRINT</code>, print or save the receipt for the payer.</p></li>
</ol>

<h2 id="verify">Verify or reject a pending payment</h2>
<p>Pending payments include online checkout payments and manual bank-transfer proofs submitted from Bills.</p>
<ul>
  <li><strong>View uploaded proof</strong> opens the receipt/proof file the parent uploaded (when present).</li>
  <li><strong>Verify payment</strong> confirms a pending payment. For manual transfers, add a short note describing how you confirmed it (for example, bank statement match).</li>
  <li><strong>Reject payment</strong> records the payment as rejected with a reason. Rejected manual payments do not count toward the bill.</li>
  <li>Do not record a duplicate manual payment to compensate for a failed or unverified online payment; investigate the reference and provider/bank status first.</li>
</ul>

<h2 id="reverse">Reverse or refund</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Use when</th><th>Effect</th></tr></thead>
  <tbody>
    <tr><td><strong>Reverse</strong></td><td>The payment should never have been recorded, for example a duplicate entry.</td><td>Undoes the allocation and reopens the balance. A reason is required and recorded.</td></tr>
    <tr><td><strong>Refund</strong></td><td>Money was genuinely received and must be returned to the payer.</td><td>Records the return separately, preserving the original payment history.</td></tr>
  </tbody>
</table>
</div>
<p>Neither action deletes the transaction. This is deliberate: a parent, an auditor and the school all need to see what happened.</p>

<h2 id="receipts">Receipts</h2>
<p>A receipt belongs to a recorded payment. Generating a receipt for a payment that does not exist, or editing a receipt to show a different amount, is not supported. Reprinting an existing receipt is.</p>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Student / bill</td><td>Yes</td><td>The payment must be allocated to a real outstanding balance.</td></tr>
    <tr><td>Amount</td><td>Yes</td><td>Positive; cannot exceed the balance where enforced.</td></tr>
    <tr><td>Method</td><td>Yes</td><td>Cash, transfer, card or online, as configured.</td></tr>
    <tr><td>Reference</td><td>Usually</td><td>Bank or provider reference.</td></tr>
    <tr><td>Date</td><td>Yes</td><td>Date received.</td></tr>
    <tr><td>Reason / note</td><td>For verification, rejection, reversal or refund</td><td>Recorded with the action.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Do not reverse a payment to "fix" a wrong amount and then re-record without a note; the audit trail should explain both entries.</li>
  <li>Verify uploaded transfer proofs against the actual bank record before approving them.</li>
  <li>A refunded payment may still appear in collection totals for the period it was received. Read financial reports with that in mind.</li>
  <li>Receipts and uploaded proofs contain personal/financial data. Open or print only what is needed.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-bills">Bills</a> &middot; <a href="#/module-payment-settings">Payment settings</a> &middot; <a href="#/module-financial-reports">Financial reports</a> &middot; <a href="#/workflow-fees">Workflow: billing and collecting fees</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-financial-reports',
    title: 'Financial reports',
    group: 'modules',
    order: 20,
    summary: 'Collection, income and outstanding-balance summaries for the active branch.',
    evidence: 'Verified in reports-page.tsx under finance and the report controls',
    body: `
<p class="lead">Financial reports summarise money already recorded. They do not change bills or payments, and they are not a substitute for reconciling the bank account.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Finance</strong></td><td>Financial reports</td><td><code>/{schoolSlug}/finance/reports</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>Viewing requires <code>FINANCIAL_REPORT_VIEW</code>. Generating and exporting use <code>FINANCIAL_REPORT_GENERATE</code> and <code>FINANCIAL_REPORT_EXPORT</code>. Branch context applies: switch branch to see another campus.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>Bills and payments in the branch for the period you want to understand.</li>
  <li>A clear question before opening the page: collected this term, outstanding by class, or income by method.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Summary figures</strong> show totals for the active branch.</li>
  <li><strong>Breakdowns</strong> group amounts by the dimensions the screen offers, such as class or payment method.</li>
  <li><strong>Export</strong> produces a file for offline analysis where permitted.</li>
  <li><strong>Empty state</strong> means there is nothing recorded for the branch yet, not that money is missing.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/finance-reports.png" alt="Financial reports summary cards for the demo branch, covering all time">
  <figcaption><strong>Financial reports.</strong> Financial reports summary cards for the demo branch, covering all time.</figcaption>
</figure>

<h2 id="use">Using the reports</h2>
<ol class="steps">
  <li><strong>Confirm the branch.</strong><p>Figures are branch-specific. A whole-school total is not shown by adding branches in your head.</p></li>
  <li><strong>Read the headline figures.</strong><p>Compare billed, collected and outstanding. They should reconcile with payments you know about.</p></li>
  <li><strong>Drill into the breakdown.</strong><p>Use the grouping to find a class or method that explains an anomaly.</p></li>
  <li><strong>Reconcile before acting.</strong><p>If a figure looks wrong, check bills and payments for one student before concluding the report is broken.</p></li>
  <li><strong>Export only when needed.</strong><p>Exports are personal financial data; store them securely.</p></li>
</ol>

<h2 id="limits">Limits and cautions</h2>
<ul>
  <li>Reports reflect recorded data. An unrecorded cash payment is invisible.</li>
  <li>Reversals and refunds affect balances but do not erase the original receipt.</li>
  <li>Branch scoping means a whole-school view requires switching branches or exporting each one.</li>
  <li>The screen is a summary, not a statutory account. Use the school's accounting process for filings.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-payments">Payments &amp; receipts</a> &middot; <a href="#/module-bills">Bills</a> &middot; <a href="#/role-operations">Operations role guide</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-communication',
    title: 'Communication overview',
    group: 'modules',
    order: 21,
    summary: 'News, announcements, internal messages, forms and notifications: which channel to use and what each one reaches.',
    evidence: 'Verified across communication pages and navigation rules',
    body: `
<p class="lead">School OS separates communication by intent. News is a published story. An announcement is a broadcast to a chosen audience over email, SMS, WhatsApp or in-app. A message is an internal conversation. A form collects information. A notification is an alert addressed to people or groups.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Communication</strong></td><td>News</td><td><code>/{schoolSlug}/communication/news</code></td></tr>
    <tr><td><strong>Communication</strong></td><td>Announcements</td><td><code>/{schoolSlug}/communication/broadcasts</code></td></tr>
    <tr><td><strong>Communication</strong></td><td>Messages</td><td><code>/{schoolSlug}/communication/messages</code></td></tr>
    <tr><td><strong>Communication</strong></td><td>Forms</td><td><code>/{schoolSlug}/forms</code></td></tr>
    <tr><td><strong>Communication</strong></td><td>Notifications</td><td><code>/{schoolSlug}/notifications</code></td></tr>
  </tbody>
</table>
</div>

<h2 id="choose">Choosing the right channel</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>If you need to&hellip;</th><th>Use</th><th>Why</th></tr></thead>
  <tbody>
    <tr><td>Publish a story or notice that people can read later</td><td><a href="#/module-news">News</a></td><td>Has a draft/published/archived life and stays visible.</td></tr>
    <tr><td>Reach families by email, SMS, WhatsApp or in-app</td><td><a href="#/module-announcements">Announcements</a></td><td>Multi-channel broadcast with delivery tracking.</td></tr>
    <tr><td>Write to a colleague inside the application</td><td><a href="#/module-messages">Messages</a></td><td>Internal, not a public channel.</td></tr>
    <tr><td>Collect permissions, choices or details</td><td><a href="#/module-forms">Forms</a></td><td>Structured fields and submissions.</td></tr>
    <tr><td>Alert specific people or groups</td><td><a href="#/module-notifications">Notifications</a></td><td>Targeted in-app alerts.</td></tr>
  </tbody>
</table>
</div>

<h2 id="rules">Rules that apply across channels</h2>
<ul>
  <li><strong>Audience accuracy matters more than wording.</strong> Check the class, branch and role selection before sending.</li>
  <li><strong>Published is public to the intended audience.</strong> There is no undo for a sent email or SMS; test with a draft and a small audience where the screen allows it.</li>
  <li><strong>Channels depend on configuration.</strong> SMS, WhatsApp and email require provider setup by the school. If a channel is unavailable, do not promise it to families.</li>
  <li><strong>Attachments and personal data</strong> should be limited to what the audience needs.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/communication-navigation.png" alt="Application sidebar with the Communication group expanded showing News, Announcements, Messages, Forms and Notifications">
  <figcaption><strong>Communication navigation.</strong> Communication navigation with all five entries visible together.</figcaption>
</figure>

<h2 id="access">Access requirements</h2>
<p>Each screen has separate permissions: <code>ANNOUNCEMENT_VIEW</code> for News, <code>NOTIFICATION_VIEW</code> plus an announcement permission for Announcements, <code>MESSAGE_VIEW</code> for Messages, <code>FORM_VIEW</code> or <code>FORM_SUBMIT</code> for Forms, and <code>NOTIFICATION_VIEW</code> for Notifications. Sending and publishing are separate permissions.</p>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-news">News</a> &middot; <a href="#/module-announcements">Announcements</a> &middot; <a href="#/module-messages">Messages</a> &middot; <a href="#/module-forms">Forms</a> &middot; <a href="#/module-notifications">Notifications</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-news',
    title: 'News',
    group: 'modules',
    order: 22,
    summary: 'Write a post for Everyone or a chosen audience, save it as a draft, then publish it; news sends no email or SMS.',
    evidence: 'Verified in news-page.tsx, its exact field labels and navigation purpose text',
    body: `
<p class="lead">News is the school's noticeboard. A post starts as a draft, becomes visible when published, and can be archived when it is no longer current. The mobile app shows the same posts under News.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Communication</strong></td><td>News</td><td><code>/{schoolSlug}/communication/news</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>Viewing requires <code>ANNOUNCEMENT_VIEW</code>. Creating, editing, deleting and publishing use <code>ANNOUNCEMENT_CREATE</code>, <code>ANNOUNCEMENT_UPDATE</code>, <code>ANNOUNCEMENT_DELETE</code> and <code>ANNOUNCEMENT_PUBLISH</code>.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>Nothing beyond the permission and an active branch.</li>
  <li>Images used in a post should already exist under <a href="#/module-files">Files</a> where the school centralises media.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>List</strong> shows posts with their status and date, with filters <strong>All</strong>, <strong>Drafts</strong>, <strong>Published</strong> and <strong>Archived</strong>.</li>
  <li><strong>Statuses</strong> are <strong>Draft</strong>, <strong>Published</strong> and <strong>Archived</strong>.</li>
  <li>The composer asks <strong>Who is it for?</strong> with <strong>Everyone</strong> as the default choice, plus <strong>Title</strong> and <strong>Post</strong>. Save the post as a draft first, review it, then publish.</li>
  <li><strong>Actions</strong> depend on permission and status: <strong>Edit</strong> a draft, <strong>Publish</strong> it, <strong>Archive</strong> a published post.</li>
  <li><strong>Empty state</strong> distinguishes no posts from no matches.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/news-list.png" alt="News list showing school posts and their publication statuses">
  <figcaption>News list showing school posts and their publication statuses.</figcaption>
</figure>
</div>

<h2 id="operations">Operations</h2>
<h3 id="write">Write a post</h3>
<ol class="steps">
  <li><strong>Choose New post.</strong></li>
  <li><strong>Add a clear Title.</strong><p>The title is what people scan first.</p></li>
  <li><strong>Write the Post.</strong><p>Lead with the action the reader must take, then the detail. Avoid unexplained acronyms.</p></li>
  <li><strong>Set Who is it for?</strong><p>Leave it as <strong>Everyone</strong> for the whole school, or pick an audience from the list.</p></li>
  <li><strong>Save as a draft.</strong><p>Drafts are not visible to families.</p></li>
  <li><strong>Review, then publish.</strong><p>Publishing makes the post visible in the web and mobile apps. Check names, dates and amounts before publishing.</p></li>
</ol>

<h3 id="archive">Archive a post</h3>
<p>Archiving removes the post from the current noticeboard without deleting the record. Use it for time-bound notices instead of deleting history.</p>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>Publishing is visible immediately to the audience. Proofread before publishing, not after.</li>
  <li>A news post is not a broadcast: it does not send email, SMS or WhatsApp. A published post is read in the web and mobile apps. Use <a href="#/module-announcements">Announcements</a> when the message must reach people who do not open the app.</li>
  <li>Deleting a published post removes it from the record; archiving is usually the better choice.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-announcements">Announcements</a> &middot; <a href="#/module-files">Files</a> &middot; <a href="#/role-operations">Operations role guide</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-announcements',
    title: 'Announcements',
    group: 'modules',
    order: 23,
    summary: 'Send a message to a chosen audience by email, SMS, WhatsApp or in the app, and track the background worker’s delivery status.',
    evidence: 'Verified in broadcasts-page.tsx, broadcast-model.ts, AnnouncementWorker.java and V40',
    body: `
<p class="lead">An announcement is a broadcast. It is composed once, sent to a defined audience, and tracked per channel. Unlike News, it is designed to reach people who are not looking at the app.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Communication</strong></td><td>Announcements</td><td><code>/{schoolSlug}/communication/broadcasts</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>The menu requires <code>NOTIFICATION_VIEW</code> plus one of <code>ANNOUNCEMENT_VIEW</code> or <code>ANNOUNCEMENT_PUBLISH</code>. Creating and publishing use the announcement permissions; delivery management depends on <code>NOTIFICATION_MANAGE</code>.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>Recipients must have valid email addresses or phone numbers in their records.</li>
  <li>Email, SMS and WhatsApp channels require provider configuration by the school. If a channel is not configured, it cannot deliver.</li>
  <li>Attachments, where used, must be within the size and count limits.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Composer</strong> chooses audience, channels, subject and body.</li>
  <li><strong>Audience</strong> is the most important field. A broadcast sent to the wrong group cannot be recalled.</li>
  <li><strong>Channels</strong> are Email, SMS, WhatsApp and <strong>In the app</strong>, or <strong>Every channel</strong>.</li>
  <li><strong>Status</strong> is shown as a badge with the exact labels below. The list filters are <strong>All</strong>, <strong>Drafts</strong>, <strong>Scheduled</strong>, <strong>Queued</strong>, <strong>Delivered</strong> and <strong>Failed</strong>; the list refreshes on demand with <strong>Refresh</strong>, while an open in-flight broadcast polls every five seconds.</li>
  <li><strong>Retry</strong> is available for <strong>Failed</strong> and <strong>Partly failed</strong> broadcasts and only retries recipients whose delivery is not yet sent.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/announcements-compose.png" alt="Announcement composer showing the audience selector and channel choices">
  <figcaption><strong>Announcement composer.</strong> Announcement composer with audience and channel choices.</figcaption>
</figure>

<h2 id="statuses">Statuses</h2>
<p>The badge label on screen differs from the stored code. This table shows both.</p>
<div class="table-wrap">
<table>
  <thead><tr><th>Stored code</th><th>UI label</th><th>Meaning</th></tr></thead>
  <tbody>
    <tr><td><code>DRAFT</code></td><td><strong>Draft</strong></td><td>Saved, not sent; the only state that can be edited or deleted.</td></tr>
    <tr><td><code>SCHEDULED</code></td><td><strong>Scheduled</strong></td><td>Will be sent at the chosen time.</td></tr>
    <tr><td><code>PENDING</code></td><td><strong>Queued</strong></td><td>Waiting for the worker to claim it.</td></tr>
    <tr><td><code>PROCESSING</code></td><td><strong>Sending</strong></td><td>Delivery is under way.</td></tr>
    <tr><td><code>COMPLETED</code></td><td><strong>Delivered</strong></td><td>Delivery finished for the audience.</td></tr>
    <tr><td><code>PARTIALLY_FAILED</code></td><td><strong>Partly failed</strong></td><td>Some recipients or channels failed; review the delivery list.</td></tr>
    <tr><td><code>FAILED</code></td><td><strong>Failed</strong></td><td>Delivery did not succeed. Check channel configuration and recipient data.</td></tr>
  </tbody>
</table>
</div>

<h2 id="worker">The background worker</h2>
<p>Delivery is not done by the browser. A Spring component, <code>AnnouncementWorker</code>, starts with the application and polls for due broadcasts. It atomically claims the next <strong>Pending</strong> broadcast (marked <strong>Sending</strong> while it runs), delivers every recipient not yet sent, then finishes it as <strong>Delivered</strong>, <strong>Partly failed</strong> or <strong>Failed</strong>. If some deliveries fail, the broadcast goes back to <strong>Queued</strong> with a back-off until it succeeds or its attempts run out. A separate recovery pass reclaims expired claims so a worker that stopped mid-broadcast does not strand it.</p>
<p>The worker uses its own small scheduler so a long broadcast cannot block other scheduled jobs. Source defaults are enabled, a five-second poll, a 60-second recovery pass and a batch of ten broadcasts per poll; these are deployment settings, so the running values are not claimed here. The lifecycle and per-recipient delivery ledger come from <code>V40</code>, and the worker code is in the API's <code>common/notification</code> package.</p>
<div class="callout note">
  <p class="callout-title">What this means on screen</p>
  <p>A newly sent broadcast can stay <strong>Queued</strong> until the next poll, and an open detail view refreshes its status automatically while it is live. If nothing moves, check the channel configuration and the worker settings on the server before resending.</p>
</div>

<h2 id="send">Send an announcement</h2>
<ol class="steps">
  <li><strong>Start a new announcement.</strong></li>
  <li><strong>Choose the audience precisely.</strong><p>Select the classes, branches or groups that should receive it. Read the selection back before continuing.</p></li>
  <li><strong>Choose channels.</strong><p>Use only channels the school has configured. In-app alone will not reach a parent who never signs in.</p></li>
  <li><strong>Write the subject and body.</strong><p>Put the action and deadline in the first two lines. SMS is short; do not assume the whole text will arrive in one segment.</p></li>
  <li><strong>Add attachments if necessary.</strong><p>Up to five attachments, each up to 10 MB. Attach only what the audience needs.</p></li>
  <li><strong>Save as draft and review.</strong><p>Check the audience, channels, spelling and links.</p></li>
  <li><strong>Send or schedule.</strong><p>Sending starts delivery. Scheduling holds it until the chosen time.</p></li>
  <li><strong>Track delivery.</strong><p>Open the announcement and read the status and delivery list. For <strong>Failed</strong> or <strong>Partly failed</strong>, choose <strong>Retry</strong>; the screen confirms that only people who have not received it yet are retried.</p></li>
</ol>

<h2 id="fields">Fields and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Field</th><th>Required</th><th>Notes</th></tr></thead>
  <tbody>
    <tr><td>Audience</td><td>Yes</td><td>Cannot be empty. A wrong audience is the costliest mistake on this screen.</td></tr>
    <tr><td>Channels</td><td>Yes</td><td>At least one configured channel.</td></tr>
    <tr><td>Subject</td><td>For email</td><td>Short and specific.</td></tr>
    <tr><td>Body</td><td>Yes</td><td>Plan for the shortest channel you selected.</td></tr>
    <tr><td>Schedule time</td><td>For scheduled</td><td>Must be in the future.</td></tr>
    <tr><td>Attachments</td><td>Optional</td><td>Maximum five files, 10 MB each.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>There is no recall for a delivered email or SMS. Review before sending.</li>
  <li><strong>Retry</strong> is limited to <strong>Failed</strong> and <strong>Partly failed</strong> broadcasts. The delivery ledger prevents messages being sent twice: a retry touches only deliveries that are not yet <code>SENT</code>. Do not create a second broadcast as a workaround.</li>
  <li>If delivery fails for everyone, suspect provider configuration before recipient data.</li>
  <li>If a broadcast stays <strong>Queued</strong> or <strong>Sending</strong>, the worker may not have claimed it yet or a claim may be recovering. Wait for the next pass before escalating.</li>
  <li>Announcements are recorded in audit history, including who sent them.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-news">News</a> &middot; <a href="#/module-notifications">Notifications</a> &middot; <a href="#/module-messages">Messages</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-messages',
    title: 'Messages',
    group: 'modules',
    order: 24,
    summary: 'Internal messages between people who already have accounts in the school.',
    evidence: 'Verified in messages-page.tsx',
    body: `
<p class="lead">Messages are for communication inside School OS. They are not email or SMS, and they do not reach a guardian who has no account. Use announcements for families who may never sign in.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Communication</strong></td><td>Messages</td><td><code>/{schoolSlug}/communication/messages</code></td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>Reading requires <code>MESSAGE_VIEW</code>; sending requires <code>MESSAGE_SEND</code>. Recipients must be users in the school.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>The recipient must have an active account. Creating a parent record alone is not enough.</li>
  <li>The sender must be able to see the recipient in the directory allowed by their scope.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Conversation list</strong> shows recent threads.</li>
  <li><strong>Thread view</strong> shows messages in order.</li>
  <li><strong>Compose</strong> starts a new thread to one or more people.</li>
  <li><strong>Empty state</strong> appears when there are no conversations yet.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/messages-thread.png" alt="Internal messages list showing three real messages with recipients and timestamps">
  <figcaption><strong>Messages list.</strong> Internal messages list showing three messages with recipients and timestamps.</figcaption>
</figure>

<h2 id="operations">Operations</h2>
<ol class="steps">
  <li><strong>Choose compose.</strong></li>
  <li><strong>Select recipients.</strong><p>Only people you can see in the directory are offered. If a colleague is missing, the cause is usually their account or your scope, not the message screen.</p></li>
  <li><strong>Write and send.</strong><p>The message appears in the thread immediately.</p></li>
  <li><strong>Reply in the thread.</strong><p>Replies stay attached to the original context.</p></li>
</ol>

<h2 id="limits">Limits</h2>
<ul>
  <li>Messages do not send email or SMS and do not create notifications unless the recipient checks the app.</li>
  <li>They are not a record of parental consent. Use <a href="#/module-forms">Forms</a> and <a href="#/module-legal-security">Legal agreements</a> for that.</li>
  <li>Message content is visible to the school's administrators as part of the system record. Do not use messages for secrets.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-announcements">Announcements</a> &middot; <a href="#/module-notifications">Notifications</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-forms',
    title: 'Forms',
    group: 'modules',
    order: 25,
    summary: 'Build forms and surveys, publish them, collect submissions, and share a public link when the school allows it.',
    evidence: 'Verified in forms-page.tsx, form-builder-page.tsx, form-fill-page.tsx, public-form-fill-page.tsx, submissions-page.tsx, schedule-public-settings-page.tsx and form permissions',
    body: `
<p class="lead">Forms collect structured information: consent, trip details, surveys or requests. A form is built from fields, published to make it available, and then answered. Submissions are reviewed separately from the form definition.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody>
    <tr><td><strong>Communication</strong></td><td>Forms</td><td><code>/{schoolSlug}/forms</code></td></tr>
    <tr><td><strong>Communication</strong></td><td>Form builder</td><td><code>/{schoolSlug}/forms/{formId}</code></td></tr>
    <tr><td><strong>Communication</strong></td><td>Fill a form</td><td><code>/{schoolSlug}/forms/{formId}/fill</code></td></tr>
    <tr><td><strong>Communication</strong></td><td>Submissions</td><td><code>/{schoolSlug}/forms/{formId}/submissions</code></td></tr>
    <tr><td><strong>Public</strong></td><td>Public form</td><td><code>/{schoolSlug}/public/forms/{formId}</code> (optional <code>?branchId=...</code>)</td></tr>
  </tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Action</th><th>Permission</th></tr></thead>
  <tbody>
    <tr><td>See the Forms list</td><td><code>FORM_VIEW</code> or <code>FORM_SUBMIT</code></td></tr>
    <tr><td>Open the builder</td><td><code>FORM_VIEW</code></td></tr>
    <tr><td>Create, edit or archive</td><td><code>FORM_CREATE</code>, <code>FORM_UPDATE</code>, <code>FORM_DELETE</code> (the last is labelled Archive Forms)</td></tr>
    <tr><td>Publish</td><td><code>FORM_PUBLISH</code></td></tr>
    <tr><td>Submit an answer</td><td><code>FORM_SUBMIT</code></td></tr>
    <tr><td>View or export submissions</td><td><code>FORM_SUBMISSION_VIEW</code>, <code>FORM_SUBMISSION_EXPORT</code></td></tr>
    <tr><td>See sensitive fields</td><td><code>FORM_SENSITIVE_VIEW</code></td></tr>
    <tr><td>Allow public form access</td><td><code>FORM_MANAGE_PUBLIC_ACCESS</code> in <a href="#/module-public-schedule-access">Public schedule access</a></td></tr>
  </tbody>
</table>
</div>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>A form with at least one active field before it can be published.</li>
  <li>An audience: the people who should fill it in need access to the form and, where relevant, to the fill link.</li>
  <li>For public sharing, turn on <strong>Allow public form access</strong> in <a href="#/module-public-schedule-access">Public schedule access</a>. Publishing a form does not make it public by itself.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Forms list</strong> shows drafts, published forms and archived forms. The row menu can copy a public form link.</li>
  <li><strong>Builder</strong> adds, edits, reorders and hides fields, with a live preview.</li>
  <li><strong>Fill view</strong> is the signed-in respondent's form. It validates required fields before submitting.</li>
  <li><strong>Public form</strong> is the shared-link view. It is available only when public form access is enabled and the form is published/open.</li>
  <li><strong>Submissions</strong> lists responses for review and export.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/forms-builder.png" alt="Archived form detail showing its fields and live preview">
  <figcaption><strong>Form detail and preview.</strong> Archived form detail with its fields and live preview.</figcaption>
</figure>

<h2 id="build">Build and publish a form</h2>
<ol class="steps">
  <li><strong>Create a form.</strong><p>Give it a title that states the purpose, and a short description with the deadline.</p></li>
  <li><strong>Add fields.</strong><p>Choose the field type, label and whether it is required. Mark sensitive fields as sensitive where the builder offers it.</p></li>
  <li><strong>Order the questions.</strong><p>Ask for identity or class first, then the information you need. Keep it as short as the purpose allows.</p></li>
  <li><strong>Preview.</strong><p>Read it as a parent would. Check required markers and help text.</p></li>
  <li><strong>Publish.</strong><p>Publishing requires at least one active field. A published form becomes available to respondents.</p></li>
  <li><strong>Share or announce it.</strong><p>Use <a href="#/module-announcements">Announcements</a> if people need to be told the form exists. For a public link, enable public form access first, then use <strong>Copy public link</strong> from the Forms list.</p></li>
</ol>

<h2 id="fill">Fill a form</h2>
<ol class="steps">
  <li><strong>Open Forms.</strong><p>Published forms you can answer are listed.</p></li>
  <li><strong>Choose the form.</strong><p>Read the description and deadline before starting.</p></li>
  <li><strong>Complete the required fields.</strong><p>The form will not submit while a required field is empty or invalid.</p></li>
  <li><strong>Submit.</strong><p>A confirmation appears. If you need to change an answer later, contact the school unless the form allows resubmission.</p></li>
</ol>

<h2 id="public">Public form link</h2>
<p>A public form uses a shared link instead of the signed-in Forms list. Public access is controlled from <a href="#/module-public-schedule-access">Public schedule access</a> and is separate from publishing.</p>
<ul>
  <li><strong>When it works:</strong> public form access is enabled for the branch, and the form is published/open.</li>
  <li><strong>Multiple submissions:</strong> if the form does not allow multiple submissions, the public page can be viewed but submitting requires sign-in.</li>
  <li><strong>Unavailable forms:</strong> private, closed, or not-yet-published forms show that the form is not available.</li>
  <li><strong>Branch context:</strong> copied public links can include <code>branchId</code> so the link opens the correct branch form.</li>
</ul>

<h2 id="submissions">Review submissions</h2>
<p>Open submissions for a form to read responses. Export where permitted. Sensitive fields may be masked unless you hold <code>FORM_SENSITIVE_VIEW</code>; this is deliberate, not a bug. Do not copy submission data into chat or email.</p>

<h2 id="states">States and validation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>State</th><th>Meaning</th><th>Effect</th></tr></thead>
  <tbody>
    <tr><td><strong>Draft</strong></td><td>Not published.</td><td>Respondents cannot see it.</td></tr>
    <tr><td><strong>Published</strong></td><td>Open for responses.</td><td>Accepting submissions.</td></tr>
    <tr><td><strong>Closed</strong></td><td>No longer accepting responses.</td><td>Existing submissions remain.</td></tr>
    <tr><td><strong>Archived</strong></td><td>Retired and read-only.</td><td>Kept for history.</td></tr>
  </tbody>
</table>
</div>

<h2 id="cautions">Cautions</h2>
<ul>
  <li>A form cannot be published with no active fields.</li>
  <li>Editing a published form changes what later respondents see; earlier submissions keep the answers they were given.</li>
  <li>Archiving is not deletion. Submissions remain part of the record.</li>
  <li>Public visibility is separate from publishing. Turning public form access off takes effect immediately.</li>
  <li>Forms are not a payment channel; use <a href="#/module-payments">Payments &amp; receipts</a> for money.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-custom-fields">Custom fields</a> &middot; <a href="#/module-announcements">Announcements</a> &middot; <a href="#/module-public-schedule-access">Public schedule access</a> &middot; <a href="#/role-family">Family &amp; learner guide</a></li>
</ul>
`
  });

  DOCS.add({
    slug: 'module-notifications',
    title: 'Notifications',
    group: 'modules',
    order: 26,
    summary: 'Your in-app alerts, and the alerts you can send to a group.',
    evidence: 'Verified in notifications-page.tsx and NOTIFICATION_* permissions',
    body: `
<p class="lead">Notifications are short in-app alerts. They are addressed to you personally or to a group you belong to. They are not a broadcast to families; use <a href="#/module-announcements">Announcements</a> for that.</p>

<h2 id="navigation">Navigation</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Group</th><th>Label</th><th>Address</th></tr></thead>
  <tbody><tr><td><strong>Communication</strong></td><td>Notifications</td><td><code>/{schoolSlug}/notifications</code></td></tr>
  <tr><td><strong>Top bar</strong></td><td>Bell</td><td>Opens the same alerts</td></tr></tbody>
</table>
</div>

<h2 id="access">Access requirements</h2>
<p>Reading requires <code>NOTIFICATION_VIEW</code>. Sending requires <code>NOTIFICATION_SEND</code>. Managing notifications for others requires <code>NOTIFICATION_MANAGE</code>. An additional database code, <code>NOTIFICATION_ADMIN_MANAGE</code>, exists in the migrations but is not part of the frontend catalogue; see <a href="#/about-docs">About this documentation</a>.</p>

<h2 id="prerequisites">Prerequisites</h2>
<ul>
  <li>A signed-in account.</li>
  <li>To send, at least one recipient group or user must exist.</li>
</ul>

<h2 id="understanding">Understanding the page</h2>
<ul>
  <li><strong>Your alerts</strong> lists notifications addressed to you.</li>
  <li><strong>Sent alerts</strong> lists alerts you sent, where permitted.</li>
  <li><strong>Unread state</strong> is shown per alert.</li>
  <li><strong>Empty state</strong> means there are no alerts yet; it is not a failure.</li>
</ul>

<figure>
  <img class="diagram" src="assets/screenshots/notifications-list.png" alt="Notifications page showing school alerts and their read states">
  <figcaption>Notifications list showing school alerts and their read states.</figcaption>
</figure>
</div>

<h2 id="operations">Operations</h2>
<h3 id="read">Read your alerts</h3>
<p>Open the page or the bell. Selecting an alert marks it read and, where the alert references a record, opens that record if you have permission to see it.</p>
<h3 id="send">Send an alert</h3>
<ol class="steps">
  <li><strong>Choose the send action.</strong></li>
  <li><strong>Choose recipients or a group.</strong><p>Keep the audience narrow; notifications are easy to ignore when overused.</p></li>
  <li><strong>Write a short message.</strong><p>State the action and where to go next. Do not put sensitive detail in a notification body.</p></li>
  <li><strong>Send.</strong><p>Recipients see it in the app; no email or SMS is sent.</p></li>
</ol>

<h2 id="limits">Limits</h2>
<ul>
  <li>Notifications do not reach people who never sign in.</li>
  <li>They are not a legal notice or consent record.</li>
  <li>Deleting or editing a sent notification is not a substitute for correcting the underlying record.</li>
</ul>

<h2 id="related">Related</h2>
<ul>
  <li><a href="#/module-announcements">Announcements</a> &middot; <a href="#/module-messages">Messages</a></li>
</ul>
`
  });
})();
