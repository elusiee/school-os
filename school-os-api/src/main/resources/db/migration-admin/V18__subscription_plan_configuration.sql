-- V18: platform-configurable plan commercial settings and the full entitlement catalogue.
-- Plan definitions remain data, not code. Every feature below maps to a real School OS capability.

ALTER TABLE plans
    ADD COLUMN IF NOT EXISTS support_level VARCHAR(40) NOT NULL DEFAULT 'STANDARD',
    ADD COLUMN IF NOT EXISTS trial_eligible BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS prices JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS academic_session_months INTEGER,
    ADD COLUMN IF NOT EXISTS billing_arrangement VARCHAR(40) NOT NULL DEFAULT 'FULL_UPFRONT';

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_plans_billing_arrangement') THEN
        ALTER TABLE plans
            ADD CONSTRAINT chk_plans_billing_arrangement
                CHECK (billing_arrangement IN ('FULL_UPFRONT', 'MONTHLY_INSTALMENTS'));
    END IF;
END $$;

-- Entitlement catalogue. All codes are editable from the platform Plan Resources page.
INSERT INTO plan_resources (code, name, type, unit, description, default_value)
VALUES
    ('organization_settings', 'Organization settings', 'FLAG', NULL, 'Edit school identity, appearance and document settings.', 'true'),
    ('branch_management', 'Branch management', 'FLAG', NULL, 'Create and manage campuses.', 'true'),
    ('user_management', 'User and staff management', 'FLAG', NULL, 'Create and manage school accounts.', 'true'),
    ('roles_permissions', 'Roles and permissions', 'FLAG', NULL, 'Create and assign school roles.', 'true'),
    ('custom_fields', 'Custom fields', 'FLAG', NULL, 'Define extra fields for people and forms.', 'true'),
    ('branding', 'Organization branding', 'FLAG', NULL, 'Change the school logo, colours and product name.', 'true'),
    ('file_management', 'File management', 'FLAG', NULL, 'Browse and manage uploaded school files.', 'true'),
    ('student_records', 'Student records', 'FLAG', NULL, 'View and manage student profiles.', 'true'),
    ('guardian_records', 'Guardian and parent records', 'FLAG', NULL, 'View and manage parents and guardians.', 'true'),
    ('admissions', 'Admissions', 'FLAG', NULL, 'Record and process student admissions.', 'true'),
    ('student_enrollment', 'Student enrollment', 'FLAG', NULL, 'Enroll students into sessions, classes and sections.', 'true'),
    ('academic_sessions', 'Academic sessions and terms', 'FLAG', NULL, 'Manage sessions and terms.', 'true'),
    ('classes_sections', 'Classes and class sections', 'FLAG', NULL, 'Manage classes and sections.', 'true'),
    ('subjects', 'Subjects', 'FLAG', NULL, 'Manage the subject catalogue.', 'true'),
    ('teaching_assignments', 'Teaching assignments', 'FLAG', NULL, 'Assign teachers to sections and subjects.', 'true'),
    ('timetables', 'Timetables', 'FLAG', NULL, 'Build and publish timetables.', 'true'),
    ('calendar', 'Calendar', 'FLAG', NULL, 'Use the school calendar.', 'true'),
    ('attendance', 'Attendance', 'FLAG', NULL, 'Record and review attendance.', 'true'),
    ('assessments', 'Assessments and examinations', 'FLAG', NULL, 'Create and schedule assessments.', 'true'),
    ('score_entry', 'Score entry', 'FLAG', NULL, 'Enter and submit student scores.', 'true'),
    ('grading', 'Grading', 'FLAG', NULL, 'Configure grading scales and weights.', 'true'),
    ('result_finalization', 'Result finalization', 'FLAG', NULL, 'Finalize term results.', 'true'),
    ('assignments_tracking', 'Assignments and completion tracking', 'FLAG', NULL, 'Set assignments and track completion.', 'true'),
    ('fee_catalogue', 'Fee catalogue', 'FLAG', NULL, 'Maintain fee structures.', 'true'),
    ('student_billing', 'Student billing', 'FLAG', NULL, 'Bill students and manage invoices.', 'true'),
    ('mass_billing', 'Mass billing', 'FLAG', NULL, 'Generate bills in bulk.', 'true'),
    ('payments', 'Payments', 'FLAG', NULL, 'Record and verify payments.', 'true'),
    ('receipts', 'Receipts', 'FLAG', NULL, 'Generate and print receipts.', 'true'),
    ('refunds', 'Refunds', 'FLAG', NULL, 'Reverse or refund payments.', 'true'),
    ('financial_reports', 'Financial reports', 'FLAG', NULL, 'View and export financial reports.', 'true'),
    ('online_checkout', 'Online checkout', 'FLAG', NULL, 'Use the configured online payment gateway.', 'true'),
    ('news', 'News', 'FLAG', NULL, 'Publish news posts.', 'true'),
    ('announcements', 'Announcements', 'FLAG', NULL, 'Send announcements to groups.', 'true'),
    ('internal_messages', 'Internal messages', 'FLAG', NULL, 'Use internal messaging.', 'true'),
    ('forms', 'Forms', 'FLAG', NULL, 'Build and fill in forms.', 'true'),
    ('in_app_notifications', 'In-app notifications', 'FLAG', NULL, 'Receive and manage in-app notifications.', 'true'),
    ('external_notifications', 'External notification delivery', 'FLAG', NULL, 'Deliver messages through configured external providers.', 'true'),
    ('library', 'Library catalogue and operations', 'FLAG', NULL, 'Use the library module.', 'true'),
    ('reports', 'Reports', 'FLAG', NULL, 'Create and download reports.', 'true'),
    ('report_export', 'Report export', 'FLAG', NULL, 'Download or print generated reports.', 'true'),
    ('audit_history', 'Audit history', 'FLAG', NULL, 'View the audit log.', 'true'),
    ('parent_portal', 'Parent portal', 'FLAG', NULL, 'Allow verified parent access.', 'true'),
    ('student_portal', 'Student portal', 'FLAG', NULL, 'Allow student access.', 'true'),
    ('support', 'Support functionality', 'FLAG', NULL, 'Create and view support tickets.', 'true')
ON CONFLICT (code) DO NOTHING;

-- A dedicated, editable trial plan. It is hidden from the school-facing catalogue.
INSERT INTO plans (name, code, description, price, currency, billing_interval,
                   is_active, is_public, trial_eligible, support_level,
                   academic_session_months, billing_arrangement)
VALUES ('Trial', 'TRIAL', 'Configurable 30-day trial entitlements for new schools.',
        0, 'NGN', 'CUSTOM', TRUE, FALSE, TRUE, 'COMMUNITY', 1, 'FULL_UPFRONT')
ON CONFLICT (code) DO NOTHING;

-- Give every plan a value for every new flag so existing and trial schools keep working.
-- Administrators can disable individual flags per plan afterwards.
INSERT INTO plan_resource_assignments (plan_id, resource_id, value)
SELECT p.id, r.id, COALESCE(r.default_value, 'true')
FROM plans p
CROSS JOIN plan_resources r
WHERE r.type = 'FLAG'
  AND r.code NOT IN ('report_card_generation', 'report_generation', 'student_bulk_import', 'asset_upload')
ON CONFLICT (plan_id, resource_id) DO NOTHING;

-- Trial resource caps are editable from the platform Plan Resources page.
WITH trial_limits(code, value) AS (
    VALUES ('max_users', '10'),
           ('max_students', '50'),
           ('max_branches', '1'),
           ('storage_limit_mb', '100')
)
INSERT INTO plan_resource_assignments (plan_id, resource_id, value)
SELECT p.id, r.id, trial_limits.value
FROM plans p
CROSS JOIN trial_limits
JOIN plan_resources r ON r.code = trial_limits.code
WHERE p.code = 'TRIAL'
ON CONFLICT (plan_id, resource_id) DO NOTHING;
