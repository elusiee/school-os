/* Roles, role guides, permission dictionary data and the access model. */
(function () {
  'use strict';

  /* ------------------------------------------------------------------ data */

  DOCS.permissionCodes = [
    'DASHBOARD_VIEW',
    'STUDENT_VIEW','STUDENT_CREATE','STUDENT_UPDATE','STUDENT_DELETE','STUDENT_EXPORT',
    'PARENT_VIEW','PARENT_CREATE','PARENT_UPDATE','PARENT_DELETE','PARENT_PORTAL_VIEW',
    'STAFF_VIEW','STAFF_CREATE','STAFF_UPDATE','STAFF_DELETE','STAFF_ASSIGN_ROLE','STAFF_VIEW_SENSITIVE',
    'USER_VIEW','USER_CREATE','USER_UPDATE','USER_DISABLE','USER_ENABLE','USER_RESET_PASSWORD',
    'ROLE_VIEW','ROLE_CREATE','ROLE_UPDATE','ROLE_DELETE','ROLE_ASSIGN','ROLE_REVOKE','PERMISSION_VIEW',
    'ACADEMIC_SESSION_VIEW','ACADEMIC_SESSION_CREATE','ACADEMIC_SESSION_UPDATE','ACADEMIC_SESSION_DELETE',
    'TERM_VIEW','TERM_CREATE','TERM_UPDATE','TERM_DELETE',
    'CLASS_VIEW','CLASS_CREATE','CLASS_UPDATE','CLASS_DELETE',
    'CLASS_SECTION_VIEW','CLASS_SECTION_CREATE','CLASS_SECTION_UPDATE','CLASS_SECTION_DELETE',
    'SUBJECT_VIEW','SUBJECT_CREATE','SUBJECT_UPDATE','SUBJECT_DELETE',
    'CURRICULUM_VIEW','CURRICULUM_MANAGE',
    'ASSESSMENT_VIEW','ASSESSMENT_CREATE','ASSESSMENT_UPDATE','ASSESSMENT_DELETE',
    'ASSESSMENT_CONFIG_VIEW','ASSESSMENT_CONFIG_MANAGE',
    'SCORE_VIEW','SCORE_CREATE','SCORE_UPLOAD','SCORE_UPDATE','SCORE_DELETE','SCORE_SUBMIT',
    'RESULT_VIEW','RESULT_GENERATE','RESULT_UPDATE','RESULT_PUBLISH','RESULT_UNPUBLISH','RESULT_OVERRIDE','RESULT_EXPORT','RESULT_PRINT',
    'ATTENDANCE_VIEW','ATTENDANCE_MARK','ATTENDANCE_UPDATE','ATTENDANCE_DELETE','ATTENDANCE_REPORT','ATTENDANCE_EXPORT',
    'FEE_VIEW','FEE_CREATE','FEE_UPDATE','FEE_DELETE',
    'FEE_STRUCTURE_VIEW','FEE_STRUCTURE_MANAGE',
    'PAYMENT_VIEW','PAYMENT_RECORD','PAYMENT_UPDATE','PAYMENT_REVERSE','PAYMENT_REFUND',
    'RECEIPT_VIEW','RECEIPT_GENERATE','RECEIPT_PRINT',
    'FINANCIAL_REPORT_VIEW','FINANCIAL_REPORT_GENERATE','FINANCIAL_REPORT_EXPORT',
    'ANNOUNCEMENT_VIEW','ANNOUNCEMENT_CREATE','ANNOUNCEMENT_UPDATE','ANNOUNCEMENT_DELETE','ANNOUNCEMENT_PUBLISH',
    'MESSAGE_VIEW','MESSAGE_SEND',
    'REPORT_VIEW','REPORT_GENERATE','REPORT_EXPORT','REPORT_PRINT',
    'BOOK_VIEW','BOOK_CREATE','BOOK_UPDATE','BOOK_DELETE','BOOK_ISSUE','BOOK_RETURN','LIBRARY_REPORT_VIEW',
    'SCHOOL_VIEW','SCHOOL_UPDATE','SCHOOL_EXPORT','SCHOOL_DELETE',
    'BRANCH_VIEW','BRANCH_CREATE','BRANCH_UPDATE','BRANCH_DELETE',
    'SCHOOL_SETTINGS_VIEW','SCHOOL_SETTINGS_UPDATE',
    'CALENDAR_VIEW','CALENDAR_CREATE','CALENDAR_UPDATE','CALENDAR_DELETE',
    'NOTIFICATION_VIEW','NOTIFICATION_SEND','NOTIFICATION_MANAGE',
    'AUDIT_LOG_VIEW',
    'ASSESSMENT_CONFIG_UPDATE','ASSESSMENT_CONFIG_LOCK','ASSESSMENT_CONFIG_UNLOCK',
    'GRADE_SCALE_VIEW','GRADE_SCALE_MANAGE',
    'SUPPORT_TICKET_CREATE','SUPPORT_TICKET_VIEW_OWN','SUPPORT_TICKET_VIEW','SUPPORT_TICKET_REPLY','SUPPORT_TICKET_REOPEN',
    'ASSET_UPLOAD','ASSET_VIEW','ASSET_DELETE','BRANDING_MANAGE',
    'LEGAL_VIEW','LEGAL_ACCEPT',
    'FORM_VIEW','FORM_CREATE','FORM_UPDATE','FORM_DELETE','FORM_PUBLISH','FORM_SUBMIT','FORM_SUBMISSION_VIEW','FORM_SUBMISSION_EXPORT','FORM_SENSITIVE_VIEW',
    'TIMETABLE_VIEW','TIMETABLE_CREATE','TIMETABLE_UPDATE','TIMETABLE_DELETE','TIMETABLE_PUBLISH','TIMETABLE_MANAGE_PERIODS','TIMETABLE_MANAGE_ROOMS','TIMETABLE_VIEW_ALL','TIMETABLE_MANAGE_PUBLIC_ACCESS',
    'ASSESSMENT_PUBLISH','ASSESSMENT_MANAGE_CANDIDATES','ASSESSMENT_MANAGE_INVIGILATORS','ASSESSMENT_MANAGE_VENUES','ASSESSMENT_VIEW_ALL','ASSESSMENT_MANAGE_PUBLIC_ACCESS','ASSESSMENT_SCHEDULE_VIEW',
    'ASSIGNMENT_VIEW','ASSIGNMENT_CREATE','ASSIGNMENT_UPDATE','ASSIGNMENT_PUBLISH','ASSIGNMENT_TRACK','ASSIGNMENT_SCORE','ASSIGNMENT_ARCHIVE','ASSIGNMENT_VIEW_REPORTS',
    'ORGANIZATION_DASHBOARD_VIEW',
    'GATE_DASHBOARD_VIEW','GATE_ARRIVAL_RECORD','GATE_DEPARTURE_RECORD','GATE_CAMPUS_VIEW','GATE_HISTORY_VIEW','GATE_REPORT_VIEW','GATE_SETTINGS_MANAGE',
    'PICKUP_VERIFY','PICKUP_RELEASE','PICKUP_EXCEPTIONAL_RELEASE',
    'REPORT_CARD_TEMPLATE_VIEW','REPORT_CARD_TEMPLATE_CREATE','REPORT_CARD_TEMPLATE_UPDATE','REPORT_CARD_TEMPLATE_ACTIVATE','REPORT_CARD_TEMPLATE_ASSIGN','REPORT_CARD_ASSESSMENT_MANAGE','REPORT_CARD_CUSTOM_DATA_ENTRY'
  ];

  DOCS.permissionLabels = {
    DASHBOARD_VIEW: 'View Dashboard',
    STUDENT_VIEW: 'View Students', STUDENT_CREATE: 'Create Students', STUDENT_UPDATE: 'Update Students', STUDENT_DELETE: 'Delete Students', STUDENT_EXPORT: 'Export Students',
    PARENT_VIEW: 'View Parents', PARENT_CREATE: 'Create Parents', PARENT_UPDATE: 'Update Parents', PARENT_DELETE: 'Delete Parents', PARENT_PORTAL_VIEW: 'View Parent Portal',
    STAFF_VIEW: 'View Staff', STAFF_CREATE: 'Create Staff', STAFF_UPDATE: 'Update Staff', STAFF_DELETE: 'Delete Staff', STAFF_ASSIGN_ROLE: 'Assign Staff Roles', STAFF_VIEW_SENSITIVE: 'View Sensitive Staff Data',
    USER_VIEW: 'View Users', USER_CREATE: 'Create Users', USER_UPDATE: 'Update Users', USER_DISABLE: 'Disable Users', USER_ENABLE: 'Enable Users', USER_RESET_PASSWORD: 'Reset User Password',
    ROLE_VIEW: 'View Roles', ROLE_CREATE: 'Create Roles', ROLE_UPDATE: 'Update Roles', ROLE_DELETE: 'Delete Roles', ROLE_ASSIGN: 'Assign Roles', ROLE_REVOKE: 'Revoke Roles', PERMISSION_VIEW: 'View Permissions',
    ACADEMIC_SESSION_VIEW: 'View Academic Sessions', ACADEMIC_SESSION_CREATE: 'Create Academic Sessions', ACADEMIC_SESSION_UPDATE: 'Update Academic Sessions', ACADEMIC_SESSION_DELETE: 'Delete Academic Sessions',
    TERM_VIEW: 'View Terms', TERM_CREATE: 'Create Terms', TERM_UPDATE: 'Update Terms', TERM_DELETE: 'Delete Terms',
    CLASS_VIEW: 'View Classes', CLASS_CREATE: 'Create Classes', CLASS_UPDATE: 'Update Classes', CLASS_DELETE: 'Delete Classes',
    CLASS_SECTION_VIEW: 'View Class Sections', CLASS_SECTION_CREATE: 'Create Class Sections', CLASS_SECTION_UPDATE: 'Update Class Sections', CLASS_SECTION_DELETE: 'Delete Class Sections',
    SUBJECT_VIEW: 'View Subjects', SUBJECT_CREATE: 'Create Subjects', SUBJECT_UPDATE: 'Update Subjects', SUBJECT_DELETE: 'Delete Subjects',
    CURRICULUM_VIEW: 'View Curriculum', CURRICULUM_MANAGE: 'Manage Curriculum',
    ASSESSMENT_VIEW: 'View Assessments', ASSESSMENT_CREATE: 'Create Assessments', ASSESSMENT_UPDATE: 'Update Assessments', ASSESSMENT_DELETE: 'Delete Assessments',
    ASSESSMENT_CONFIG_VIEW: 'View Assessment Configuration', ASSESSMENT_CONFIG_MANAGE: 'Manage Assessment Configuration',
    SCORE_VIEW: 'View Scores', SCORE_CREATE: 'Create Scores', SCORE_UPLOAD: 'Upload Scores', SCORE_UPDATE: 'Update Scores', SCORE_DELETE: 'Delete Scores', SCORE_SUBMIT: 'Submit Scores',
    RESULT_VIEW: 'View Results', RESULT_GENERATE: 'Generate Results', RESULT_UPDATE: 'Update Results', RESULT_PUBLISH: 'Publish Results', RESULT_UNPUBLISH: 'Unpublish Results', RESULT_OVERRIDE: 'Override Results', RESULT_EXPORT: 'Export Results', RESULT_PRINT: 'Print Results',
    ATTENDANCE_VIEW: 'View Attendance', ATTENDANCE_MARK: 'Mark Attendance', ATTENDANCE_UPDATE: 'Update Attendance', ATTENDANCE_DELETE: 'Delete Attendance', ATTENDANCE_REPORT: 'Attendance Reports', ATTENDANCE_EXPORT: 'Export Attendance',
    FEE_VIEW: 'View Fees', FEE_CREATE: 'Create Fees', FEE_UPDATE: 'Update Fees', FEE_DELETE: 'Delete Fees',
    FEE_STRUCTURE_VIEW: 'View Fee Structures', FEE_STRUCTURE_MANAGE: 'Manage Fee Structures',
    PAYMENT_VIEW: 'View Payments', PAYMENT_RECORD: 'Record Payments', PAYMENT_UPDATE: 'Update Payments', PAYMENT_REVERSE: 'Reverse Payments', PAYMENT_REFUND: 'Refund Payments',
    RECEIPT_VIEW: 'View Receipts', RECEIPT_GENERATE: 'Generate Receipts', RECEIPT_PRINT: 'Print Receipts',
    FINANCIAL_REPORT_VIEW: 'View Financial Reports', FINANCIAL_REPORT_GENERATE: 'Generate Financial Reports', FINANCIAL_REPORT_EXPORT: 'Export Financial Reports',
    ANNOUNCEMENT_VIEW: 'View Announcements', ANNOUNCEMENT_CREATE: 'Create Announcements', ANNOUNCEMENT_UPDATE: 'Update Announcements', ANNOUNCEMENT_DELETE: 'Delete Announcements', ANNOUNCEMENT_PUBLISH: 'Publish Announcements',
    MESSAGE_VIEW: 'View Messages', MESSAGE_SEND: 'Send Messages',
    REPORT_VIEW: 'View Reports', REPORT_GENERATE: 'Generate Reports', REPORT_EXPORT: 'Export Reports', REPORT_PRINT: 'Print Reports',
    BOOK_VIEW: 'View Books', BOOK_CREATE: 'Create Books', BOOK_UPDATE: 'Update Books', BOOK_DELETE: 'Delete Books', BOOK_ISSUE: 'Issue Books', BOOK_RETURN: 'Return Books', LIBRARY_REPORT_VIEW: 'View Library Reports',
    SCHOOL_VIEW: 'View School', SCHOOL_UPDATE: 'Update School', SCHOOL_EXPORT: 'Export School Data', SCHOOL_DELETE: 'Delete School',
    BRANCH_VIEW: 'View Branches', BRANCH_CREATE: 'Create Branches', BRANCH_UPDATE: 'Update Branches', BRANCH_DELETE: 'Delete Branches',
    SCHOOL_SETTINGS_VIEW: 'View School Settings', SCHOOL_SETTINGS_UPDATE: 'Update School Settings',
    CALENDAR_VIEW: 'View Calendar', CALENDAR_CREATE: 'Create Calendar Events', CALENDAR_UPDATE: 'Update Calendar Events', CALENDAR_DELETE: 'Delete Calendar Events',
    NOTIFICATION_VIEW: 'View Notifications', NOTIFICATION_SEND: 'Send Notifications', NOTIFICATION_MANAGE: 'Manage Notifications',
    AUDIT_LOG_VIEW: 'View Audit Logs',
    ASSESSMENT_CONFIG_UPDATE: 'Update Assessment Configuration', ASSESSMENT_CONFIG_LOCK: 'Lock Assessment Configuration', ASSESSMENT_CONFIG_UNLOCK: 'Unlock Assessment Configuration',
    GRADE_SCALE_VIEW: 'View Grade Scales', GRADE_SCALE_MANAGE: 'Manage Grade Scales',
    SUPPORT_TICKET_CREATE: 'Create Support Tickets', SUPPORT_TICKET_VIEW_OWN: 'View Own Support Tickets', SUPPORT_TICKET_VIEW: 'View Support Tickets', SUPPORT_TICKET_REPLY: 'Reply To Support Tickets', SUPPORT_TICKET_REOPEN: 'Reopen Support Tickets',
    ASSET_UPLOAD: 'Upload Assets', ASSET_VIEW: 'View Assets', ASSET_DELETE: 'Delete Assets', BRANDING_MANAGE: 'Manage Branding',
    LEGAL_VIEW: 'View Legal Acceptances', LEGAL_ACCEPT: 'Accept Legal Agreements',
    FORM_VIEW: 'View Forms', FORM_CREATE: 'Create Forms', FORM_UPDATE: 'Update Forms', FORM_DELETE: 'Archive Forms', FORM_PUBLISH: 'Publish Forms', FORM_SUBMIT: 'Submit Forms', FORM_SUBMISSION_VIEW: 'View Form Submissions', FORM_SUBMISSION_EXPORT: 'Export Form Submissions', FORM_SENSITIVE_VIEW: 'View Sensitive Form Fields',
    TIMETABLE_VIEW: 'View Timetables', TIMETABLE_CREATE: 'Create Timetables', TIMETABLE_UPDATE: 'Update Timetables', TIMETABLE_DELETE: 'Delete Timetables', TIMETABLE_PUBLISH: 'Publish Timetables', TIMETABLE_MANAGE_PERIODS: 'Manage Timetable Periods', TIMETABLE_MANAGE_ROOMS: 'Manage Timetable Rooms', TIMETABLE_VIEW_ALL: 'View All Timetables', TIMETABLE_MANAGE_PUBLIC_ACCESS: 'Manage Public Timetable Access',
    ASSESSMENT_PUBLISH: 'Publish Assessments', ASSESSMENT_MANAGE_CANDIDATES: 'Manage Assessment Candidates', ASSESSMENT_MANAGE_INVIGILATORS: 'Manage Assessment Invigilators', ASSESSMENT_MANAGE_VENUES: 'Manage Assessment Venues', ASSESSMENT_VIEW_ALL: 'View All Assessments', ASSESSMENT_MANAGE_PUBLIC_ACCESS: 'Manage Public Assessment Access', ASSESSMENT_SCHEDULE_VIEW: 'View Assessment Schedule',
    ASSIGNMENT_VIEW: 'View Assignments', ASSIGNMENT_CREATE: 'Create Assignments', ASSIGNMENT_UPDATE: 'Update Assignments', ASSIGNMENT_PUBLISH: 'Publish Assignments', ASSIGNMENT_TRACK: 'Track Assignments', ASSIGNMENT_SCORE: 'Score Assignments', ASSIGNMENT_ARCHIVE: 'Archive Assignments', ASSIGNMENT_VIEW_REPORTS: 'View Assignment Reports',
    ORGANIZATION_DASHBOARD_VIEW: 'View Organization Dashboard',
    GATE_DASHBOARD_VIEW: 'Gate Dashboard View', GATE_ARRIVAL_RECORD: 'Gate Arrival Record', GATE_DEPARTURE_RECORD: 'Gate Departure Record', GATE_CAMPUS_VIEW: 'Gate Campus View', GATE_HISTORY_VIEW: 'Gate History View', GATE_REPORT_VIEW: 'Gate Report View', GATE_SETTINGS_MANAGE: 'Gate Settings Manage',
    PICKUP_VERIFY: 'Pickup Verify', PICKUP_RELEASE: 'Pickup Release', PICKUP_EXCEPTIONAL_RELEASE: 'Pickup Exceptional Release',
    REPORT_CARD_TEMPLATE_VIEW: 'View report-card templates', REPORT_CARD_TEMPLATE_CREATE: 'Create report-card templates', REPORT_CARD_TEMPLATE_UPDATE: 'Edit report-card templates', REPORT_CARD_TEMPLATE_ACTIVATE: 'Activate report-card templates', REPORT_CARD_TEMPLATE_ASSIGN: 'Assign report-card templates', REPORT_CARD_ASSESSMENT_MANAGE: 'Manage report-card assessments', REPORT_CARD_CUSTOM_DATA_ENTRY: 'Enter custom report information'
  };

  /** Display module for a permission code. Order matters: more specific prefixes first. */
  DOCS.permissionModule = function (code) {
    if (code === 'DASHBOARD_VIEW' || code === 'ORGANIZATION_DASHBOARD_VIEW') return 'Dashboard';
    if (code.indexOf('GATE_') === 0 || code.indexOf('PICKUP_') === 0) return 'Gate & safety';
    if (code.indexOf('REPORT_CARD_') === 0) return 'Results';
    if (code.indexOf('ASSESSMENT_CONFIG_') === 0 || code.indexOf('GRADE_SCALE_') === 0) return 'Grading setup';
    if (code.indexOf('ASSESSMENT_') === 0) return 'Assessments & scheduling';
    if (code.indexOf('FEE_STRUCTURE_') === 0) return 'Fee structures';
    if (code.indexOf('FEE_') === 0) return 'Fees';
    if (code.indexOf('PAYMENT_') === 0 || code.indexOf('RECEIPT_') === 0) return 'Payments & receipts';
    if (code.indexOf('FINANCIAL_') === 0) return 'Financial reports';
    if (code.indexOf('STUDENT_') === 0) return 'Students';
    if (code.indexOf('PARENT_') === 0) return 'Parents';
    if (code.indexOf('STAFF_') === 0) return 'Staff';
    if (code.indexOf('USER_') === 0) return 'Users';
    if (code.indexOf('ROLE_') === 0 || code === 'PERMISSION_VIEW') return 'Roles & access';
    if (code.indexOf('ACADEMIC_SESSION_') === 0 || code.indexOf('TERM_') === 0 || code.indexOf('CLASS_') === 0 || code.indexOf('SUBJECT_') === 0 || code.indexOf('CURRICULUM_') === 0) return 'Academics';
    if (code.indexOf('SCORE_') === 0) return 'Scores';
    if (code.indexOf('RESULT_') === 0) return 'Results';
    if (code.indexOf('ATTENDANCE_') === 0) return 'Attendance';
    if (code.indexOf('ANNOUNCEMENT_') === 0 || code.indexOf('MESSAGE_') === 0) return 'Communication';
    if (code.indexOf('REPORT_') === 0) return 'Reports';
    if (code.indexOf('BOOK_') === 0 || code.indexOf('LIBRARY_') === 0) return 'Library';
    if (code.indexOf('SCHOOL_') === 0 || code.indexOf('BRANCH_') === 0) return 'Organization';
    if (code.indexOf('CALENDAR_') === 0) return 'Calendar';
    if (code.indexOf('NOTIFICATION_') === 0) return 'Notifications';
    if (code.indexOf('AUDIT_') === 0) return 'Audit';
    if (code.indexOf('SUPPORT_') === 0) return 'Support';
    if (code.indexOf('ASSET_') === 0 || code === 'BRANDING_MANAGE') return 'Files & branding';
    if (code.indexOf('LEGAL_') === 0) return 'Legal';
    if (code.indexOf('FORM_') === 0) return 'Forms';
    if (code.indexOf('TIMETABLE_') === 0) return 'Timetables';
    if (code.indexOf('ASSIGNMENT_') === 0) return 'Assignments';
    return 'Other';
  };

  DOCS.moduleOrder = ['Dashboard','Students','Parents','Staff','Users','Roles & access','Academics','Assessments & scheduling','Grading setup','Scores','Results','Attendance','Gate & safety','Fee structures','Fees','Payments & receipts','Financial reports','Communication','Reports','Library','Organization','Calendar','Notifications','Audit','Support','Files & branding','Legal','Forms','Timetables','Assignments','Other'];

  DOCS.roleOrder = ['SCHOOL_OWNER','SCHOOL_ADMINISTRATOR','PRINCIPAL','VICE_PRINCIPAL','TEACHER','CLASS_TEACHER','ACCOUNTANT','FRONT_DESK','HR_MANAGER','LIBRARIAN','PARENT','STUDENT'];

  DOCS.roleInfo = {
    SCHOOL_OWNER: { name: 'School Owner', type: 'Built-in', guide: 'role-leadership', summary: 'Full control over the organisation and all school operations.', watch: 'This role can export or schedule deletion of the whole school. Keep the number of owners very small.' },
    SCHOOL_ADMINISTRATOR: { name: 'School Administrator', type: 'Built-in', guide: 'role-leadership', summary: 'Administrative and operational management of the school.', watch: 'Broad day-to-day power, but deliberately lacks destructive deletes, refunds, and school-level export or deletion.' },
    PRINCIPAL: { name: 'Principal', type: 'Built-in', guide: 'role-leadership', summary: 'Academic and school-wide operational oversight.', watch: 'Can override and unpublish results and view sensitive staff data. Cannot manage users, roles or fee records.' },
    VICE_PRINCIPAL: { name: 'Vice Principal', type: 'Built-in', guide: 'role-leadership', summary: 'Academic and operational management with delegated authority.', watch: 'Like the principal for academic operations, but without sensitive staff data, audit history, result override or unpublish.' },
    TEACHER: { name: 'Teacher', type: 'Built-in', guide: 'role-teaching', summary: 'Teaching, assessment, attendance and assigned academic operations.', watch: 'Usually narrowed with resource limits to the sections and subjects the teacher owns.' },
    CLASS_TEACHER: { name: 'Class teacher', type: 'Built-in', guide: 'role-teaching', summary: 'Teacher responsibilities plus class-level management.', watch: 'Adds student updates, section updates, exports and announcements. It is not a school-wide administrator.' },
    ACCOUNTANT: { name: 'Accountant', type: 'Built-in', guide: 'role-operations', summary: 'Fees, payments, receipts and financial reporting.', watch: 'Can reverse and refund payments. Both actions require a reason and are recorded in audit history.' },
    FRONT_DESK: { name: 'Front desk', type: 'Built-in', guide: 'role-operations', summary: 'Front-office student, parent and basic school operations.', watch: 'Can create and update students and parents, but cannot mark attendance, manage fees or publish news.' },
    HR_MANAGER: { name: 'HR manager', type: 'Built-in', guide: 'role-operations', summary: 'Staff and user administration.', watch: 'Can assign and revoke roles and disable users. It does not grant academic or finance access.' },
    LIBRARIAN: { name: 'Librarian', type: 'Built-in', guide: 'role-operations', summary: 'Library operations.', watch: 'Can issue and return books and view library reports. No student editing, fees or attendance marking.' },
    PARENT: { name: 'Parent', type: 'Built-in', guide: 'role-family', summary: 'Access to the parent’s linked children and related information.', watch: 'A school-wide portal role; the server restricts every child-facing record to linked children.' },
    STUDENT: { name: 'Student', type: 'Built-in', guide: 'role-family', summary: 'Access to the student’s own academic and school information.', watch: 'The permission codes mirror the parent role; the server restricts records to the student’s own data.' }
  };

  /* Default grants: V22 seeds plus later default grants through V61, including
     the eight assignment codes from V60. Schools may edit built-in roles. */
  DOCS.roleGrants = {
    SCHOOL_OWNER: ['*'],
    SCHOOL_ADMINISTRATOR: `
      DASHBOARD_VIEW
      STUDENT_VIEW STUDENT_CREATE STUDENT_UPDATE STUDENT_DELETE STUDENT_EXPORT
      PARENT_VIEW PARENT_CREATE PARENT_UPDATE PARENT_DELETE
      STAFF_VIEW STAFF_CREATE STAFF_UPDATE STAFF_DELETE STAFF_ASSIGN_ROLE
      USER_VIEW USER_CREATE USER_UPDATE USER_DISABLE USER_ENABLE USER_RESET_PASSWORD
      ROLE_VIEW ROLE_CREATE ROLE_UPDATE ROLE_ASSIGN ROLE_REVOKE PERMISSION_VIEW
      ACADEMIC_SESSION_VIEW ACADEMIC_SESSION_CREATE ACADEMIC_SESSION_UPDATE
      TERM_VIEW TERM_CREATE TERM_UPDATE
      CLASS_VIEW CLASS_CREATE CLASS_UPDATE
      CLASS_SECTION_VIEW CLASS_SECTION_CREATE CLASS_SECTION_UPDATE
      SUBJECT_VIEW SUBJECT_CREATE SUBJECT_UPDATE
      CURRICULUM_VIEW CURRICULUM_MANAGE
      ASSESSMENT_VIEW ASSESSMENT_CREATE ASSESSMENT_UPDATE
      ASSESSMENT_CONFIG_VIEW ASSESSMENT_CONFIG_MANAGE ASSESSMENT_CONFIG_UPDATE ASSESSMENT_CONFIG_LOCK
      SCORE_VIEW SCORE_UPLOAD SCORE_UPDATE SCORE_SUBMIT
      RESULT_VIEW RESULT_GENERATE RESULT_UPDATE RESULT_PUBLISH RESULT_UNPUBLISH RESULT_OVERRIDE RESULT_EXPORT RESULT_PRINT
      ATTENDANCE_VIEW ATTENDANCE_MARK ATTENDANCE_UPDATE ATTENDANCE_REPORT ATTENDANCE_EXPORT
      FEE_VIEW FEE_CREATE FEE_UPDATE FEE_STRUCTURE_VIEW FEE_STRUCTURE_MANAGE
      PAYMENT_VIEW PAYMENT_RECORD PAYMENT_UPDATE PAYMENT_REVERSE
      RECEIPT_VIEW RECEIPT_GENERATE RECEIPT_PRINT
      FINANCIAL_REPORT_VIEW FINANCIAL_REPORT_GENERATE FINANCIAL_REPORT_EXPORT
      ANNOUNCEMENT_VIEW ANNOUNCEMENT_CREATE ANNOUNCEMENT_UPDATE ANNOUNCEMENT_DELETE ANNOUNCEMENT_PUBLISH
      MESSAGE_VIEW MESSAGE_SEND
      REPORT_VIEW REPORT_GENERATE REPORT_EXPORT REPORT_PRINT
      BOOK_VIEW BOOK_CREATE BOOK_UPDATE BOOK_DELETE BOOK_ISSUE BOOK_RETURN LIBRARY_REPORT_VIEW
      SCHOOL_VIEW SCHOOL_UPDATE BRANCH_VIEW BRANCH_CREATE BRANCH_UPDATE
      SCHOOL_SETTINGS_VIEW SCHOOL_SETTINGS_UPDATE
      CALENDAR_VIEW CALENDAR_CREATE CALENDAR_UPDATE CALENDAR_DELETE
      NOTIFICATION_VIEW NOTIFICATION_SEND NOTIFICATION_MANAGE
      AUDIT_LOG_VIEW
      GRADE_SCALE_VIEW GRADE_SCALE_MANAGE
      SUPPORT_TICKET_CREATE SUPPORT_TICKET_VIEW_OWN SUPPORT_TICKET_VIEW SUPPORT_TICKET_REPLY SUPPORT_TICKET_REOPEN
      ASSET_UPLOAD ASSET_VIEW ASSET_DELETE BRANDING_MANAGE
      LEGAL_VIEW LEGAL_ACCEPT
      FORM_VIEW FORM_CREATE FORM_UPDATE FORM_DELETE FORM_PUBLISH FORM_SUBMIT FORM_SUBMISSION_VIEW FORM_SUBMISSION_EXPORT FORM_SENSITIVE_VIEW
      TIMETABLE_VIEW TIMETABLE_CREATE TIMETABLE_UPDATE TIMETABLE_DELETE TIMETABLE_PUBLISH TIMETABLE_MANAGE_PERIODS TIMETABLE_MANAGE_ROOMS TIMETABLE_VIEW_ALL TIMETABLE_MANAGE_PUBLIC_ACCESS
      ASSESSMENT_PUBLISH ASSESSMENT_MANAGE_CANDIDATES ASSESSMENT_MANAGE_INVIGILATORS ASSESSMENT_MANAGE_VENUES ASSESSMENT_VIEW_ALL ASSESSMENT_MANAGE_PUBLIC_ACCESS ASSESSMENT_SCHEDULE_VIEW
      ASSIGNMENT_VIEW ASSIGNMENT_CREATE ASSIGNMENT_UPDATE ASSIGNMENT_PUBLISH ASSIGNMENT_TRACK ASSIGNMENT_SCORE ASSIGNMENT_ARCHIVE ASSIGNMENT_VIEW_REPORTS
      REPORT_CARD_TEMPLATE_VIEW REPORT_CARD_TEMPLATE_CREATE REPORT_CARD_TEMPLATE_UPDATE REPORT_CARD_TEMPLATE_ACTIVATE REPORT_CARD_TEMPLATE_ASSIGN REPORT_CARD_ASSESSMENT_MANAGE
    `.trim().split(/\s+/),
    PRINCIPAL: `
      DASHBOARD_VIEW
      STUDENT_VIEW STUDENT_CREATE STUDENT_UPDATE STUDENT_EXPORT
      PARENT_VIEW PARENT_CREATE PARENT_UPDATE
      STAFF_VIEW STAFF_VIEW_SENSITIVE
      ACADEMIC_SESSION_VIEW TERM_VIEW
      CLASS_VIEW CLASS_SECTION_VIEW SUBJECT_VIEW CURRICULUM_VIEW
      ASSESSMENT_VIEW ASSESSMENT_CONFIG_VIEW ASSESSMENT_CONFIG_MANAGE ASSESSMENT_CONFIG_UPDATE ASSESSMENT_CONFIG_LOCK
      SCORE_VIEW SCORE_UPDATE SCORE_SUBMIT
      RESULT_VIEW RESULT_GENERATE RESULT_UPDATE RESULT_PUBLISH RESULT_UNPUBLISH RESULT_OVERRIDE RESULT_EXPORT RESULT_PRINT
      ATTENDANCE_VIEW ATTENDANCE_REPORT ATTENDANCE_EXPORT
      FEE_VIEW FEE_STRUCTURE_VIEW
      PAYMENT_VIEW RECEIPT_VIEW
      FINANCIAL_REPORT_VIEW FINANCIAL_REPORT_GENERATE FINANCIAL_REPORT_EXPORT
      ANNOUNCEMENT_VIEW ANNOUNCEMENT_CREATE ANNOUNCEMENT_UPDATE ANNOUNCEMENT_PUBLISH
      MESSAGE_VIEW MESSAGE_SEND
      REPORT_VIEW REPORT_GENERATE REPORT_EXPORT REPORT_PRINT
      SCHOOL_VIEW BRANCH_VIEW
      CALENDAR_VIEW CALENDAR_CREATE CALENDAR_UPDATE
      NOTIFICATION_VIEW NOTIFICATION_SEND
      AUDIT_LOG_VIEW
      GRADE_SCALE_VIEW GRADE_SCALE_MANAGE
      SUPPORT_TICKET_CREATE SUPPORT_TICKET_VIEW_OWN SUPPORT_TICKET_VIEW SUPPORT_TICKET_REPLY SUPPORT_TICKET_REOPEN
      ASSET_UPLOAD ASSET_VIEW ASSET_DELETE BRANDING_MANAGE
      LEGAL_VIEW LEGAL_ACCEPT
      FORM_VIEW FORM_CREATE FORM_UPDATE FORM_DELETE FORM_PUBLISH FORM_SUBMIT FORM_SUBMISSION_VIEW FORM_SUBMISSION_EXPORT FORM_SENSITIVE_VIEW
      TIMETABLE_VIEW TIMETABLE_CREATE TIMETABLE_UPDATE TIMETABLE_DELETE TIMETABLE_PUBLISH TIMETABLE_MANAGE_PERIODS TIMETABLE_MANAGE_ROOMS TIMETABLE_VIEW_ALL TIMETABLE_MANAGE_PUBLIC_ACCESS
      ASSESSMENT_PUBLISH ASSESSMENT_MANAGE_CANDIDATES ASSESSMENT_MANAGE_INVIGILATORS ASSESSMENT_MANAGE_VENUES ASSESSMENT_VIEW_ALL ASSESSMENT_MANAGE_PUBLIC_ACCESS ASSESSMENT_SCHEDULE_VIEW
      ASSIGNMENT_VIEW ASSIGNMENT_CREATE ASSIGNMENT_UPDATE ASSIGNMENT_PUBLISH ASSIGNMENT_TRACK ASSIGNMENT_SCORE ASSIGNMENT_ARCHIVE ASSIGNMENT_VIEW_REPORTS
      REPORT_CARD_TEMPLATE_VIEW REPORT_CARD_ASSESSMENT_MANAGE REPORT_CARD_CUSTOM_DATA_ENTRY
    `.trim().split(/\s+/),
    VICE_PRINCIPAL: `
      DASHBOARD_VIEW
      STUDENT_VIEW STUDENT_CREATE STUDENT_UPDATE STUDENT_EXPORT
      PARENT_VIEW PARENT_CREATE PARENT_UPDATE
      STAFF_VIEW
      ACADEMIC_SESSION_VIEW TERM_VIEW
      CLASS_VIEW CLASS_SECTION_VIEW SUBJECT_VIEW CURRICULUM_VIEW
      ASSESSMENT_VIEW ASSESSMENT_CONFIG_VIEW
      SCORE_VIEW SCORE_UPDATE SCORE_SUBMIT
      RESULT_VIEW RESULT_GENERATE RESULT_UPDATE RESULT_PUBLISH RESULT_EXPORT RESULT_PRINT
      ATTENDANCE_VIEW ATTENDANCE_REPORT ATTENDANCE_EXPORT
      FEE_VIEW PAYMENT_VIEW RECEIPT_VIEW
      ANNOUNCEMENT_VIEW ANNOUNCEMENT_CREATE ANNOUNCEMENT_UPDATE ANNOUNCEMENT_PUBLISH
      MESSAGE_VIEW MESSAGE_SEND
      REPORT_VIEW REPORT_GENERATE REPORT_EXPORT REPORT_PRINT
      CALENDAR_VIEW CALENDAR_CREATE CALENDAR_UPDATE
      NOTIFICATION_VIEW NOTIFICATION_SEND
      TIMETABLE_VIEW TIMETABLE_CREATE TIMETABLE_UPDATE TIMETABLE_DELETE TIMETABLE_PUBLISH TIMETABLE_MANAGE_PERIODS TIMETABLE_MANAGE_ROOMS TIMETABLE_VIEW_ALL TIMETABLE_MANAGE_PUBLIC_ACCESS
      ASSESSMENT_CREATE ASSESSMENT_UPDATE ASSESSMENT_DELETE ASSESSMENT_PUBLISH ASSESSMENT_MANAGE_CANDIDATES ASSESSMENT_MANAGE_INVIGILATORS ASSESSMENT_MANAGE_VENUES ASSESSMENT_VIEW_ALL ASSESSMENT_MANAGE_PUBLIC_ACCESS ASSESSMENT_SCHEDULE_VIEW
      REPORT_CARD_TEMPLATE_VIEW REPORT_CARD_ASSESSMENT_MANAGE REPORT_CARD_CUSTOM_DATA_ENTRY
    `.trim().split(/\s+/),
    TEACHER: `
      DASHBOARD_VIEW STUDENT_VIEW PARENT_VIEW
      CLASS_VIEW CLASS_SECTION_VIEW SUBJECT_VIEW
      ASSESSMENT_VIEW ASSESSMENT_CONFIG_VIEW
      SCORE_VIEW SCORE_CREATE SCORE_UPLOAD SCORE_UPDATE SCORE_SUBMIT
      RESULT_VIEW RESULT_EXPORT RESULT_PRINT
      ATTENDANCE_VIEW ATTENDANCE_MARK ATTENDANCE_UPDATE ATTENDANCE_REPORT
      ANNOUNCEMENT_VIEW MESSAGE_VIEW MESSAGE_SEND REPORT_VIEW NOTIFICATION_VIEW
      ACADEMIC_SESSION_VIEW TERM_VIEW
      TIMETABLE_VIEW ASSESSMENT_SCHEDULE_VIEW
      ASSIGNMENT_VIEW ASSIGNMENT_CREATE ASSIGNMENT_UPDATE ASSIGNMENT_PUBLISH ASSIGNMENT_TRACK ASSIGNMENT_SCORE
      REPORT_CARD_TEMPLATE_VIEW REPORT_CARD_CUSTOM_DATA_ENTRY
    `.trim().split(/\s+/),
    CLASS_TEACHER: `
      DASHBOARD_VIEW STUDENT_VIEW STUDENT_UPDATE PARENT_VIEW
      CLASS_VIEW CLASS_SECTION_VIEW CLASS_SECTION_UPDATE SUBJECT_VIEW
      ASSESSMENT_VIEW ASSESSMENT_CONFIG_VIEW
      SCORE_VIEW SCORE_CREATE SCORE_UPLOAD SCORE_UPDATE SCORE_SUBMIT
      RESULT_VIEW RESULT_EXPORT RESULT_PRINT
      ATTENDANCE_VIEW ATTENDANCE_MARK ATTENDANCE_UPDATE ATTENDANCE_REPORT ATTENDANCE_EXPORT
      ANNOUNCEMENT_VIEW ANNOUNCEMENT_CREATE
      MESSAGE_VIEW MESSAGE_SEND
      REPORT_VIEW REPORT_GENERATE REPORT_EXPORT
      NOTIFICATION_VIEW NOTIFICATION_SEND
      ACADEMIC_SESSION_VIEW TERM_VIEW
      TIMETABLE_VIEW ASSESSMENT_SCHEDULE_VIEW
      ASSIGNMENT_VIEW ASSIGNMENT_CREATE ASSIGNMENT_UPDATE ASSIGNMENT_PUBLISH ASSIGNMENT_TRACK ASSIGNMENT_SCORE
      REPORT_CARD_TEMPLATE_VIEW REPORT_CARD_CUSTOM_DATA_ENTRY
    `.trim().split(/\s+/),
    ACCOUNTANT: `
      DASHBOARD_VIEW STUDENT_VIEW PARENT_VIEW
      FEE_VIEW FEE_CREATE FEE_UPDATE FEE_STRUCTURE_VIEW FEE_STRUCTURE_MANAGE
      PAYMENT_VIEW PAYMENT_RECORD PAYMENT_UPDATE PAYMENT_REVERSE PAYMENT_REFUND
      RECEIPT_VIEW RECEIPT_GENERATE RECEIPT_PRINT
      FINANCIAL_REPORT_VIEW FINANCIAL_REPORT_GENERATE FINANCIAL_REPORT_EXPORT
      REPORT_VIEW REPORT_GENERATE REPORT_EXPORT REPORT_PRINT
      NOTIFICATION_VIEW TIMETABLE_VIEW
    `.trim().split(/\s+/),
    FRONT_DESK: `
      DASHBOARD_VIEW STUDENT_VIEW STUDENT_CREATE STUDENT_UPDATE
      PARENT_VIEW PARENT_CREATE PARENT_UPDATE
      STAFF_VIEW CLASS_VIEW CLASS_SECTION_VIEW ATTENDANCE_VIEW
      FEE_VIEW PAYMENT_VIEW PAYMENT_RECORD
      RECEIPT_VIEW RECEIPT_GENERATE RECEIPT_PRINT
      ANNOUNCEMENT_VIEW ANNOUNCEMENT_CREATE
      MESSAGE_VIEW MESSAGE_SEND REPORT_VIEW NOTIFICATION_VIEW TIMETABLE_VIEW
    `.trim().split(/\s+/),
    HR_MANAGER: `
      DASHBOARD_VIEW
      STAFF_VIEW STAFF_CREATE STAFF_UPDATE STAFF_DELETE STAFF_ASSIGN_ROLE STAFF_VIEW_SENSITIVE
      USER_VIEW USER_CREATE USER_UPDATE USER_DISABLE USER_ENABLE USER_RESET_PASSWORD
      ROLE_VIEW ROLE_ASSIGN ROLE_REVOKE
      REPORT_VIEW REPORT_GENERATE REPORT_EXPORT
      ANNOUNCEMENT_VIEW MESSAGE_VIEW MESSAGE_SEND
      NOTIFICATION_VIEW NOTIFICATION_SEND AUDIT_LOG_VIEW TIMETABLE_VIEW
    `.trim().split(/\s+/),
    LIBRARIAN: `
      DASHBOARD_VIEW STUDENT_VIEW PARENT_VIEW
      BOOK_VIEW BOOK_CREATE BOOK_UPDATE BOOK_DELETE BOOK_ISSUE BOOK_RETURN LIBRARY_REPORT_VIEW
      REPORT_VIEW REPORT_GENERATE
      ANNOUNCEMENT_VIEW MESSAGE_VIEW NOTIFICATION_VIEW TIMETABLE_VIEW
    `.trim().split(/\s+/),
    PARENT: `
      RESULT_VIEW RESULT_PRINT
      ATTENDANCE_VIEW
      FEE_VIEW PAYMENT_VIEW RECEIPT_VIEW RECEIPT_PRINT
      ANNOUNCEMENT_VIEW MESSAGE_VIEW MESSAGE_SEND NOTIFICATION_VIEW
      TIMETABLE_VIEW ASSESSMENT_SCHEDULE_VIEW
      PARENT_PORTAL_VIEW ACADEMIC_SESSION_VIEW
    `.trim().split(/\s+/),
    STUDENT: `
      DASHBOARD_VIEW STUDENT_VIEW
      RESULT_VIEW RESULT_PRINT RESULT_EXPORT
      ATTENDANCE_VIEW
      FEE_VIEW PAYMENT_VIEW RECEIPT_VIEW RECEIPT_PRINT
      ANNOUNCEMENT_VIEW MESSAGE_VIEW MESSAGE_SEND NOTIFICATION_VIEW
      TIMETABLE_VIEW ASSESSMENT_SCHEDULE_VIEW
    `.trim().split(/\s+/)
  };

  DOCS.roleHolds = function (code) {
    return DOCS.roleOrder.filter(function (role) {
      var grants = DOCS.roleGrants[role] || [];
      return grants.indexOf('*') >= 0 || grants.indexOf(code) >= 0;
    });
  };

  DOCS.roleCount = function (role) {
    var grants = DOCS.roleGrants[role] || [];
    if (grants.indexOf('*') >= 0) return DOCS.permissionCodes.length + 1;
    var seen = {};
    var n = 0;
    grants.forEach(function (c) { if (!seen[c]) { seen[c] = 1; n++; } });
    return n;
  };

  /* --------------------------------------------------------------- articles */

  DOCS.add({
    slug: 'roles',
    title: 'Roles overview',
    group: 'access',
    order: 1,
    summary: 'The twelve built-in roles, what they are for, and why the role name never decides access on its own.',
    evidence: 'Verified against V22 role seeds and later default grants',
    body: `
<p class="lead">A <strong>role</strong> is a named bundle of permissions. A <strong>role assignment</strong> gives that bundle to a person, in a place. The application checks the permissions, not the name on the bundle.</p>

<h2 id="the-four-ideas">Four ideas worth keeping separate</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Idea</th><th>What it is</th><th>Example</th></tr></thead>
  <tbody>
    <tr><td><strong>Permission</strong></td><td>A single capability with a stable code.</td><td><code>STUDENT_UPDATE</code> &mdash; change a student record.</td></tr>
    <tr><td><strong>Role</strong></td><td>A named set of permissions, owned by the school.</td><td>Class teacher.</td></tr>
    <tr><td><strong>Assignment</strong></td><td>A role given to one person, with a scope.</td><td>Ada is Class teacher in Greenfield Primary.</td></tr>
    <tr><td><strong>Scope</strong></td><td>Where the assignment applies, and optionally what it is limited to.</td><td>One branch, limited to JSS 1 A and Mathematics.</td></tr>
  </tbody>
</table>
</div>

<div class="callout warning">
  <p class="callout-title">Role names are labels</p>
  <p>The backend authorizes by permission code. A custom role called <em>Principal</em> with no permissions can do nothing. A custom role called <em>Assistant</em> with <code>RESULT_OVERRIDE</code> can change results. Do not reason about access from the name alone; open the role and read its permissions.</p>
</div>

<h2 id="built-in-roles">The twelve built-in roles</h2>
<p>Every organisation is seeded with these roles. They are a starting point and can be edited. Counts below include the default grants seeded by the original RBAC migration and later migrations that added scheduling, forms, support, media, legal and grade-scale permissions.</p>

<div class="role-grid">
  <div class="role-card"><h3>School Owner</h3><span class="role-code">SCHOOL_OWNER</span><p>Full control over the organisation and all school operations.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="SCHOOL_OWNER">All permissions</span></div></div>
  <div class="role-card"><h3>School Administrator</h3><span class="role-code">SCHOOL_ADMINISTRATOR</span><p>Administrative and operational management of the school.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="SCHOOL_ADMINISTRATOR"></span></div></div>
  <div class="role-card"><h3>Principal</h3><span class="role-code">PRINCIPAL</span><p>Academic and school-wide operational oversight.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="PRINCIPAL"></span></div></div>
  <div class="role-card"><h3>Vice Principal</h3><span class="role-code">VICE_PRINCIPAL</span><p>Academic and operational management with delegated authority.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="VICE_PRINCIPAL"></span></div></div>
  <div class="role-card"><h3>Teacher</h3><span class="role-code">TEACHER</span><p>Teaching, assessment, attendance and assigned academic operations.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="TEACHER"></span></div></div>
  <div class="role-card"><h3>Class teacher</h3><span class="role-code">CLASS_TEACHER</span><p>Teacher responsibilities plus class-level management.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="CLASS_TEACHER"></span></div></div>
  <div class="role-card"><h3>Accountant</h3><span class="role-code">ACCOUNTANT</span><p>Fees, payments, receipts and financial reporting.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="ACCOUNTANT"></span></div></div>
  <div class="role-card"><h3>Front desk</h3><span class="role-code">FRONT_DESK</span><p>Front-office student, parent and basic school operations.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="FRONT_DESK"></span></div></div>
  <div class="role-card"><h3>HR manager</h3><span class="role-code">HR_MANAGER</span><p>Staff and user administration.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="HR_MANAGER"></span></div></div>
  <div class="role-card"><h3>Librarian</h3><span class="role-code">LIBRARIAN</span><p>Library operations.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="LIBRARIAN"></span></div></div>
  <div class="role-card"><h3>Parent</h3><span class="role-code">PARENT</span><p>Access to the parent's linked children and related information.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="PARENT"></span></div></div>
  <div class="role-card"><h3>Student</h3><span class="role-code">STUDENT</span><p>Access to the student's own academic and school information.</p><div class="role-meta"><span class="badge brand">Built-in</span><span class="badge" data-role-count="STUDENT"></span></div></div>
</div>

<h2 id="which-guide">Which role guide do I need?</h2>
<div class="card-grid">
  <a class="card" href="#/role-leadership"><p class="card-kicker">Leadership</p><h3>Owner, administrator, principal, vice principal</h3><p>Whole-school configuration, academic oversight, access control and audit.</p></a>
  <a class="card" href="#/role-teaching"><p class="card-kicker">Teaching</p><h3>Teacher and class teacher</h3><p>Registers, scores, assigned classes and the limits of a teaching account.</p></a>
  <a class="card" href="#/role-operations"><p class="card-kicker">Operations</p><h3>Accountant, front desk, HR, librarian</h3><p>Money, admissions, people administration and the library.</p></a>
  <a class="card" href="#/role-family"><p class="card-kicker">Family</p><h3>Parent and student</h3><p>Results, attendance, bills, schedules, news and forms.</p></a>
</div>

<h2 id="built-in-versus-custom">Built-in versus custom</h2>
<p>The Roles &amp; permissions page labels each role <strong>Built-in</strong> or <strong>Custom</strong>. Built-in roles arrive with every school; custom roles are ones your school created. Both are owned by your organisation and both can be edited. Deleting a role removes the permissions it gave to everyone who held it, immediately.</p>

<h2 id="least-privilege">A practical least-privilege routine</h2>
<ol class="steps">
  <li><strong>Start from the job, not the title.</strong><p>Write down the five things the person must do this term. Give permissions for those, not for everything the title could imply.</p></li>
  <li><strong>Use the smallest scope.</strong><p>If the person works at one campus, assign the role to that branch. If they teach two sections, limit the assignment to those sections.</p></li>
  <li><strong>Check the effective result.</strong><p>Open the person's access view and read the permissions in plain words. A role with 40 codes is a warning sign for a narrow job.</p></li>
  <li><strong>Review at term boundaries.</strong><p>Teachers change classes, staff leave, parents change. Review assignments when the term changes, not only when something goes wrong.</p></li>
  <li><strong>Remove access properly.</strong><p>Deleting a role is not offboarding. Disable the user account and remove the assignment. Audit history keeps the record.</p></li>
</ol>

<h2 id="questions">Common questions</h2>
<details class="faq"><summary>Can I rename a built-in role?</summary><div class="faq-body"><p>The role editor lets you change the name and description of roles you can update. Renaming does not change permissions, and it does not change how the backend authorizes. Be careful: other administrators may rely on the old name.</p></div></details>
<details class="faq"><summary>Why can a teacher see a student from another class?</summary><div class="faq-body"><p>Either the teacher's assignment is not limited to their sections, or a second assignment applies in the active branch. Check the person's access view and the resource limits on each assignment.</p></div></details>
<details class="faq"><summary>Does a role apply across all branches?</summary><div class="faq-body"><p>Only if the assignment's scope is <strong>Whole school</strong>. A <strong>One branch</strong> assignment applies only when that branch is active.</p></div></details>
<details class="faq"><summary>What happens if I delete a role someone holds?</summary><div class="faq-body"><p>The assignment loses the permissions the role provided. The person may still hold other roles. The delete confirmation warns that anyone with the role loses what it gave them.</p></div></details>
`
  });

  DOCS.add({
    slug: 'role-leadership',
    title: 'Leadership role guide',
    group: 'access',
    order: 2,
    summary: 'Owner, administrator, principal and vice principal: what each seeded role can do, where they differ, and the checks only leadership can perform.',
    evidence: 'Verified against V22 grants and later migrations',
    body: `
<p class="lead">Leadership roles share a wide view of the school but differ sharply on destructive actions, money, people administration and audit. The differences below come from the seeded grants, not from job titles.</p>

<h2 id="at-a-glance">At a glance</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Capability</th><th>Owner</th><th>Administrator</th><th>Principal</th><th>Vice principal</th></tr></thead>
  <tbody>
    <tr><td>Manage users, roles and branches</td><td>Yes</td><td>Yes, except deleting roles and branches</td><td>No</td><td>No</td></tr>
    <tr><td>Create sessions, classes and subjects</td><td>Yes</td><td>Yes, except deleting them</td><td>View only</td><td>View only</td></tr>
    <tr><td>Manage assessment setup</td><td>Yes, including unlock</td><td>Yes, but not unlock</td><td>Yes, but not unlock</td><td>View only</td></tr>
    <tr><td>Override or unpublish results</td><td>Yes</td><td>Yes</td><td>Yes</td><td>No</td></tr>
    <tr><td>Refund or reverse payments</td><td>Yes</td><td>Reverse only</td><td>No</td><td>No</td></tr>
    <tr><td>View sensitive staff data</td><td>Yes</td><td>No by default</td><td>Yes</td><td>No</td></tr>
    <tr><td>View audit history</td><td>Yes</td><td>Yes</td><td>Yes</td><td>No</td></tr>
    <tr><td>Create, publish and report on assignments</td><td>Yes</td><td>Yes</td><td>Yes</td><td>No</td></tr>
    <tr><td>See the organization overview</td><td>Yes</td><td>No by default</td><td>No by default</td><td>No by default</td></tr>
    <tr><td>Use the Gate and release pickups</td><td>Yes</td><td>No by default</td><td>No by default</td><td>No by default</td></tr>
    <tr><td>Design report-card templates</td><td>Yes</td><td>Yes, except entering student custom data</td><td>View and enter data only</td><td>View and enter data only</td></tr>
    <tr><td>Export or delete the school</td><td>Yes</td><td>No</td><td>No</td><td>No</td></tr>
  </tbody>
</table>
</div>
<p class="small muted">This table summarises the seeded defaults. Your school may have edited the built-in roles. Open <a href="#/permissions">Permission dictionary</a> and filter by role to see the current seed data.</p>

<h2 id="owner">School Owner</h2>
<div class="role-card">
  <h3>School Owner <span class="badge brand">Built-in</span></h3>
  <span class="role-code">SCHOOL_OWNER</span>
  <p>Full control over the organisation and all school operations. Receives every permission, including codes added by later migrations.</p>
</div>
<h3>What only the owner should do</h3>
<ul>
  <li><strong>Export the school.</strong> <code>SCHOOL_EXPORT</code> downloads a complete, restorable copy of the school's data.</li>
  <li><strong>Schedule deletion.</strong> <code>SCHOOL_DELETE</code> schedules permanent deletion after a grace period. The school remains usable during the grace period and the action can be cancelled from the danger zone.</li>
  <li><strong>Unlock assessment configuration.</strong> <code>ASSESSMENT_CONFIG_UNLOCK</code> is seeded to the owner only. Unlocking reopens a locked setup for editing and should be rare.</li>
  <li><strong>Set the report-card fee clearance policy.</strong> Payment settings accepts changes only from the School Owner; administrators can read the policy but cannot change it.</li>
  <li><strong>Grant the newer dashboards deliberately.</strong> <code>ORGANIZATION_DASHBOARD_VIEW</code> and the gate/pickup codes (<code>V64</code>, <code>V65</code>) are seeded to the owner only. They do not appear for other roles until granted in Roles &amp; permissions.</li>
</ul>
<div class="callout danger">
  <p class="callout-title">Keep the owner group small</p>
  <p>An owner can export every record and schedule the school for deletion. Treat the role like a master key: two named owners is usually enough, with a documented process for adding a third.</p>
</div>

<h2 id="administrator">School Administrator</h2>
<p>The working administrator. The seeded role covers almost every daily operation: students and parents, staff and users, academic structure, grading, attendance, finance (except refunds), communication, reports, library, branding, forms, timetables and support.</p>
<h3>Deliberate limits in the seed</h3>
<ul>
  <li>No <code>ROLE_DELETE</code>, <code>BRANCH_DELETE</code>, <code>ACADEMIC_SESSION_DELETE</code>, <code>TERM_DELETE</code>, <code>CLASS_DELETE</code>, <code>CLASS_SECTION_DELETE</code>, <code>SUBJECT_DELETE</code>, <code>ASSESSMENT_DELETE</code>, <code>SCORE_DELETE</code>, <code>ATTENDANCE_DELETE</code> or <code>FEE_DELETE</code>.</li>
  <li>No <code>PAYMENT_REFUND</code>; the administrator can reverse a wrong payment but not refund money.</li>
  <li>No <code>ASSESSMENT_CONFIG_UNLOCK</code>; unlocking is an owner action.</li>
  <li>No <code>SCHOOL_EXPORT</code> or <code>SCHOOL_DELETE</code>.</li>
</ul>
<p>Those limits are a useful default. If your school needs an administrator to delete a class or refund a payment, decide that explicitly rather than granting the whole role to more people.</p>
<h3>A good weekly routine</h3>
<ol class="steps">
  <li><strong>Check the academic clock.</strong><p>Confirm the current session, the active term and whether any term should be locked. Locking is one-way.</p></li>
  <li><strong>Check people and access.</strong><p>New staff have roles; leavers are disabled; no parent has a staff role by accident.</p></li>
  <li><strong>Check teaching readiness.</strong><p>Sections have subject teachers; assessment configs for the term are locked before score entry.</p></li>
  <li><strong>Check money.</strong><p>Bills are generated for the term, payments are allocated, and receipts are issued.</p></li>
  <li><strong>Check the record.</strong><p>Use audit history for unexpected changes, and support tickets for issues you cannot resolve.</p></li>
</ol>

<h2 id="principal">Principal</h2>
<p>The principal's seed is academic and oversight-heavy. It can view and update students and parents, view staff including sensitive data, manage assessment configuration, update and submit scores, generate and publish results, override results, view attendance reports and financial reports, publish announcements, and read the audit history.</p>
<h3>Where the principal is strongest</h3>
<ul>
  <li><strong>Results integrity.</strong> Generate, publish, unpublish and override results, with a reason recorded for an override.</li>
  <li><strong>Academic oversight.</strong> See assessment setup, scores and attendance across the school, and read the audit trail.</li>
  <li><strong>People insight.</strong> <code>STAFF_VIEW_SENSITIVE</code> exposes restricted staff information. Handle it accordingly.</li>
</ul>
<h3>What the principal cannot do by default</h3>
<p>No user or role administration, no session/class/subject creation, no fee or payment recording, no refunds, no school export or deletion. Those belong to the administrator or owner.</p>

<h2 id="vice-principal">Vice Principal</h2>
<p>A delegated academic operator. The vice principal can do much of the principal's academic work &mdash; view students and parents, view staff (non-sensitive), manage assessment setup (view only), update and submit scores, generate and publish results, publish announcements, manage timetables and assessments, and read reports.</p>
<p>The seed deliberately withholds result override, unpublish, sensitive staff data, audit history, assessment-configuration management and finance administration. If a vice principal is covering for a principal, grant the specific missing codes for the period rather than swapping the whole role.</p>

<h2 id="leadership-tasks">Tasks that belong to leadership</h2>
<div class="card-grid">
  <a class="card" href="#/workflow-school-year"><p class="card-kicker">Once a year</p><h3>Open the school year</h3><p>Session, terms, classes, sections and the current-year switch.</p></a>
  <a class="card" href="#/workflow-staff-access"><p class="card-kicker">When people join</p><h3>Onboard a staff member</h3><p>Account, role, scope and a verification pass.</p></a>
  <a class="card" href="#/workflow-report-cards"><p class="card-kicker">Each term</p><h3>Finalise results</h3><p>Generate, review, override with a reason, finalise and publish.</p></a>
  <a class="card" href="#/module-audit"><p class="card-kicker">When in doubt</p><h3>Read the audit trail</h3><p>Who changed what, when, and in which branch.</p></a>
</div>

<h2 id="leadership-watchouts">Watch-outs</h2>
<details class="faq"><summary>Two people share one administrator account</summary><div class="faq-body"><p>Every audit entry then points to one person, and offboarding one person breaks access for both. Create individual accounts and assign the role to each. Accounts are free to create; accountability is not.</p></div></details>
<details class="faq"><summary>An owner leaves the school</summary><div class="faq-body"><p>Before disabling the account, make sure at least one other active owner exists and can sign in with two-factor authentication. Otherwise nobody can export, delete or unlock assessment configuration.</p></div></details>
<details class="faq"><summary>A principal asks for "the same access as the administrator"</summary><div class="faq-body"><p>Ask which task is blocked. Granting the administrator role also grants user management, fee editing, payment reversal and announcement deletion. A narrow custom role is usually the better answer.</p></div></details>
<details class="faq"><summary>Results were published by mistake</summary><div class="faq-body"><p>An owner, administrator or principal can unpublish or return a result to draft. Record why in the override or correction reason so the audit trail explains the change.</p></div></details>
`
  });

  DOCS.add({
    slug: 'role-teaching',
    title: 'Teaching role guide',
    group: 'access',
    order: 3,
    summary: 'Teacher and class teacher: registers, scores, assigned classes, and the difference between the two seeded roles.',
    evidence: 'Verified against V22 grants, V35 and scheduling grants',
    body: `
<p class="lead">Teaching accounts are deliberately narrow. A teacher works with the sections and subjects they are assigned to; a class teacher adds a small amount of class-level administration.</p>

<h2 id="teacher-versus-class-teacher">Teacher versus class teacher</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Task</th><th>Teacher</th><th>Class teacher</th></tr></thead>
  <tbody>
    <tr><td>View students and parents</td><td>Yes</td><td>Yes</td></tr>
    <tr><td>Update a student record</td><td>No</td><td>Yes</td></tr>
    <tr><td>View classes, sections and subjects</td><td>Yes</td><td>Yes</td></tr>
    <tr><td>Update a section</td><td>No</td><td>Yes</td></tr>
    <tr><td>Mark and update attendance</td><td>Yes</td><td>Yes</td></tr>
    <tr><td>Export attendance</td><td>No</td><td>Yes</td></tr>
    <tr><td>Enter, upload and submit scores</td><td>Yes</td><td>Yes</td></tr>
    <tr><td>View, export and print results</td><td>Yes</td><td>Yes</td></tr>
    <tr><td>Create announcements</td><td>No</td><td>Yes</td></tr>
    <tr><td>Send notifications</td><td>No</td><td>Yes</td></tr>
    <tr><td>Create, publish, track and score assignments</td><td>Yes</td><td>Yes</td></tr>
    <tr><td>Archive assignments or view assignment reports</td><td>No</td><td>No</td></tr>
    <tr><td>Generate reports</td><td>View only</td><td>Generate and export</td></tr>
  </tbody>
</table>
</div>
<p class="small muted">Both roles also receive <code>ACADEMIC_SESSION_VIEW</code> and <code>TERM_VIEW</code>, <code>TIMETABLE_VIEW</code> and <code>ASSESSMENT_SCHEDULE_VIEW</code> through later migrations. <code>V60</code> adds the teaching subset of assignment permissions: view, create, update, publish, track and score; archiving and oversight reports stay with owner, administrator and principal. <code>V69</code> adds <code>REPORT_CARD_TEMPLATE_VIEW</code> and <code>REPORT_CARD_CUSTOM_DATA_ENTRY</code> so teachers can see the approved design and enter student-specific report information; only the owner and administrator can design, publish or assign templates.</p>

<h2 id="teacher">Teacher</h2>
<div class="role-card">
  <h3>Teacher <span class="badge brand">Built-in</span></h3>
  <span class="role-code">TEACHER</span>
  <p>Teaching, assessment, attendance and assigned academic operations. Can view students, parents, classes, sections and subjects; manage their own registers and scores; and read results.</p>
</div>
<h3>A teaching day in the product</h3>
<ol class="steps">
  <li><strong>Check My schedule.</strong><p>The personal timetable shows lessons and invigilation for the active branch. Use it before the first bell.</p></li>
  <li><strong>Take the register.</strong><p>Open <a href="#/module-attendance">Attendance</a>, choose the section and date, and save. Daily and subject registers are separate; a subject register needs a subject.</p></li>
  <li><strong>Enter scores when the setup is locked.</strong><p>Open <a href="#/module-grading">Scores &amp; grading</a> and the <strong>Enter scores</strong> tab. If score entry is unavailable, the assessment configuration is not locked yet.</p></li>
  <li><strong>Submit, then check.</strong><p>Submitting marks the scores ready for processing. It does not publish results. Report cards are generated and finalised separately by someone with result permissions.</p></li>
  <li><strong>Record assignment completion.</strong><p>Open <a href="#/module-assignments">Assignments</a>, publish prepared work, then mark students submitted or pending and add optional marks and feedback.</p></li>
  <li><strong>Read the news and your alerts.</strong><p>Announcements and notifications carry timetable changes, deadlines and cover arrangements.</p></li>
</ol>

<h2 id="class-teacher">Class teacher</h2>
<div class="role-card">
  <h3>Class teacher <span class="badge brand">Built-in</span></h3>
  <span class="role-code">CLASS_TEACHER</span>
  <p>Teacher responsibilities plus class-level management: student updates, section updates, attendance export, announcements, notification sending and report generation.</p>
</div>
<p>The class teacher is often the person who notices that a student's guardian phone number is wrong, that a section's capacity is wrong, or that a register has a gap. The extra permissions exist for that work, not for school-wide administration.</p>
<h3>Class-teacher checks</h3>
<ul>
  <li>Every student in the section has a linked parent or guardian, where the school expects one.</li>
  <li>The section's class teacher and subject teachers are correct.</li>
  <li>Attendance has no unexplained gaps for the term.</li>
  <li>Scores for the class are submitted before the term deadline.</li>
  <li>Parents have received the term's announcements and forms.</li>
</ul>

<h2 id="scope">Why a teacher may not see a class</h2>
<p>Permissions say <em>what</em> a person can do; the assignment says <em>where</em>. A teaching assignment can be limited to a class section, a whole class, a subject or an individual student. If a teacher can open Attendance but the section list is empty, the assignment is probably scoped to a different branch or section.</p>
<div class="callout tip">
  <p class="callout-title">Fix access at the assignment, not the role</p>
  <p>If a teacher needs one more section, add a resource limit or a second assignment. Do not grant <code>ATTENDANCE_MARK</code> to the whole school just to solve one missing class.</p>
</div>

<h2 id="limits">What teaching roles cannot do</h2>
<ul>
  <li>Create or edit classes, sections, subjects or sessions (view only).</li>
  <li>Manage assessment weights or unlock a locked configuration.</li>
  <li>Finalise, publish, unpublish or override results.</li>
  <li>Manage fees, record payments or issue receipts.</li>
  <li>Manage users, roles or branches.</li>
  <li>Delete attendance records or scores.</li>
</ul>
<p>If a teacher needs one of these for a specific task, grant the exact permission through a temporary custom role, with a date to remove it.</p>

<h2 id="teaching-problems">Common teaching problems</h2>
<details class="faq"><summary>Score entry says the assessment is not ready</summary><div class="faq-body"><p>The assessment configuration for that term, class and subject is not locked. An administrator or principal locks it under <strong>Assessment setup</strong>. Locking is deliberate: it freezes the weights before marks are entered.</p></div></details>
<details class="faq"><summary>The section list is empty when marking attendance</summary><div class="faq-body"><p>No sections exist in the active branch, or your assignment does not reach them. Check the branch switcher first, then ask an administrator to review the assignment's resource limits.</p></div></details>
<details class="faq"><summary>I can see a subject but not enter scores for it</summary><div class="faq-body"><p>Seeing a subject and being assigned to teach it are different. The curriculum assignment (section &rarr; Subjects &amp; teachers) decides who owns score entry. Ask for the subject to be assigned to you in that section.</p></div></details>
<details class="faq"><summary>My timetable is empty</summary><div class="faq-body"><p>The timetable may be unpublished, or the active branch may be wrong. A published timetable is required for personal schedules to show lessons.</p></div></details>
`
  });

  DOCS.add({
    slug: 'role-operations',
    title: 'Operations role guide',
    group: 'access',
    order: 4,
    summary: 'Accountant, front desk, HR manager and librarian: four narrow operational roles and the boundaries between them.',
    evidence: 'Verified against V22 grants and later migrations',
    body: `
<p class="lead">Operational roles are intentionally specialised. The accountant owns money, the front desk owns admissions and reception, HR owns people administration, and the librarian owns the library. None of them is a back-door administrator.</p>

<h2 id="accountant">Accountant</h2>
<div class="role-card">
  <h3>Accountant <span class="badge brand">Built-in</span></h3>
  <span class="role-code">ACCOUNTANT</span>
  <p>Fees, payments, receipts and financial reporting. Can view students and parents, manage the fee catalogue, record and update payments, reverse and refund, print receipts and export financial reports.</p>
</div>
<h3>What the accountant can do</h3>
<ul>
  <li>Create and edit fees and fee structures for a session.</li>
  <li>Record cash, bank transfer, card and USSD payments; verify a manual payment.</li>
  <li>Reverse a payment recorded by mistake, or refund money to the payer. Both require an amount and a reason.</li>
  <li>Generate and print receipts, and produce financial reports.</li>
</ul>
<h3>What the accountant cannot do</h3>
<ul>
  <li>Delete a fee (<code>FEE_DELETE</code> is not seeded). Archive it instead; existing bills stay as they are.</li>
  <li>Edit student or parent records, mark attendance, or change academic structure.</li>
  <li>Manage users, roles or branches.</li>
</ul>
<div class="callout warning">
  <p class="callout-title">Reversal is not deletion</p>
  <p>A reversed payment stays in the record with its reason. A refund returns money and is also recorded. Neither action erases history, and both should be explained to the payer.</p>
</div>
<p>Full procedure: <a href="#/workflow-fees">Bill and collect fees</a>.</p>

<h2 id="front-desk">Front desk</h2>
<div class="role-card">
  <h3>Front desk <span class="badge brand">Built-in</span></h3>
  <span class="role-code">FRONT_DESK</span>
  <p>Front-office student, parent and basic school operations. Can create and update students and parents, view staff and classes, view attendance, record payments and print receipts, and create announcements.</p>
</div>
<h3>The admissions desk</h3>
<ol class="steps">
  <li><strong>Find or create the family.</strong><p>Search Students and Parents before creating a duplicate. A parent can be linked to more than one child.</p></li>
  <li><strong>Enroll the student.</strong><p>Choose the session, term and section. If the section is not decided, enroll without it and place the student later.</p></li>
  <li><strong>Link the guardian.</strong><p>Without a linked parent, the family cannot see the child's results, attendance or bills.</p></li>
  <li><strong>Take the first payment if asked.</strong><p>Record it against the student, print the receipt, and explain that the balance appears on the Bills page.</p></li>
</ol>
<h3>Boundaries</h3>
<p>The front desk can see attendance but cannot mark it; can see fees and record payments but cannot manage the fee catalogue; can create announcements but not publish news. Those separations prevent reception from becoming a universal account.</p>

<h2 id="hr">HR manager</h2>
<div class="role-card">
  <h3>HR manager <span class="badge brand">Built-in</span></h3>
  <span class="role-code">HR_MANAGER</span>
  <p>Staff and user administration. Can create, update and delete staff, assign roles, view sensitive staff data, manage user accounts, assign and revoke roles, and read audit history.</p>
</div>
<h3>Onboarding a staff member</h3>
<ol class="steps">
  <li><strong>Create the staff record.</strong><p>Enter the person's details and a temporary password. Copy the password once; it is not shown again.</p></li>
  <li><strong>Assign a role with a scope.</strong><p>Choose one branch or the whole school. Add resource limits if the job is narrower than a campus.</p></li>
  <li><strong>Ask them to change the password.</strong><p>Then ask them to enable two-factor authentication on first sign-in.</p></li>
  <li><strong>Record the decision.</strong><p>Note which role was given and why. Audit history shows the change, but not the reasoning.</p></li>
</ol>
<h3>Offboarding</h3>
<ul>
  <li>Disable the user account rather than only deleting the staff record.</li>
  <li>Remove or revoke role assignments so a re-enabled account does not silently regain access.</li>
  <li>Reassign classes, subjects and class-teacher duties before the last day.</li>
  <li>Check that shared mailboxes or devices are not still signed in.</li>
</ul>
<div class="callout warning">
  <p class="callout-title">HR is a powerful role</p>
  <p>It can reset passwords, disable users, assign roles and read sensitive staff data. It is not a read-only personnel view. Give it to the person who actually administers staff accounts.</p>
</div>

<h2 id="librarian">Librarian</h2>
<div class="role-card">
  <h3>Librarian <span class="badge brand">Built-in</span></h3>
  <span class="role-code">LIBRARIAN</span>
  <p>Library operations. Can add and edit books, issue and return copies, and view library reports. Can view students and parents to identify borrowers.</p>
</div>
<h3>The library desk</h3>
<ul>
  <li><strong>Add a title</strong> with author, category, ISBN, publication year and number of copies.</li>
  <li><strong>Issue a copy</strong> to a borrower with a due date. A title with every copy out shows <strong>All copies out</strong>.</li>
  <li><strong>Return a copy</strong> from the Loans tab. Overdue loans are flagged.</li>
  <li><strong>Use the Report tab</strong> for titles, copies, on-shelf, out and overdue counts.</li>
</ul>
<p>The librarian cannot edit student records, manage fees, mark attendance or publish school-wide news.</p>

<h2 id="choosing">Choosing between operations roles</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>If the job is&hellip;</th><th>Use</th><th>Do not use</th></tr></thead>
  <tbody>
    <tr><td>Receiving money and printing receipts</td><td>Accountant</td><td>Front desk, unless reception also takes payments</td></tr>
    <tr><td>Admissions and guardian records</td><td>Front desk</td><td>HR manager</td></tr>
    <tr><td>Staff accounts and role assignment</td><td>HR manager</td><td>School administrator as a shortcut</td></tr>
    <tr><td>Books and loans</td><td>Librarian</td><td>Any teaching role</td></tr>
    <tr><td>Setting and tracking classwork</td><td>Teacher or class teacher (V60 subset)</td><td>Accountant or front desk; neither operations role receives assignment codes by default</td></tr>
  </tbody>
</table>
</div>
`
  });

  DOCS.add({
    slug: 'role-family',
    title: 'Family & learner guide',
    group: 'access',
    order: 5,
    summary: 'What parents and students can see, how the server limits them to their own family, and how to get help when something is missing.',
    evidence: 'Verified against V22 grants, data-scoping behaviour and family-facing pages',
    body: `
<p class="lead">Parent and student accounts are read-mostly. They can see results, attendance, bills, schedules, news and forms, and they can message the school. They cannot change academic records.</p>

<h2 id="what-you-see">What a family account can see</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Area</th><th>Parent</th><th>Student</th></tr></thead>
  <tbody>
    <tr><td>Dashboard</td><td>Yes</td><td>Yes</td></tr>
    <tr><td>My children / own schedule</td><td>Linked children</td><td>Own timetable and assessments</td></tr>
    <tr><td>Report cards</td><td>Linked children</td><td>Own results</td></tr>
    <tr><td>Attendance</td><td>Linked children</td><td>Own attendance</td></tr>
    <tr><td>Bills and payments</td><td>Linked children; online checkout</td><td>Own bills, where the school enables it</td></tr>
    <tr><td>Receipts</td><td>View and print</td><td>View and print</td></tr>
    <tr><td>News and announcements</td><td>Yes</td><td>Yes</td></tr>
    <tr><td>Assignments</td><td>Linked children, read only</td><td>No separate assignments page</td></tr>
    <tr><td>Messages</td><td>Read and send</td><td>Read and send</td></tr>
    <tr><td>Forms</td><td>Fill in published forms</td><td>Fill in published forms</td></tr>
    <tr><td>Notifications</td><td>Yes</td><td>Yes</td></tr>
  </tbody>
</table>
</div>

<div class="callout note">
  <p class="callout-title">Same codes, different data</p>
  <p>The seeded Parent and Student roles carry the same permission codes. What separates them is data scoping on the server: a parent reaches only linked children, and a student reaches only their own record. The permission code is the door; the relationship decides which rooms are behind it.</p>
</div>

<h2 id="parent-first-week">A parent's first week</h2>
<ol class="steps">
  <li><strong>Sign in and check the child link.</strong><p>Open <strong>My children</strong>. If a child is missing, the school has not linked your account to that student. Contact the front desk; you cannot create the link yourself.</p></li>
  <li><strong>Check the timetable and assessment schedule.</strong><p>Published schedules show lesson times and examination sessions. An empty schedule usually means nothing has been published for the current term yet.</p></li>
  <li><strong>Open the report card.</strong><p>Choose the child and term. If no report card appears, results for that term have not been generated or published.</p></li>
  <li><strong>Review bills.</strong><p>The Bills page shows billed, paid and balance due. Tick the bills you want to pay and use <strong>Pay online</strong>, or pay at the school and collect a receipt.</p></li>
  <li><strong>Fill in forms.</strong><p>The Forms page lists anything the school has published for you. A form that is not published is not visible.</p></li>
</ol>

<h2 id="student">A student's view</h2>
<p>A student account is for the learner's own information: schedule, assessment schedule, results, attendance, bills where enabled, news and forms. It is not a directory of other students, and it cannot see another learner's results.</p>

<h2 id="results">Reading a report card</h2>
<ul>
  <li><strong>Term and session</strong> are printed on the card. Check you opened the right term.</li>
  <li><strong>Subjects</strong> show the assessments that make up the total, the total score, the grade and any remark.</li>
  <li><strong>Attendance</strong> may be summarised on the card, depending on the school's document settings.</li>
  <li><strong>Draft versus final:</strong> a draft card is still being worked on. A finalised card is the school's official position for that term.</li>
  <li><strong>Download or print</strong> produces a PDF in the browser. The file is generated from the school's current branding.</li>
</ul>

<h2 id="money">Paying a bill</h2>
<ol class="steps">
  <li><strong>Open Bills and choose the child.</strong><p>The page shows each fee, what was billed, what was paid and the balance.</p></li>
  <li><strong>Tick the bills to pay.</strong><p>You can pay part of a bill by changing the amount, as long as it does not exceed the balance.</p></li>
  <li><strong>Choose Pay online.</strong><p>The school's payment provider opens a checkout page. The school does not see your card details.</p></li>
  <li><strong>Keep the receipt.</strong><p>After the payment is confirmed, the receipt is available from the Payments page. A pending payment may take time to verify.</p></li>
</ol>
<div class="callout warning">
  <p class="callout-title">If a payment is missing</p>
  <p>Do not pay twice. Send the school the payment reference and date. An accountant can verify a manual payment or explain whether the checkout is still pending.</p>
</div>

<h2 id="privacy">Privacy and your data</h2>
<p>The Legal agreements page lists the terms and policies that apply, and lets you send a data request to see, correct, move or delete personal data. Acceptance history is visible to roles with <code>LEGAL_VIEW</code>; your own request is available to you.</p>

<h2 id="family-problems">Common family problems</h2>
<details class="faq"><summary>My child is not listed</summary><div class="faq-body"><p>The account is not linked to that student. Children at another branch are still included once linked, so there is no need to switch branches in the parent portal. The front desk can link the guardian from the student record.</p></div></details>
<details class="faq"><summary>There is no report card for this term</summary><div class="faq-body"><p>Results are generated per class and term, then finalised. If teachers are still entering scores, the card will not exist yet. Ask the school when results are due.</p></div></details>
<details class="faq"><summary>I cannot see a form the school mentioned</summary><div class="faq-body"><p>Only published forms are visible. The form may still be a draft, may be scheduled to open later, or may be aimed at a different group.</p></div></details>
<details class="faq"><summary>I see another child's name in a dropdown</summary><div class="faq-body"><p>That would be a data-scoping defect, not a feature. Note the page, the account and the time, and report it to the school immediately through Support or the front desk.</p></div></details>
<details class="faq"><summary>Can I change my child's details?</summary><div class="faq-body"><p>No. Family accounts cannot edit student records. Send the correction to the school; the front desk or an administrator can update it and the change is auditable.</p></div></details>
`
  });

  DOCS.add({
    slug: 'permissions',
    title: 'Permission dictionary',
    group: 'access',
    order: 6,
    summary: 'Every permission code in the frontend catalogue, with its label, module, risk level and the seeded roles that hold it.',
    evidence: 'Generated from codes.ts; role grants merged from V22, V60, V64, V65, V69 and later migrations',
    body: `
<p class="lead">There are <strong>198 permission codes</strong> in the frontend catalogue. Each one is a single capability. This page is the reference: search by code or name, filter by module, and see which built-in roles receive it by default.</p>

<div class="callout note">
  <p class="callout-title">How to read a code</p>
  <p>The pattern is <code>AREA_ACTION</code>. <code>STUDENT_VIEW</code> views students; <code>STUDENT_DELETE</code> deletes them. <code>VIEW</code> is read-only, <code>CREATE</code>/<code>UPDATE</code>/<code>DELETE</code> change records, <code>MANAGE</code> configures a subsystem, <code>PUBLISH</code> makes something visible, and <code>OVERRIDE</code>/<code>UNLOCK</code>/<code>REFUND</code>/<code>REVERSE</code> are high-impact exceptions.</p>
</div>

<h2 id="dictionary">The dictionary</h2>
<div class="permission-tools">
  <input type="search" data-perm-search placeholder="Search code, name or module&hellip;" aria-label="Filter permissions">
  <select data-perm-module aria-label="Filter by module"><option value="">All modules</option></select>
  <label class="toggle"><input type="checkbox" data-perm-risk> High impact only</label>
  <label class="toggle"><input type="checkbox" data-perm-unassigned> Not in a seeded role</label>
</div>
<p class="permission-count">
  <span data-perm-count>Loading&hellip;</span>
  <button type="button" class="linklike" data-perm-csv>Download CSV</button>
</p>
<div class="table-wrap">
  <table class="perm-table">
    <thead><tr><th>Permission</th><th>Module</th><th>Impact</th><th>Seeded roles</th></tr></thead>
    <tbody data-perm-rows></tbody>
  </table>
</div>
<div class="perm-empty" data-perm-empty hidden>No permissions match those filters. Clear the search or choose a different module.</div>

<h2 id="impact">What "impact" means here</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Level</th><th>Typical codes</th><th>Why it matters</th></tr></thead>
  <tbody>
    <tr><td><span class="risk high"></span><strong>High</strong></td><td><code>*_DELETE</code>, <code>*_OVERRIDE</code>, <code>*_UNLOCK</code>, <code>*_REFUND</code>, <code>*_REVERSE</code>, <code>*_RESET_PASSWORD</code>, <code>*_EXPORT</code>, <code>*_VIEW_SENSITIVE</code>, <code>SCHOOL_DELETE</code></td><td>Destroys or exposes data, changes an official record, or moves money. Grant deliberately and review regularly.</td></tr>
    <tr><td><span class="risk medium"></span><strong>Medium</strong></td><td><code>*_CREATE</code>, <code>*_UPDATE</code>, <code>*_RECORD</code>, <code>*_MARK</code>, <code>*_ISSUE</code>, <code>*_RETURN</code>, <code>*_SEND</code>, <code>*_PUBLISH</code>, <code>*_GENERATE</code></td><td>Changes operational data or makes content visible. Reversible in most cases, but visible to others.</td></tr>
    <tr><td><span class="risk low"></span><strong>Low</strong></td><td><code>*_VIEW</code>, <code>*_REPORT</code>, <code>*_PRINT</code>, <code>DASHBOARD_VIEW</code></td><td>Reads or presents information. Still sensitive in aggregate, especially student and staff data.</td></tr>
  </tbody>
</table>
</div>

<h2 id="role-column">About the "Seeded roles" column</h2>
<p>The column shows the built-in roles that receive the code from the default grants. It is a starting point, not a live view of your school. Two important caveats:</p>
<ul>
  <li><strong>Schools can edit built-in roles.</strong> Your School Owner may have removed a permission from Teacher, or added one to Front desk. Check Roles &amp; permissions for the authoritative answer.</li>
  <li><strong>Assignments can be narrower than roles.</strong> A teacher may hold <code>STUDENT_VIEW</code> but be limited to two sections. The permission says what; the assignment says where.</li>
</ul>
<p>The filter <strong>Not in a seeded role</strong> is useful when auditing: a code that no built-in role holds must be granted through a custom role or an explicit edit, so it deserves a second look.</p>

<h2 id="unassigned">Codes that need attention</h2>
<p>Several areas were added after the original role seeds. Where a later migration granted the new codes, the role column reflects it. Where it did not, the code appears only under School Owner (who receives every permission) or under no built-in role at all. Examples to watch:</p>
<ul>
  <li><code>ROLE_DELETE</code> &mdash; not seeded to the administrator; only the owner holds it through the all-permissions rule.</li>
  <li><code>ASSESSMENT_CONFIG_UNLOCK</code> &mdash; owner only, by design.</li>
  <li><code>SCORE_DELETE</code> and <code>ATTENDANCE_DELETE</code> &mdash; no built-in teaching or administrative role holds them by default.</li>
  <li><code>PAYMENT_REFUND</code> &mdash; accountant and owner, not administrator.</li>
  <li><code>SCHOOL_EXPORT</code> and <code>SCHOOL_DELETE</code> &mdash; owner only.</li>
  <li><code>ORGANIZATION_DASHBOARD_VIEW</code> and the ten <code>GATE_*</code>/<code>PICKUP_*</code> codes &mdash; granted to School Owner by <code>V64</code> and <code>V65</code>. Every other role needs an explicit grant before the Organization overview or Gate menu appears.</li>
  <li><code>REPORT_CARD_TEMPLATE_CREATE</code>, <code>UPDATE</code>, <code>ACTIVATE</code> and <code>ASSIGN</code> &mdash; owner and administrator only by default (<code>V69</code>). Teaching roles receive template view and custom data entry, not design or activation.</li>
</ul>

<h2 id="db-only">One database permission is not in this catalogue</h2>
<div class="callout warning">
  <p class="callout-title">Known discrepancy: NOTIFICATION_ADMIN_MANAGE</p>
  <p>Migration <code>V48</code> adds <code>NOTIFICATION_ADMIN_MANAGE</code> ("Manage Administrative Notifications") and grants it to the School Owner. It is not present in the frontend permission catalogue (<code>codes.ts</code>), so it does not appear in the 198-row table. It is included in the owner's effective set and in the role counts on this site, but it cannot be ticked in the role editor until the catalogue is regenerated.</p>
</div>

<h2 id="using-the-dictionary">Using the dictionary in practice</h2>
<ol class="steps">
  <li><strong>Find the task.</strong><p>Search for the verb: "refund", "publish", "export". Read the matching label and code.</p></li>
  <li><strong>Check the impact.</strong><p>If it is high, ask who else already holds it and whether a narrower role exists.</p></li>
  <li><strong>Check the seeded roles.</strong><p>If the code is already in a built-in role, consider assigning that role with a narrow scope before creating a new one.</p></li>
  <li><strong>Grant, then verify.</strong><p>Add the code to a role, assign the role, and read the person's effective access. Do not assume the menu will change until the assignment is saved.</p></li>
</ol>
`
  });

  DOCS.add({
    slug: 'access-scopes',
    title: 'Branches, roles and scopes',
    group: 'access',
    order: 7,
    summary: 'How a person, a role and a place combine into effective access — and why the same person can be powerful in one campus and powerless in another.',
    evidence: 'Verified against V22 assignment schema, assign-role dialog and resource scope editor',
    body: `
<p class="lead">Access is not a property of a person. It is the result of an assignment: a role, given to a person, in a scope, optionally limited to specific classes, subjects or students.</p>

<figure>
  <img class="diagram" src="assets/diagrams/access-model.svg" alt="Diagram showing a user linked to role assignments; each assignment has a role, a scope and optional resource limits; roles contain permission codes; the effective permissions are the union of applicable assignments.">
  <figcaption><strong>The access equation.</strong> Effective permissions = the union of permissions from every assignment that applies to the active branch, narrowed by any resource limits on that assignment.</figcaption>
</figure>

<h2 id="organisations-and-branches">Organisation and branches</h2>
<p>An organisation is the school. A branch is a campus. Students, sections, fees and most operational records belong to a branch; roles, users and settings belong to the organisation. The branch switcher changes the working context without changing your account.</p>
<figure>
  <img class="diagram" src="assets/diagrams/org-branch.svg" alt="Diagram of one organisation containing three branches, with staff assignments scoped either to the whole organisation or to a single branch.">
  <figcaption><strong>One school, several campuses.</strong> A whole-school assignment applies everywhere; a branch assignment applies only when that branch is active.</figcaption>
</figure>

<h2 id="assignment-anatomy">Anatomy of an assignment</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Part</th><th>What it decides</th><th>Values seen in the product</th></tr></thead>
  <tbody>
    <tr><td><strong>User</strong></td><td>Who receives the access.</td><td>A staff member or a linked family account.</td></tr>
    <tr><td><strong>Role</strong></td><td>Which permissions are in the bundle.</td><td>Any active built-in or custom role.</td></tr>
    <tr><td><strong>Scope type</strong></td><td>Whether the assignment covers the organisation or one branch.</td><td><code>ORGANIZATION</code> or <code>BRANCH</code>.</td></tr>
    <tr><td><strong>Branch</strong></td><td>The campus for a branch-scoped assignment. Must be empty for an organisation-scoped one.</td><td>One of the school's branches.</td></tr>
    <tr><td><strong>Resource limits</strong></td><td>Narrows the assignment to specific classes, sections, subjects or students.</td><td>Class section, whole class, subject, student.</td></tr>
  </tbody>
</table>
</div>
<p>The database enforces the consistency rule: an organisation-scoped assignment has no branch, and a branch-scoped assignment must name one. The same user cannot hold the same role twice in the same scope.</p>
<div class="callout note">
  <p class="callout-title">Manual and derived resource limits</p>
  <p>Each resource limit row has a source. <strong>MANUAL</strong> means a school administrator granted it in the assignment dialog; <strong>DERIVED</strong> means it was backfilled from a teacher's real homeroom section, taught section, class or subject (<code>V61</code>). Later scope synchronisation can refresh derived rows when teaching assignments change, but it never removes manual rows. If a teacher loses access to a class they still teach, check both the curriculum assignment and the assignment's limits.</p>
</div>

<h2 id="assigning">Assigning a role in the product</h2>
<ol class="steps">
  <li><strong>Open the person.</strong><p>On Staff, open the row menu and choose <strong>Assign a role</strong>. On a user's detail page, the same action is available under access.</p></li>
  <li><strong>Choose the role.</strong><p>The picker shows the role's description and permission count. A role with no permissions is a warning sign.</p></li>
  <li><strong>Choose where it applies.</strong><p>People who can grant organisation-wide roles see <strong>One branch</strong> and <strong>Whole school</strong>. Everyone else can grant roles only in their own branches.</p></li>
  <li><strong>Optionally limit it.</strong><p>Choose <strong>Limit to a class, subject or student</strong> and add one or more restrictions. With no restrictions, the role applies to everything in the chosen scope.</p></li>
  <li><strong>Read the summary line.</strong><p>Before saving, the dialog states the result in one sentence: who gets which role, where, and what it is limited to. If that sentence is wrong, stop.</p></li>
</ol>

<div class="callout tip">
  <p class="callout-title">The summary line is the specification</p>
  <p>"Ada will have Class teacher in Greenfield Primary, limited to JSS 1 A and Mathematics" is unambiguous. If you cannot make the summary line match the job, the assignment is not ready.</p>
</div>

<h2 id="how-permissions-combine">How permissions combine</h2>
<ul>
  <li><strong>Union, not subtraction.</strong> If one assignment grants <code>STUDENT_VIEW</code> and another grants <code>STUDENT_UPDATE</code>, the person has both.</li>
  <li><strong>Branch filtering.</strong> An assignment scoped to another branch contributes nothing while this branch is active.</li>
  <li><strong>Resource limits narrow, they do not expand.</strong> Limiting an assignment to one section cannot give access to another section.</li>
  <li><strong>No explicit deny in the inspected tables.</strong> Access is built by adding grants; there is no deny rule to override them. To reduce access, remove the grant or the assignment.</li>
</ul>

<h2 id="scope-examples">Worked examples</h2>
<div class="table-wrap">
<table>
  <thead><tr><th>Situation</th><th>Assignment</th><th>Result</th></tr></thead>
  <tbody>
    <tr><td>Principal of one campus</td><td>Principal role, <strong>One branch</strong>, no limits</td><td>Principal permissions throughout that campus; none in the others.</td></tr>
    <tr><td>Teacher who covers two sections</td><td>Teacher role, <strong>One branch</strong>, limited to JSS 1 A and JSS 1 B</td><td>Can mark attendance and enter scores only for those sections.</td></tr>
    <tr><td>Owner who oversees all campuses</td><td>School Owner, <strong>Whole school</strong></td><td>All permissions in every branch.</td></tr>
    <tr><td>Accountant for the secondary campus only</td><td>Accountant, <strong>One branch</strong></td><td>Fees and payments for that campus; no access to primary campus money.</td></tr>
    <tr><td>Exams officer for Mathematics</td><td>Custom role with assessment permissions, limited to the subject Mathematics</td><td>Can manage assessment setup for Mathematics, not for other subjects.</td></tr>
  </tbody>
</table>
</div>

<h2 id="editing-roles">Editing a role versus editing an assignment</h2>
<p>These are different levers, and choosing the wrong one creates a lot of unintended access.</p>
<div class="two-col">
  <div class="card"><h3>Edit the role</h3><p>Changes what <em>everyone</em> who holds that role can do. Use it when the job itself has changed, or when the role is wrong for the school.</p></div>
  <div class="card"><h3>Edit the assignment</h3><p>Changes one person's access. Use it for a new class, a temporary cover arrangement, or a leaver. It does not affect anyone else.</p></div>
</div>

<h2 id="offboarding">Offboarding without loose ends</h2>
<ol class="steps">
  <li><strong>Remove future work.</strong><p>Reassign classes, subjects, class-teacher duties and timetables before the person's last day.</p></li>
  <li><strong>Revoke the assignments.</strong><p>Remove each role assignment. Removing only one may leave another role active.</p></li>
  <li><strong>Disable the user.</strong><p>Disabling prevents sign-in while keeping the audit trail and the person's history intact.</p></li>
  <li><strong>Check family links if relevant.</strong><p>A staff member who is also a parent may still need a parent assignment. Do not disable the account if it is their only route to their child's results.</p></li>
</ol>

<h2 id="scope-problems">When access looks wrong</h2>
<details class="faq"><summary>I switched branch and lost half the menu</summary><div class="faq-body"><p>Your assignments are branch-scoped. That is expected. Switch back, or ask for a whole-school assignment if the job genuinely spans campuses.</p></div></details>
<details class="faq"><summary>I have the permission but the button is missing</summary><div class="faq-body"><p>The screen may require an additional code, or the button may be hidden because a prerequisite state is missing (for example, a term is not selected). Check the module guide's permission list and the page's prerequisites.</p></div></details>
<details class="faq"><summary>A teacher can see every student</summary><div class="faq-body"><p>The assignment probably has no resource limits. Add limits for the sections or subjects they own, or create a narrower assignment and remove the broad one.</p></div></details>
<details class="faq"><summary>Can I give someone access for one day?</summary><div class="faq-body"><p>There is no time-limited assignment field in the inspected model. Create a narrow assignment and remove it afterwards. Put the removal in the calendar so it is not forgotten.</p></div></details>
<details class="faq"><summary>Why does an organisation-scoped assignment reject a branch?</summary><div class="faq-body"><p>The database enforces the pair: organisation scope means no branch, branch scope means exactly one branch. The form reflects that rule.</p></div></details>
`
  });
})();
