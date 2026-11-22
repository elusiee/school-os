# Screenshot Automation — Route Inventory

Routes are resolved under `http://localhost:5173/greenfield-academy`. Every route
below needs authentication and is read in the active branch. `captured` means a
genuine PNG exists in `school-os-doc/assets/screenshots/`; `pending` means the
handbook slot is intentionally left as a placeholder.

| Route | ID | Module | Navigation category | Parent menu | Status | Failure reason |
| --- | --- | --- | --- | --- | --- | --- |
| `/` | `dashboard-admin` | a | Overview | Dashboard | captured | ok |
| `/students` | `students-list` | a | People | Students | captured | ok |
| `/parents` | `parents-list` | a | People | Parents & guardians | pending | no suitable linked-child example |
| `/` | `dashboard-parent` | a | Overview | Dashboard | captured | ok |
| `/children` | `children-list` | a | People | My children | captured | ok |
| `/child-schedule` | `child-schedule` | a | People | My children | pending | parent schedule state unavailable |
| `/staff` | `staff-list` | a | People | Staff | captured | ok |
| `/academics/sessions` | `sessions-terms` | a | Academics | Sessions & terms | captured | ok |
| `/academics/classes` | `classes-list` | a | Academics | Classes & sections | captured | ok |
| `/academics/classes` | `classes-sections` | a | Academics | Classes & sections | captured | ok |
| `/academics/subjects` | `subjects-list` | a | Academics | Subjects | captured | ok |
| `/academics/timetables` | `timetables-published` | b | Academics | Timetables | captured | ok |
| `/academics/assessments` | `assessments-detail` | b | Academics | Assessments | captured | ok |
| `/calendar` | `calendar-events` | b | Academics | Calendar | pending | no suitable upcoming closure |
| `/my-schedule` | `my-schedule` | b | Teaching | My schedule | captured | ok |
| `/attendance` | `attendance-mark` | b | Teaching | Attendance | captured | ok |
| `/grading` | `grading-setup` | b | Teaching | Scores & grading | captured | ok |
| `/report-cards` | `report-cards` | b | Teaching | Report cards | pending | results not generated or published |
| `/finance/fees` | `finance-overview` | c | Finance | Fees | captured | ok |
| `/finance/fees` | `finance-fees` | c | Finance | Fees | captured | ok |
| `/finance/bills` | `finance-bills` | c | Finance | Bills | captured | ok |
| `/finance/payments` | `finance-payments` | c | Finance | Payments & receipts | captured | ok |
| `/finance/reports` | `finance-reports` | c | Finance | Financial reports | captured | ok |
| `/communication/news` | `communication-navigation` | c | Communication | News | captured | ok |
| `/communication/news` | `news-list` | c | Communication | News | pending | demo posts are test strings |
| `/communication/broadcasts` | `announcements-compose` | c | Communication | Announcements | captured | ok |
| `/communication/messages` | `messages-thread` | c | Communication | Messages | captured | ok |
| `/forms` | `forms-builder` | c | Communication | Forms | captured | ok |
| `/notifications` | `notifications-list` | c | Communication | Notifications | pending | no suitable unread/read examples |
| `/library` | `library-books` | d | Library & insights | Library | captured | ok |
| `/reports` | `reports-list` | d | Library & insights | Reports | captured | ok |
| `/audit` | `audit-detail` | d | Library & insights | Audit history | captured | ok |
| `/admin/users` | `access-user-detail` | d | Administration | Users | captured | ok |
| `/admin/organization` | `settings-organization` | d | Administration | Organization settings | captured | ok |
| `/admin/organization` | `settings-danger-zone` | d | Administration | Organization settings | captured | ok |
| `/admin/custom-fields` | `settings-custom-fields` | d | Administration | Custom fields | captured | ok |
| `/files` | `files-list` | d | Administration | Files | pending | demo file list not usable |
| `/legal` | `legal-agreements` | d | Administration | Legal agreements | pending | required statuses not populated |
| `/support` | `support-list` | d | Help | Support | pending | required ticket states not populated |

Routes discovered from source were confirmed in the browser during capture. This
table is generated from the scenario definitions; scenarios marked `pending` are
excluded from default capture and validation.
