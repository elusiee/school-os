-- V22__dynamic_rbac.sql
--
-- Dynamic multi-tenant RBAC
-- Replaces:
--   user_branch_roles.role           -> roles
--   user_branch_roles.permissions    -> role_permissions
--
-- Existing legacy role assignments are migrated:
--   TEACHER      -> TEACHER
--   ADMIN        -> SCHOOL_ADMINISTRATOR
--   PARENT       -> PARENT
--   ACCOUNTANT   -> ACCOUNTANT
--   SUPER_ADMIN  -> SCHOOL_OWNER
--
-- Scope:
--   ORGANIZATION = applies across the tenant
--   BRANCH       = applies only to one branch
--
-- IMPORTANT:
--   Spring Boot should authorize by permission code, not role name.
--   Role-management/delegation rules remain an application/service-layer concern.

BEGIN;

-- ============================================================
-- 1. PERMISSION CATALOGUE
-- ============================================================

CREATE TABLE permissions (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    code VARCHAR(100) NOT NULL,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(500),
    module VARCHAR(50) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_permissions_code UNIQUE (code)
);

INSERT INTO permissions (code, name, description, module) VALUES
('DASHBOARD_VIEW', 'View Dashboard', 'View dashboard and summary information', 'DASHBOARD'),

('STUDENT_VIEW', 'View Students', 'View student records', 'STUDENTS'),
('STUDENT_CREATE', 'Create Students', 'Create student records', 'STUDENTS'),
('STUDENT_UPDATE', 'Update Students', 'Update student records', 'STUDENTS'),
('STUDENT_DELETE', 'Delete Students', 'Delete student records', 'STUDENTS'),
('STUDENT_EXPORT', 'Export Students', 'Export student data', 'STUDENTS'),

('PARENT_VIEW', 'View Parents', 'View parent/guardian records', 'PARENTS'),
('PARENT_CREATE', 'Create Parents', 'Create parent/guardian records', 'PARENTS'),
('PARENT_UPDATE', 'Update Parents', 'Update parent/guardian records', 'PARENTS'),
('PARENT_DELETE', 'Delete Parents', 'Delete parent/guardian records', 'PARENTS'),

('STAFF_VIEW', 'View Staff', 'View staff records', 'STAFF'),
('STAFF_CREATE', 'Create Staff', 'Create staff records', 'STAFF'),
('STAFF_UPDATE', 'Update Staff', 'Update staff records', 'STAFF'),
('STAFF_DELETE', 'Delete Staff', 'Delete staff records', 'STAFF'),
('STAFF_ASSIGN_ROLE', 'Assign Staff Roles', 'Assign roles to staff users', 'STAFF'),
('STAFF_VIEW_SENSITIVE', 'View Sensitive Staff Data', 'View restricted staff information', 'STAFF'),

('USER_VIEW', 'View Users', 'View user accounts', 'USERS'),
('USER_CREATE', 'Create Users', 'Create user accounts', 'USERS'),
('USER_UPDATE', 'Update Users', 'Update user accounts', 'USERS'),
('USER_DISABLE', 'Disable Users', 'Disable user accounts', 'USERS'),
('USER_ENABLE', 'Enable Users', 'Enable user accounts', 'USERS'),
('USER_RESET_PASSWORD', 'Reset User Password', 'Reset passwords for user accounts', 'USERS'),

('ROLE_VIEW', 'View Roles', 'View roles', 'RBAC'),
('ROLE_CREATE', 'Create Roles', 'Create custom roles', 'RBAC'),
('ROLE_UPDATE', 'Update Roles', 'Update custom roles', 'RBAC'),
('ROLE_DELETE', 'Delete Roles', 'Delete custom roles', 'RBAC'),
('ROLE_ASSIGN', 'Assign Roles', 'Assign roles to users', 'RBAC'),
('ROLE_REVOKE', 'Revoke Roles', 'Remove roles from users', 'RBAC'),
('PERMISSION_VIEW', 'View Permissions', 'View available permissions', 'RBAC'),

('ACADEMIC_SESSION_VIEW', 'View Academic Sessions', 'View academic sessions', 'ACADEMICS'),
('ACADEMIC_SESSION_CREATE', 'Create Academic Sessions', 'Create academic sessions', 'ACADEMICS'),
('ACADEMIC_SESSION_UPDATE', 'Update Academic Sessions', 'Update academic sessions', 'ACADEMICS'),
('ACADEMIC_SESSION_DELETE', 'Delete Academic Sessions', 'Delete academic sessions', 'ACADEMICS'),

('TERM_VIEW', 'View Terms', 'View academic terms', 'ACADEMICS'),
('TERM_CREATE', 'Create Terms', 'Create academic terms', 'ACADEMICS'),
('TERM_UPDATE', 'Update Terms', 'Update academic terms', 'ACADEMICS'),
('TERM_DELETE', 'Delete Terms', 'Delete academic terms', 'ACADEMICS'),

('CLASS_VIEW', 'View Classes', 'View classes', 'ACADEMICS'),
('CLASS_CREATE', 'Create Classes', 'Create classes', 'ACADEMICS'),
('CLASS_UPDATE', 'Update Classes', 'Update classes', 'ACADEMICS'),
('CLASS_DELETE', 'Delete Classes', 'Delete classes', 'ACADEMICS'),

('CLASS_SECTION_VIEW', 'View Class Sections', 'View class sections', 'ACADEMICS'),
('CLASS_SECTION_CREATE', 'Create Class Sections', 'Create class sections', 'ACADEMICS'),
('CLASS_SECTION_UPDATE', 'Update Class Sections', 'Update class sections', 'ACADEMICS'),
('CLASS_SECTION_DELETE', 'Delete Class Sections', 'Delete class sections', 'ACADEMICS'),

('SUBJECT_VIEW', 'View Subjects', 'View subjects', 'ACADEMICS'),
('SUBJECT_CREATE', 'Create Subjects', 'Create subjects', 'ACADEMICS'),
('SUBJECT_UPDATE', 'Update Subjects', 'Update subjects', 'ACADEMICS'),
('SUBJECT_DELETE', 'Delete Subjects', 'Delete subjects', 'ACADEMICS'),

('CURRICULUM_VIEW', 'View Curriculum', 'View curriculum configuration', 'ACADEMICS'),
('CURRICULUM_MANAGE', 'Manage Curriculum', 'Create and update curriculum configuration', 'ACADEMICS'),

('ASSESSMENT_VIEW', 'View Assessments', 'View assessment configuration', 'ASSESSMENTS'),
('ASSESSMENT_CREATE', 'Create Assessments', 'Create assessment configuration', 'ASSESSMENTS'),
('ASSESSMENT_UPDATE', 'Update Assessments', 'Update assessment configuration', 'ASSESSMENTS'),
('ASSESSMENT_DELETE', 'Delete Assessments', 'Delete assessment configuration', 'ASSESSMENTS'),
('ASSESSMENT_CONFIG_VIEW', 'View Assessment Configuration', 'View assessment setup', 'ASSESSMENTS'),
('ASSESSMENT_CONFIG_MANAGE', 'Manage Assessment Configuration', 'Create and update assessment setup', 'ASSESSMENTS'),

('SCORE_VIEW', 'View Scores', 'View student scores', 'ASSESSMENTS'),
('SCORE_CREATE', 'Create Scores', 'Enter student scores', 'ASSESSMENTS'),
('SCORE_UPLOAD', 'Upload Scores', 'Bulk upload student scores', 'ASSESSMENTS'),
('SCORE_UPDATE', 'Update Scores', 'Update student scores', 'ASSESSMENTS'),
('SCORE_DELETE', 'Delete Scores', 'Delete student scores', 'ASSESSMENTS'),
('SCORE_SUBMIT', 'Submit Scores', 'Submit scores for processing/finalization', 'ASSESSMENTS'),

('RESULT_VIEW', 'View Results', 'View student results', 'RESULTS'),
('RESULT_GENERATE', 'Generate Results', 'Generate report card/results', 'RESULTS'),
('RESULT_UPDATE', 'Update Results', 'Update result data', 'RESULTS'),
('RESULT_PUBLISH', 'Publish Results', 'Publish finalized results', 'RESULTS'),
('RESULT_UNPUBLISH', 'Unpublish Results', 'Unpublish results', 'RESULTS'),
('RESULT_OVERRIDE', 'Override Results', 'Override result values', 'RESULTS'),
('RESULT_EXPORT', 'Export Results', 'Export results', 'RESULTS'),
('RESULT_PRINT', 'Print Results', 'Print results/report cards', 'RESULTS'),

('ATTENDANCE_VIEW', 'View Attendance', 'View attendance records', 'ATTENDANCE'),
('ATTENDANCE_MARK', 'Mark Attendance', 'Record attendance', 'ATTENDANCE'),
('ATTENDANCE_UPDATE', 'Update Attendance', 'Update attendance records', 'ATTENDANCE'),
('ATTENDANCE_DELETE', 'Delete Attendance', 'Delete attendance records', 'ATTENDANCE'),
('ATTENDANCE_REPORT', 'Attendance Reports', 'Generate attendance reports', 'ATTENDANCE'),
('ATTENDANCE_EXPORT', 'Export Attendance', 'Export attendance records', 'ATTENDANCE'),

('FEE_VIEW', 'View Fees', 'View fee structures', 'FINANCE'),
('FEE_CREATE', 'Create Fees', 'Create fee structures', 'FINANCE'),
('FEE_UPDATE', 'Update Fees', 'Update fee structures', 'FINANCE'),
('FEE_DELETE', 'Delete Fees', 'Delete fee structures', 'FINANCE'),

('FEE_STRUCTURE_VIEW', 'View Fee Structures', 'View fee structure configuration', 'FINANCE'),
('FEE_STRUCTURE_MANAGE', 'Manage Fee Structures', 'Create and update fee structures', 'FINANCE'),

('PAYMENT_VIEW', 'View Payments', 'View payments and transactions', 'FINANCE'),
('PAYMENT_RECORD', 'Record Payments', 'Record manual payments', 'FINANCE'),
('PAYMENT_UPDATE', 'Update Payments', 'Update payment records', 'FINANCE'),
('PAYMENT_REVERSE', 'Reverse Payments', 'Reverse transactions', 'FINANCE'),
('PAYMENT_REFUND', 'Refund Payments', 'Process refunds', 'FINANCE'),

('RECEIPT_VIEW', 'View Receipts', 'View payment receipts', 'FINANCE'),
('RECEIPT_GENERATE', 'Generate Receipts', 'Generate receipts', 'FINANCE'),
('RECEIPT_PRINT', 'Print Receipts', 'Print receipts', 'FINANCE'),

('FINANCIAL_REPORT_VIEW', 'View Financial Reports', 'View financial reports', 'FINANCE'),
('FINANCIAL_REPORT_GENERATE', 'Generate Financial Reports', 'Generate financial reports', 'FINANCE'),
('FINANCIAL_REPORT_EXPORT', 'Export Financial Reports', 'Export financial reports', 'FINANCE'),

('ANNOUNCEMENT_VIEW', 'View Announcements', 'View announcements', 'COMMUNICATION'),
('ANNOUNCEMENT_CREATE', 'Create Announcements', 'Create announcements', 'COMMUNICATION'),
('ANNOUNCEMENT_UPDATE', 'Update Announcements', 'Update announcements', 'COMMUNICATION'),
('ANNOUNCEMENT_DELETE', 'Delete Announcements', 'Delete announcements', 'COMMUNICATION'),
('ANNOUNCEMENT_PUBLISH', 'Publish Announcements', 'Publish announcements', 'COMMUNICATION'),
('MESSAGE_VIEW', 'View Messages', 'View internal messages', 'COMMUNICATION'),
('MESSAGE_SEND', 'Send Messages', 'Send internal messages', 'COMMUNICATION'),

('REPORT_VIEW', 'View Reports', 'View reports', 'REPORTS'),
('REPORT_GENERATE', 'Generate Reports', 'Generate reports', 'REPORTS'),
('REPORT_EXPORT', 'Export Reports', 'Export reports', 'REPORTS'),
('REPORT_PRINT', 'Print Reports', 'Print reports', 'REPORTS'),

('BOOK_VIEW', 'View Books', 'View library books', 'LIBRARY'),
('BOOK_CREATE', 'Create Books', 'Add library books', 'LIBRARY'),
('BOOK_UPDATE', 'Update Books', 'Update library books', 'LIBRARY'),
('BOOK_DELETE', 'Delete Books', 'Delete library books', 'LIBRARY'),
('BOOK_ISSUE', 'Issue Books', 'Issue books to users', 'LIBRARY'),
('BOOK_RETURN', 'Return Books', 'Record returned books', 'LIBRARY'),
('LIBRARY_REPORT_VIEW', 'View Library Reports', 'View library reports', 'LIBRARY'),

('SCHOOL_VIEW', 'View School', 'View school information', 'SCHOOL'),
('SCHOOL_UPDATE', 'Update School', 'Update school information', 'SCHOOL'),
('BRANCH_VIEW', 'View Branches', 'View school branches', 'SCHOOL'),
('BRANCH_CREATE', 'Create Branches', 'Create school branches', 'SCHOOL'),
('BRANCH_UPDATE', 'Update Branches', 'Update school branches', 'SCHOOL'),
('BRANCH_DELETE', 'Delete Branches', 'Delete school branches', 'SCHOOL'),
('SCHOOL_SETTINGS_VIEW', 'View School Settings', 'View school settings', 'SCHOOL'),
('SCHOOL_SETTINGS_UPDATE', 'Update School Settings', 'Update school settings', 'SCHOOL'),

('CALENDAR_VIEW', 'View Calendar', 'View school calendar', 'CALENDAR'),
('CALENDAR_CREATE', 'Create Calendar Events', 'Create calendar events', 'CALENDAR'),
('CALENDAR_UPDATE', 'Update Calendar Events', 'Update calendar events', 'CALENDAR'),
('CALENDAR_DELETE', 'Delete Calendar Events', 'Delete calendar events', 'CALENDAR'),

('NOTIFICATION_VIEW', 'View Notifications', 'View notifications', 'NOTIFICATIONS'),
('NOTIFICATION_SEND', 'Send Notifications', 'Send notifications', 'NOTIFICATIONS'),
('NOTIFICATION_MANAGE', 'Manage Notifications', 'Manage notification configuration', 'NOTIFICATIONS'),

('AUDIT_LOG_VIEW', 'View Audit Logs', 'View system audit logs', 'AUDIT');

-- ============================================================
-- 2. TENANT-OWNED ROLES
-- ============================================================

CREATE TABLE roles (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    is_system_role BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_roles_organization
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE,

    CONSTRAINT uq_roles_org_name
        UNIQUE (organization_id, name)
);

CREATE INDEX idx_roles_organization ON roles (organization_id);

-- ============================================================
-- 3. ROLE -> PERMISSION
-- ============================================================

CREATE TABLE role_permissions (
    role_id UUID NOT NULL,
    permission_id UUID NOT NULL,

    PRIMARY KEY (role_id, permission_id),

    CONSTRAINT fk_role_permissions_role
        FOREIGN KEY (role_id)
        REFERENCES roles(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_role_permissions_permission
        FOREIGN KEY (permission_id)
        REFERENCES permissions(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_role_permissions_permission ON role_permissions (permission_id);

-- ============================================================
-- 4. USER -> ROLE ASSIGNMENT
-- ============================================================

CREATE TABLE user_role_assignments (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID NOT NULL,
    role_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    branch_id UUID,
    scope_type VARCHAR(20) NOT NULL DEFAULT 'BRANCH',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_ura_user
        FOREIGN KEY (user_id)
        REFERENCES users(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_ura_role
        FOREIGN KEY (role_id)
        REFERENCES roles(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_ura_organization
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE,

    CONSTRAINT fk_ura_branch_org
        FOREIGN KEY (branch_id, organization_id)
        REFERENCES branches(id, organization_id)
        ON DELETE CASCADE,

    CONSTRAINT chk_ura_scope_type
        CHECK (scope_type IN ('ORGANIZATION', 'BRANCH')),

    CONSTRAINT chk_ura_scope_consistency
        CHECK (
            (scope_type = 'ORGANIZATION' AND branch_id IS NULL)
            OR
            (scope_type = 'BRANCH' AND branch_id IS NOT NULL)
        )
);

CREATE UNIQUE INDEX uq_user_role_assignment_scope
    ON user_role_assignments (user_id, role_id, branch_id) NULLS NOT DISTINCT;

CREATE INDEX idx_ura_user ON user_role_assignments (user_id);
CREATE INDEX idx_ura_org ON user_role_assignments (organization_id);
CREATE INDEX idx_ura_branch ON user_role_assignments (branch_id);
CREATE INDEX idx_ura_role ON user_role_assignments (role_id);

-- ============================================================
-- 5. SEED DEFAULT SYSTEM ROLES FOR EVERY ORGANIZATION
-- ============================================================

INSERT INTO roles (organization_id, name, description, is_system_role)
SELECT
    o.id,
    r.name,
    r.description,
    TRUE
FROM organizations o
CROSS JOIN (
    VALUES
        ('SCHOOL_OWNER', 'Full control over the organization and all school operations'),
        ('SCHOOL_ADMINISTRATOR', 'Administrative and operational management of the school'),
        ('PRINCIPAL', 'Academic and school-wide operational oversight'),
        ('VICE_PRINCIPAL', 'Academic and operational management with delegated authority'),
        ('TEACHER', 'Teaching, assessment, attendance and assigned academic operations'),
        ('CLASS_TEACHER', 'Teacher responsibilities plus class-level management'),
        ('ACCOUNTANT', 'Fees, payments, receipts and financial reporting'),
        ('FRONT_DESK', 'Front-office student, parent and basic school operations'),
        ('HR_MANAGER', 'Staff and user administration'),
        ('LIBRARIAN', 'Library operations'),
        ('PARENT', 'Access to the parent''s linked children and related information'),
        ('STUDENT', 'Access to the student''s own academic and school information')
) AS r(name, description)
ON CONFLICT (organization_id, name) DO NOTHING;

-- ============================================================
-- 6. SEED DEFAULT ROLE PERMISSIONS
-- ============================================================

-- Owner gets every permission.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.name = 'SCHOOL_OWNER'
ON CONFLICT DO NOTHING;

-- School administrator.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'DASHBOARD_VIEW',
    'STUDENT_VIEW','STUDENT_CREATE','STUDENT_UPDATE','STUDENT_DELETE','STUDENT_EXPORT',
    'PARENT_VIEW','PARENT_CREATE','PARENT_UPDATE','PARENT_DELETE',
    'STAFF_VIEW','STAFF_CREATE','STAFF_UPDATE','STAFF_DELETE','STAFF_ASSIGN_ROLE',
    'USER_VIEW','USER_CREATE','USER_UPDATE','USER_DISABLE','USER_ENABLE','USER_RESET_PASSWORD',
    'ROLE_VIEW','ROLE_CREATE','ROLE_UPDATE','ROLE_ASSIGN','ROLE_REVOKE','PERMISSION_VIEW',
    'ACADEMIC_SESSION_VIEW','ACADEMIC_SESSION_CREATE','ACADEMIC_SESSION_UPDATE',
    'TERM_VIEW','TERM_CREATE','TERM_UPDATE',
    'CLASS_VIEW','CLASS_CREATE','CLASS_UPDATE',
    'CLASS_SECTION_VIEW','CLASS_SECTION_CREATE','CLASS_SECTION_UPDATE',
    'SUBJECT_VIEW','SUBJECT_CREATE','SUBJECT_UPDATE',
    'CURRICULUM_VIEW','CURRICULUM_MANAGE',
    'ASSESSMENT_VIEW','ASSESSMENT_CREATE','ASSESSMENT_UPDATE',
    'ASSESSMENT_CONFIG_VIEW','ASSESSMENT_CONFIG_MANAGE',
    'SCORE_VIEW','SCORE_UPLOAD','SCORE_UPDATE','SCORE_SUBMIT',
    'RESULT_VIEW','RESULT_GENERATE','RESULT_UPDATE','RESULT_PUBLISH','RESULT_UNPUBLISH',
    'RESULT_OVERRIDE','RESULT_EXPORT','RESULT_PRINT',
    'ATTENDANCE_VIEW','ATTENDANCE_MARK','ATTENDANCE_UPDATE','ATTENDANCE_REPORT','ATTENDANCE_EXPORT',
    'FEE_VIEW','FEE_CREATE','FEE_UPDATE',
    'FEE_STRUCTURE_VIEW','FEE_STRUCTURE_MANAGE',
    'PAYMENT_VIEW','PAYMENT_RECORD','PAYMENT_UPDATE','PAYMENT_REVERSE',
    'RECEIPT_VIEW','RECEIPT_GENERATE','RECEIPT_PRINT',
    'FINANCIAL_REPORT_VIEW','FINANCIAL_REPORT_GENERATE','FINANCIAL_REPORT_EXPORT',
    'ANNOUNCEMENT_VIEW','ANNOUNCEMENT_CREATE','ANNOUNCEMENT_UPDATE','ANNOUNCEMENT_DELETE','ANNOUNCEMENT_PUBLISH',
    'MESSAGE_VIEW','MESSAGE_SEND',
    'REPORT_VIEW','REPORT_GENERATE','REPORT_EXPORT','REPORT_PRINT',
    'BOOK_VIEW','BOOK_CREATE','BOOK_UPDATE','BOOK_DELETE','BOOK_ISSUE','BOOK_RETURN','LIBRARY_REPORT_VIEW',
    'SCHOOL_VIEW','SCHOOL_UPDATE',
    'BRANCH_VIEW','BRANCH_CREATE','BRANCH_UPDATE',
    'SCHOOL_SETTINGS_VIEW','SCHOOL_SETTINGS_UPDATE',
    'CALENDAR_VIEW','CALENDAR_CREATE','CALENDAR_UPDATE','CALENDAR_DELETE',
    'NOTIFICATION_VIEW','NOTIFICATION_SEND','NOTIFICATION_MANAGE',
    'AUDIT_LOG_VIEW'
])
WHERE r.name = 'SCHOOL_ADMINISTRATOR'
ON CONFLICT DO NOTHING;

-- Principal.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'DASHBOARD_VIEW',
    'STUDENT_VIEW','STUDENT_CREATE','STUDENT_UPDATE','STUDENT_EXPORT',
    'PARENT_VIEW','PARENT_CREATE','PARENT_UPDATE',
    'STAFF_VIEW','STAFF_VIEW_SENSITIVE',
    'ACADEMIC_SESSION_VIEW','TERM_VIEW',
    'CLASS_VIEW','CLASS_SECTION_VIEW','SUBJECT_VIEW','CURRICULUM_VIEW',
    'ASSESSMENT_VIEW','ASSESSMENT_CONFIG_VIEW','ASSESSMENT_CONFIG_MANAGE',
    'SCORE_VIEW','SCORE_UPDATE','SCORE_SUBMIT',
    'RESULT_VIEW','RESULT_GENERATE','RESULT_UPDATE','RESULT_PUBLISH','RESULT_UNPUBLISH',
    'RESULT_OVERRIDE','RESULT_EXPORT','RESULT_PRINT',
    'ATTENDANCE_VIEW','ATTENDANCE_REPORT','ATTENDANCE_EXPORT',
    'FEE_VIEW','FEE_STRUCTURE_VIEW',
    'PAYMENT_VIEW','RECEIPT_VIEW',
    'FINANCIAL_REPORT_VIEW','FINANCIAL_REPORT_GENERATE','FINANCIAL_REPORT_EXPORT',
    'ANNOUNCEMENT_VIEW','ANNOUNCEMENT_CREATE','ANNOUNCEMENT_UPDATE','ANNOUNCEMENT_PUBLISH',
    'MESSAGE_VIEW','MESSAGE_SEND',
    'REPORT_VIEW','REPORT_GENERATE','REPORT_EXPORT','REPORT_PRINT',
    'SCHOOL_VIEW','BRANCH_VIEW',
    'CALENDAR_VIEW','CALENDAR_CREATE','CALENDAR_UPDATE',
    'NOTIFICATION_VIEW','NOTIFICATION_SEND',
    'AUDIT_LOG_VIEW'
])
WHERE r.name = 'PRINCIPAL'
ON CONFLICT DO NOTHING;

-- Vice principal.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'DASHBOARD_VIEW',
    'STUDENT_VIEW','STUDENT_CREATE','STUDENT_UPDATE','STUDENT_EXPORT',
    'PARENT_VIEW','PARENT_CREATE','PARENT_UPDATE',
    'STAFF_VIEW',
    'ACADEMIC_SESSION_VIEW','TERM_VIEW',
    'CLASS_VIEW','CLASS_SECTION_VIEW','SUBJECT_VIEW','CURRICULUM_VIEW',
    'ASSESSMENT_VIEW','ASSESSMENT_CONFIG_VIEW',
    'SCORE_VIEW','SCORE_UPDATE','SCORE_SUBMIT',
    'RESULT_VIEW','RESULT_GENERATE','RESULT_UPDATE','RESULT_PUBLISH',
    'RESULT_EXPORT','RESULT_PRINT',
    'ATTENDANCE_VIEW','ATTENDANCE_REPORT','ATTENDANCE_EXPORT',
    'FEE_VIEW','PAYMENT_VIEW','RECEIPT_VIEW',
    'ANNOUNCEMENT_VIEW','ANNOUNCEMENT_CREATE','ANNOUNCEMENT_UPDATE','ANNOUNCEMENT_PUBLISH',
    'MESSAGE_VIEW','MESSAGE_SEND',
    'REPORT_VIEW','REPORT_GENERATE','REPORT_EXPORT','REPORT_PRINT',
    'CALENDAR_VIEW','CALENDAR_CREATE','CALENDAR_UPDATE',
    'NOTIFICATION_VIEW','NOTIFICATION_SEND'
])
WHERE r.name = 'VICE_PRINCIPAL'
ON CONFLICT DO NOTHING;

-- Teacher.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'DASHBOARD_VIEW',
    'STUDENT_VIEW',
    'PARENT_VIEW',
    'CLASS_VIEW','CLASS_SECTION_VIEW','SUBJECT_VIEW',
    'ASSESSMENT_VIEW','ASSESSMENT_CONFIG_VIEW',
    'SCORE_VIEW','SCORE_CREATE','SCORE_UPLOAD','SCORE_UPDATE','SCORE_SUBMIT',
    'RESULT_VIEW','RESULT_EXPORT','RESULT_PRINT',
    'ATTENDANCE_VIEW','ATTENDANCE_MARK','ATTENDANCE_UPDATE','ATTENDANCE_REPORT',
    'ANNOUNCEMENT_VIEW',
    'MESSAGE_VIEW','MESSAGE_SEND',
    'REPORT_VIEW',
    'NOTIFICATION_VIEW'
])
WHERE r.name = 'TEACHER'
ON CONFLICT DO NOTHING;

-- Class teacher.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'DASHBOARD_VIEW',
    'STUDENT_VIEW','STUDENT_UPDATE',
    'PARENT_VIEW',
    'CLASS_VIEW','CLASS_SECTION_VIEW','CLASS_SECTION_UPDATE','SUBJECT_VIEW',
    'ASSESSMENT_VIEW','ASSESSMENT_CONFIG_VIEW',
    'SCORE_VIEW','SCORE_CREATE','SCORE_UPLOAD','SCORE_UPDATE','SCORE_SUBMIT',
    'RESULT_VIEW','RESULT_EXPORT','RESULT_PRINT',
    'ATTENDANCE_VIEW','ATTENDANCE_MARK','ATTENDANCE_UPDATE','ATTENDANCE_REPORT','ATTENDANCE_EXPORT',
    'ANNOUNCEMENT_VIEW','ANNOUNCEMENT_CREATE',
    'MESSAGE_VIEW','MESSAGE_SEND',
    'REPORT_VIEW','REPORT_GENERATE','REPORT_EXPORT',
    'NOTIFICATION_VIEW','NOTIFICATION_SEND'
])
WHERE r.name = 'CLASS_TEACHER'
ON CONFLICT DO NOTHING;

-- Accountant.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'DASHBOARD_VIEW',
    'STUDENT_VIEW',
    'PARENT_VIEW',
    'FEE_VIEW','FEE_CREATE','FEE_UPDATE',
    'FEE_STRUCTURE_VIEW','FEE_STRUCTURE_MANAGE',
    'PAYMENT_VIEW','PAYMENT_RECORD','PAYMENT_UPDATE','PAYMENT_REVERSE','PAYMENT_REFUND',
    'RECEIPT_VIEW','RECEIPT_GENERATE','RECEIPT_PRINT',
    'FINANCIAL_REPORT_VIEW','FINANCIAL_REPORT_GENERATE','FINANCIAL_REPORT_EXPORT',
    'REPORT_VIEW','REPORT_GENERATE','REPORT_EXPORT','REPORT_PRINT',
    'NOTIFICATION_VIEW'
])
WHERE r.name = 'ACCOUNTANT'
ON CONFLICT DO NOTHING;

-- Front desk.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'DASHBOARD_VIEW',
    'STUDENT_VIEW','STUDENT_CREATE','STUDENT_UPDATE',
    'PARENT_VIEW','PARENT_CREATE','PARENT_UPDATE',
    'STAFF_VIEW',
    'CLASS_VIEW','CLASS_SECTION_VIEW',
    'ATTENDANCE_VIEW',
    'FEE_VIEW','PAYMENT_VIEW','PAYMENT_RECORD',
    'RECEIPT_VIEW','RECEIPT_GENERATE','RECEIPT_PRINT',
    'ANNOUNCEMENT_VIEW','ANNOUNCEMENT_CREATE',
    'MESSAGE_VIEW','MESSAGE_SEND',
    'REPORT_VIEW',
    'NOTIFICATION_VIEW'
])
WHERE r.name = 'FRONT_DESK'
ON CONFLICT DO NOTHING;

-- HR manager.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'DASHBOARD_VIEW',
    'STAFF_VIEW','STAFF_CREATE','STAFF_UPDATE','STAFF_DELETE','STAFF_ASSIGN_ROLE','STAFF_VIEW_SENSITIVE',
    'USER_VIEW','USER_CREATE','USER_UPDATE','USER_DISABLE','USER_ENABLE','USER_RESET_PASSWORD',
    'ROLE_VIEW','ROLE_ASSIGN','ROLE_REVOKE',
    'REPORT_VIEW','REPORT_GENERATE','REPORT_EXPORT',
    'ANNOUNCEMENT_VIEW',
    'MESSAGE_VIEW','MESSAGE_SEND',
    'NOTIFICATION_VIEW','NOTIFICATION_SEND',
    'AUDIT_LOG_VIEW'
])
WHERE r.name = 'HR_MANAGER'
ON CONFLICT DO NOTHING;

-- Librarian.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'DASHBOARD_VIEW',
    'STUDENT_VIEW','PARENT_VIEW',
    'BOOK_VIEW','BOOK_CREATE','BOOK_UPDATE','BOOK_DELETE','BOOK_ISSUE','BOOK_RETURN',
    'LIBRARY_REPORT_VIEW',
    'REPORT_VIEW','REPORT_GENERATE',
    'ANNOUNCEMENT_VIEW',
    'MESSAGE_VIEW',
    'NOTIFICATION_VIEW'
])
WHERE r.name = 'LIBRARIAN'
ON CONFLICT DO NOTHING;

-- Parent.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'DASHBOARD_VIEW',
    'STUDENT_VIEW',
    'RESULT_VIEW','RESULT_PRINT','RESULT_EXPORT',
    'ATTENDANCE_VIEW',
    'FEE_VIEW','PAYMENT_VIEW',
    'RECEIPT_VIEW','RECEIPT_PRINT',
    'ANNOUNCEMENT_VIEW',
    'MESSAGE_VIEW','MESSAGE_SEND',
    'NOTIFICATION_VIEW'
])
WHERE r.name = 'PARENT'
ON CONFLICT DO NOTHING;

-- Student.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'DASHBOARD_VIEW',
    'STUDENT_VIEW',
    'RESULT_VIEW','RESULT_PRINT','RESULT_EXPORT',
    'ATTENDANCE_VIEW',
    'FEE_VIEW','PAYMENT_VIEW',
    'RECEIPT_VIEW','RECEIPT_PRINT',
    'ANNOUNCEMENT_VIEW',
    'MESSAGE_VIEW','MESSAGE_SEND',
    'NOTIFICATION_VIEW'
])
WHERE r.name = 'STUDENT'
ON CONFLICT DO NOTHING;

-- ============================================================
-- 7. MIGRATE EXISTING USER/BRANCH/ROLE ASSIGNMENTS
-- ============================================================

INSERT INTO user_role_assignments (
    user_id,
    role_id,
    organization_id,
    branch_id,
    scope_type,
    created_at
)
SELECT
    ubr.user_id,
    r.id,
    ubr.organization_id,
    ubr.branch_id,
    'BRANCH',
    ubr.created_at
FROM user_branch_roles ubr
JOIN roles r
    ON r.organization_id = ubr.organization_id
   AND r.name = CASE ubr.role::text
        WHEN 'TEACHER' THEN 'TEACHER'
        WHEN 'ADMIN' THEN 'SCHOOL_ADMINISTRATOR'
        WHEN 'PARENT' THEN 'PARENT'
        WHEN 'ACCOUNTANT' THEN 'ACCOUNTANT'
        WHEN 'SUPER_ADMIN' THEN 'SCHOOL_OWNER'
    END
ON CONFLICT DO NOTHING;

-- ============================================================
-- 8. NOTIFICATIONS: ADD DIRECT USER TARGETING
-- ============================================================

ALTER TABLE internal_notifications
    ADD COLUMN target_user_id UUID;

ALTER TABLE internal_notifications
    ADD CONSTRAINT fk_internal_notifications_target_user
    FOREIGN KEY (target_user_id)
    REFERENCES users(id)
    ON DELETE CASCADE;

CREATE INDEX idx_internal_notifications_target_user
    ON internal_notifications (target_user_id);

-- ============================================================
-- 9. REMOVE LEGACY RBAC TABLE / ENUM
-- ============================================================

DROP TABLE user_branch_roles;

DROP TYPE user_role_enum;

COMMIT;
