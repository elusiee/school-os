# Screenshot Automation - Route Inventory

Routes are resolved under `http://localhost:5173/greenfield-academy`. Every route
below needs authentication and is read in the active branch. `captured` means a
genuine PNG exists in `school-os-doc/assets/screenshots/`.

| Route | ID | Module | Status | File |
| --- | --- | --- | --- | --- |
| `/` | `dashboard-admin` | a | captured | `dashboard-admin.png` |
| `/students` | `students-list` | a | captured | `students-list.png` |
| `/parents` | `parents-list` | a | captured | `parents-list.png` |
| `/` | `dashboard-parent` | a | captured | `dashboard-parent.png` |
| `/children` | `children-list` | a | captured | `children-list.png` |
| `/child-schedule` | `child-schedule` | a | captured | `child-schedule.png` |
| `/staff` | `staff-list` | a | captured | `staff-list.png` |
| `/academics/sessions` | `sessions-terms` | a | captured | `sessions-terms.png` |
| `/academics/classes` | `classes-list` | a | captured | `classes-list.png` |
| `/academics/classes` | `classes-sections` | a | captured | `classes-sections.png` |
| `/academics/subjects` | `subjects-list` | a | captured | `subjects-list.png` |
| `/organization-overview` | `organization-overview` | a | captured | `organization-overview.png` |
| `/gate` | `gate-dashboard` | a | captured | `gate-dashboard.png` |
| `/child-safety` | `child-safety` | a | captured | `child-safety.png` |
| `/students` | `student-id-card-tools` | a | captured | `student-id-card-tools.png` |
| `/academics/timetables` | `timetables-published` | b | captured | `timetables-published.png` |
| `/academics/assessments` | `assessments-detail` | b | captured | `assessments-detail.png` |
| `/calendar` | `calendar-events` | b | captured | `calendar-events.png` |
| `/my-schedule` | `my-schedule` | b | captured | `my-schedule.png` |
| `/attendance` | `attendance-mark` | b | captured | `attendance-mark.png` |
| `/grading` | `grading-setup` | b | captured | `grading-setup.png` |
| `/report-cards` | `report-cards` | b | captured | `report-cards.png` |
| `/report-card-designer` | `report-card-designer` | b | captured | `report-card-designer.png` |
| `/assignments` | `assignments-list` | b | captured | `assignments-list.png` |
| `/finance/fees` | `finance-overview` | c | captured | `finance-overview.png` |
| `/finance/fees` | `finance-fees` | c | captured | `finance-fees.png` |
| `/finance/bills` | `finance-bills` | c | captured | `finance-bills.png` |
| `/finance/payments` | `finance-payments` | c | captured | `finance-payments.png` |
| `/finance/reports` | `finance-reports` | c | captured | `finance-reports.png` |
| `/communication/broadcasts` | `announcements-compose` | c | captured | `announcements-compose.png` |
| `/communication/messages` | `messages-thread` | c | captured | `messages-thread.png` |
| `/forms` | `forms-builder` | c | captured | `forms-builder.png` |
| `/communication/news` | `news-list` | c | captured | `news-list.png` |
| `/notifications` | `notifications-list` | c | captured | `notifications-list.png` |
| `/library` | `library-books` | d | captured | `library-books.png` |
| `/reports` | `reports-list` | d | captured | `reports-list.png` |
| `/audit` | `audit-detail` | d | captured | `audit-detail.png` |
| `/admin/users` | `access-user-detail` | d | captured | `access-user-detail.png` |
| `/admin/organization` | `settings-organization` | d | captured | `settings-organization.png` |
| `/admin/organization` | `settings-danger-zone` | d | captured | `settings-danger-zone.png` |
| `/admin/custom-fields` | `settings-custom-fields` | d | captured | `settings-custom-fields.png` |
| `/files` | `files-list` | d | captured | `files-list.png` |
| `/legal` | `legal-agreements` | d | captured | `legal-agreements.png` |
| `/support` | `support-list` | d | captured | `support-list.png` |
| `/admin/organization` | `student-id-card-settings` | d | captured | `student-id-card-settings.png` |
| `/subscription` | `subscription-plan` | d | captured | `subscription-plan.png` |

## Genuinely absent or not captured as a standalone route

| Surface | Reason |
| --- | --- |
| `/students/{studentId}` (standalone screenshot) | Captured as `student-id-card-tools.png` via the Students list scenario prepare. |
| `/admin/organization` Names & documents | Captured as `student-id-card-settings.png` via Organization settings prepare. |

## Summary

- Captured routes/scenarios: 46
- Pending: 0
- Validation checks: PNG signature, dimensions, file size, blank-frame detection.