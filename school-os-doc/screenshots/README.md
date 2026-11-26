# Screenshot assets — School OS documentation

This folder holds 30 genuine PNG captures from the running School OS application.
They were taken in the `greenfield-academy` demo workspace with the school owner
account and a verified parent session. No mock-up, placeholder image or unrelated
screen was substituted for a real capture.

Owner screenshots were produced by `../screenshot-automation/` using system Chrome
and the real sign-in flow. The two parent screenshots came from a verified parent
smoke session. Caption states in the module articles were checked against the DOM
state visible at capture time; where demo data differed from the original wording,
the caption was corrected rather than the state staged.

## Captured files

- Dashboard: `dashboard-admin.png`, `dashboard-parent.png`
- People: `students-list.png`, `children-list.png`, `staff-list.png`
- Academics: `sessions-terms.png`, `classes-list.png`, `classes-sections.png`,
  `subjects-list.png`, `timetables-published.png`, `assessments-detail.png`
- Teaching: `my-schedule.png`, `attendance-mark.png`, `grading-setup.png`
- Finance: `finance-overview.png`, `finance-fees.png`, `finance-bills.png`,
  `finance-payments.png`, `finance-reports.png`
- Communication: `communication-navigation.png`, `announcements-compose.png`,
  `messages-thread.png`, `forms-builder.png`
- Library and insights: `library-books.png`, `reports-list.png`, `audit-detail.png`
- Administration: `access-user-detail.png`, `settings-organization.png`,
  `settings-danger-zone.png`, `settings-custom-fields.png`

The `#/screenshots` article in the handbook lists the exact state shown by each
file.

## Still pending

Ten module slots remain as `.shot-slot` placeholders because the demo tenant
has no suitable data or the parent-only state was unavailable:

- Parents & guardians list with a linked child
- Calendar with an upcoming closure
- Report cards with generated results
- News list with draft and published posts
- Notifications list
- Files list and storage card
- Legal agreements with statuses
- Support list with statuses
- Assignments list with draft, published and roster states
- Subscription with plan, limits and payment history

The child-schedule state is also unavailable; the *My children and Child schedule*
slot uses `children-list.png` only. No schedule image was fabricated.

## Capture protocol

1. Start the frontend at `http://localhost:5173` and the API at
   `http://localhost:8080`. Use `localhost`, not `127.0.0.1`, for the portal origin.
2. Sign in with a documentation-only account in the target school, branch and role.
3. Prepare a real state that already exists; do not stage fake data purely for a
   screenshot. Capture at desktop width, with browser zoom at 100% and no devtools.
4. Save the PNG here as `<screen>-<scenario>.png`.
5. Replace the `.shot-slot` block in the module article with a figure. Use
   `assets/screenshots/<file>` as the `src`, add meaningful alt text, and make the
   caption state the school, role and visible state.
6. Update the `#/screenshots` article and `DOCUMENTATION_AUDIT.md`.
7. Verify the PNG is non-blank, at a readable width, and legible in print.

## Figure markup

When a real capture exists, replace the pending block with:

```html
<figure>
  <img class="diagram" src="assets/screenshots/students-list.png" alt="Students list showing search, filters and active student rows">
  <figcaption><strong>Students list.</strong> Greenfield Academy students list with the search, filters and active student rows.</figcaption>
</figure>
```

Keep the pending block unchanged when there is no genuine capture:

```html
<div class="shot-slot">
  <div class="shot-slot-inner">
    <span class="shot-slot-icon" aria-hidden="true">…</span>
    <div>
      <p class="shot-title">Screenshot pending: …</p>
      <p>…</p>
    </div>
  </div>
</div>
```
