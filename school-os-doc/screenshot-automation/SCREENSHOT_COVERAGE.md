# Screenshot Coverage Report

All paths are relative to `http://localhost:5173/greenfield-academy`. A page is
counted as captured only when the PNG exists, is non-blank and matches a state
verified in the running app.

## Captured scenarios (46)

| ID | Module | Route | File | State shown | Status |
| --- | --- | --- | --- | --- | --- |
| `dashboard-admin` | a | `/` | `dashboard-admin.png` | Owner headline counts, Where to next and Your access here | captured |
| `students-list` | a | `/students` | `students-list.png` | Search, filters and active student rows | captured |
| `parents-list` | a | `/parents` | `parents-list.png` | Parents and guardians list with linked students and the row action menu open | captured |
| `dashboard-parent` | a | `/` | `dashboard-parent.png` | Parent banner, family snapshot, performance summary and child cards | captured |
| `children-list` | a | `/children` | `children-list.png` | Guardian's linked students with class, attendance and fee summaries | captured |
| `child-schedule` | a | `/child-schedule` | `child-schedule.png` | Child schedule with the current session and active term prefilled for one linked child | captured |
| `staff-list` | a | `/staff` | `staff-list.png` | Role badges and row action menu | captured |
| `sessions-terms` | a | `/academics/sessions` | `sessions-terms.png` | Active session with term status and row actions | captured |
| `classes-list` | a | `/academics/classes` | `classes-list.png` | Class rows with capacity, sections and row action menu | captured |
| `classes-sections` | a | `/academics/classes` | `classes-sections.png` | Sections tab for one class, showing capacity and class teacher | captured |
| `subjects-list` | a | `/academics/subjects` | `subjects-list.png` | Subjects list with short codes and the row action menu open | captured |
| `organization-overview` | a | `/organization-overview` | `organization-overview.png` | Whole-school counts, needs attention, campus distribution and quick actions | captured |
| `gate-dashboard` | a | `/gate` | `gate-dashboard.png` | Gate dashboard showing campus presence, recent activity and gate controls | captured |
| `child-safety` | a | `/child-safety` | `child-safety.png` | Child safety & pickup with linked child presence, authorizations and movement timeline | captured |
| `student-id-card-tools` | a | `/students` | `student-id-card-tools.png` | Student detail profile with photo and ID card management tools | captured |
| `timetables-published` | b | `/academics/timetables` | `timetables-published.png` | Published timetable detail with weekly grid and version history | captured |
| `assessments-detail` | b | `/academics/assessments` | `assessments-detail.png` | Published assessment with sessions, candidates and invigilators | captured |
| `calendar-events` | b | `/calendar` | `calendar-events.png` | Calendar showing school events in the current calendar view | captured |
| `my-schedule` | b | `/my-schedule` | `my-schedule.png` | Authenticated teacher weekly schedule grid | captured |
| `attendance-mark` | b | `/attendance` | `attendance-mark.png` | Daily attendance with marked statuses and Save changes | captured |
| `grading-setup` | b | `/grading` | `grading-setup.png` | Assessment setup tab with grade bands and pass mark | captured |
| `report-cards` | b | `/report-cards` | `report-cards.png` | Report cards page showing generated student results and available actions | captured |
| `report-card-designer` | b | `/report-card-designer` | `report-card-designer.png` | Report card designer with template gallery and design controls | captured |
| `assignments-list` | b | `/assignments` | `assignments-list.png` | Assignments list showing status, type, audience and submission progress | captured |
| `finance-overview` | c | `/finance/fees` | `finance-overview.png` | Finance workspace with shared header and finance navigation | captured |
| `finance-fees` | c | `/finance/fees` | `finance-fees.png` | Fees catalogue showing active fee charges | captured |
| `finance-bills` | c | `/finance/bills` | `finance-bills.png` | Bills for one student showing billed, paid and balance totals | captured |
| `finance-payments` | c | `/finance/payments` | `finance-payments.png` | Payment record showing amount, method and allocation | captured |
| `finance-reports` | c | `/finance/reports` | `finance-reports.png` | Financial report with Generate report action | captured |
| `announcements-compose` | c | `/communication/broadcasts` | `announcements-compose.png` | Announcement composer with audience and channel choices | captured |
| `messages-thread` | c | `/communication/messages` | `messages-thread.png` | Internal messages list with recipients and timestamps | captured |
| `forms-builder` | c | `/forms` | `forms-builder.png` | Archived form detail with fields and live preview | captured |
| `news-list` | c | `/communication/news` | `news-list.png` | News list showing school posts and their publication statuses | captured |
| `notifications-list` | c | `/notifications` | `notifications-list.png` | Notifications list showing school alerts and their read states | captured |
| `library-books` | d | `/library` | `library-books.png` | Library Books tab with one available title and Books/Loans/Report tabs | captured |
| `reports-list` | d | `/reports` | `reports-list.png` | Reports list with one ready job and the row action menu | captured |
| `audit-detail` | d | `/audit` | `audit-detail.png` | Audit history with filters and the formatted change detail dialog | captured |
| `access-user-detail` | d | `/admin/users` | `access-user-detail.png` | User detail showing a teacher role assignment scoped to Main Campus | captured |
| `settings-organization` | d | `/admin/organization` | `settings-organization.png` | Organization settings with six tabs and School details form | captured |
| `settings-danger-zone` | d | `/admin/organization` | `settings-danger-zone.png` | Danger zone tab in the school owner context | captured |
| `settings-custom-fields` | d | `/admin/custom-fields` | `settings-custom-fields.png` | Custom fields for Students with two fields and the live preview | captured |
| `files-list` | d | `/files` | `files-list.png` | Files page showing storage usage and uploaded school files | captured |
| `legal-agreements` | d | `/legal` | `legal-agreements.png` | Legal agreements page showing agreement statuses | captured |
| `support-list` | d | `/support` | `support-list.png` | Support tickets page showing ticket statuses and available filters | captured |
| `student-id-card-settings` | d | `/admin/organization` | `student-id-card-settings.png` | Organization Names & documents with student ID card design and report-card signatory controls | captured |
| `subscription-plan` | d | `/subscription` | `subscription-plan.png` | Subscription & limits showing current plan, resource usage and payment history | captured |

## Pending scenarios (0)

No pending screenshot scenarios in this build.

## Module totals

| Module | Captured | Pending | Total |
| --- | ---: | ---: | ---: |
| a People & academics | 15 | 0 | 15 |
| b Teaching & grading | 9 | 0 | 9 |
| c Finance & communication | 10 | 0 | 10 |
| d Admin & tools | 12 | 0 | 12 |
| **Total** | **46** | **0** | **46** |
