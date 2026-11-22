# Screenshot Coverage Report

All paths are relative to `http://localhost:5173/greenfield-academy`. A page is
counted as captured only when the PNG exists, is non-blank and matches a state
verified in the running app. States marked `pending` are deliberately excluded
from default capture and validation because the demo tenant has no suitable data.

## Captured scenarios (30)

| ID | Module | Route | File | State shown | Status |
| --- | --- | --- | --- | --- | --- |
| `dashboard-admin` | a | `/` | `dashboard-admin.png` | Owner headline counts, Where to next and Your access here | captured |
| `students-list` | a | `/students` | `students-list.png` | Search, filters and active student rows | captured |
| `dashboard-parent` | a | `/` | `dashboard-parent.png` | Parent banner, family snapshot, performance summary and child cards | captured |
| `children-list` | a | `/children` | `children-list.png` | Guardian's linked students with class, attendance and fee summaries | captured |
| `staff-list` | a | `/staff` | `staff-list.png` | Role badges and row action menu | captured |
| `sessions-terms` | a | `/academics/sessions` | `sessions-terms.png` | Current session, one active term and row action menu | captured |
| `classes-list` | a | `/academics/classes` | `classes-list.png` | Class list with levels | captured |
| `classes-sections` | a | `/academics/classes` | `classes-sections.png` | Sections tab with capacity and class teacher | captured |
| `subjects-list` | a | `/academics/subjects` | `subjects-list.png` | Short codes and row action menu | captured |
| `timetables-published` | b | `/academics/timetables` | `timetables-published.png` | Published version, weekly grid, version history and draft state | captured |
| `assessments-detail` | b | `/academics/assessments` | `assessments-detail.png` | Published session, candidate count, invigilator and version history | captured |
| `my-schedule` | b | `/my-schedule` | `my-schedule.png` | One published lesson and the three tab labels | captured |
| `attendance-mark` | b | `/attendance` | `attendance-mark.png` | JSS 1A register with mixed statuses and Save register | captured |
| `grading-setup` | b | `/grading` | `grading-setup.png` | Assessment setup weights totalling 100% and lock control | captured |
| `finance-overview` | c | `/finance/fees` | `finance-overview.png` | Finance header and the four finance navigation entries | captured |
| `finance-fees` | c | `/finance/fees` | `finance-fees.png` | Six active fee charges | captured |
| `finance-bills` | c | `/finance/bills` | `finance-bills.png` | One student with billed/paid/balance totals and two unpaid lines | captured |
| `finance-payments` | c | `/finance/payments` | `finance-payments.png` | Paid, verified and waiting payments with row action menu | captured |
| `finance-reports` | c | `/finance/reports` | `finance-reports.png` | Summary cards for the demo branch, all time | captured |
| `communication-navigation` | c | `/communication/news` | `communication-navigation.png` | Sidebar group with all five communication entries | captured |
| `announcements-compose` | c | `/communication/broadcasts` | `announcements-compose.png` | Audience selector and channel choices | captured |
| `messages-thread` | c | `/communication/messages` | `messages-thread.png` | Three messages with recipients and timestamps | captured |
| `forms-builder` | c | `/forms` | `forms-builder.png` | Archived form detail with fields and live preview | captured |
| `library-books` | d | `/library` | `library-books.png` | One available title and Books/Loans/Report tabs | captured |
| `reports-list` | d | `/reports` | `reports-list.png` | One ready job and row action menu | captured |
| `audit-detail` | d | `/audit` | `audit-detail.png` | Filters and formatted change detail dialog | captured |
| `access-user-detail` | d | `/admin/users` | `access-user-detail.png` | Teacher assignment scoped to Main Campus | captured |
| `settings-organization` | d | `/admin/organization` | `settings-organization.png` | Six tabs and School details form | captured |
| `settings-danger-zone` | d | `/admin/organization` | `settings-danger-zone.png` | Danger zone tab in owner context | captured |
| `settings-custom-fields` | d | `/admin/custom-fields` | `settings-custom-fields.png` | Students with two fields and live preview | captured |

## Pending scenarios (9 scenario definitions, 8 handbook slots)

| ID | Module | Route | Handbook slot | Reason |
| --- | --- | --- | --- | --- |
| `parents-list` | a | `/parents` | Parents & guardians list with a linked child | No suitable linked-child example in the demo list |
| `child-schedule` | a | `/child-schedule` | Part of My children and Child schedule | Parent schedule state unavailable; `children-list.png` used instead |
| `calendar-events` | b | `/calendar` | Calendar with an upcoming closure | No suitable upcoming closure |
| `report-cards` | b | `/report-cards` | Report cards with generated results | Results not generated or published |
| `news-list` | c | `/communication/news` | News list with draft and published posts | Available posts are test strings, not documentation content |
| `notifications-list` | c | `/notifications` | Notifications list | No suitable unread/read examples |
| `files-list` | d | `/files` | Files list and storage card | Demo file list not populated with a usable example |
| `legal-agreements` | d | `/legal` | Legal agreements with statuses | Required statuses not populated |
| `support-list` | d | `/support` | Support list with statuses | Required ticket states not populated |

## Rules

- A page counts as captured only when the file exists, is non-blank and shows a
  state verified in the running app.
- Pending scenarios are not captured by default and are not part of validation.
- Missing prerequisites, wrong role or runtime errors are recorded as blocked.
- Captions must describe the school, role and state actually shown.
