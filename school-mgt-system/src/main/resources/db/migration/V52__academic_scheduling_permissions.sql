-- V52__academic_scheduling_permissions.sql
--
-- Adds the timetable/assessment scheduling permission codes and grants them through the
-- existing dynamic RBAC tables. Existing ASSESSMENT_VIEW / ASSESSMENT_CREATE /
-- ASSESSMENT_UPDATE / ASSESSMENT_DELETE are reused rather than duplicated.

INSERT INTO permissions (code, name, description, module)
VALUES
    ('TIMETABLE_VIEW', 'View Timetables', 'View regular weekly timetables and personal schedules.', 'TIMETABLE'),
    ('TIMETABLE_CREATE', 'Create Timetables', 'Create a logical timetable for a branch, session and term.', 'TIMETABLE'),
    ('TIMETABLE_UPDATE', 'Update Timetables', 'Edit draft timetable versions and entries.', 'TIMETABLE'),
    ('TIMETABLE_DELETE', 'Delete Timetables', 'Archive draft timetable versions.', 'TIMETABLE'),
    ('TIMETABLE_PUBLISH', 'Publish Timetables', 'Validate and publish a timetable version.', 'TIMETABLE'),
    ('TIMETABLE_MANAGE_PERIODS', 'Manage Timetable Periods', 'Create, edit, deactivate and reorder school periods.', 'TIMETABLE'),
    ('TIMETABLE_MANAGE_ROOMS', 'Manage Timetable Rooms', 'Create and maintain classrooms and examination venues.', 'TIMETABLE'),
    ('TIMETABLE_VIEW_ALL', 'View All Timetables', 'View every class section timetable in the active branch.', 'TIMETABLE'),
    ('TIMETABLE_MANAGE_PUBLIC_ACCESS', 'Manage Public Timetable Access', 'Turn public timetable visibility and disclosure on or off.', 'TIMETABLE'),

    ('ASSESSMENT_PUBLISH', 'Publish Assessments', 'Validate and publish an assessment schedule version.', 'ASSESSMENTS'),
    ('ASSESSMENT_MANAGE_CANDIDATES', 'Manage Assessment Candidates', 'Derive, add, exclude and validate assessment candidates.', 'ASSESSMENTS'),
    ('ASSESSMENT_MANAGE_INVIGILATORS', 'Manage Assessment Invigilators', 'Assign and remove assessment invigilators.', 'ASSESSMENTS'),
    ('ASSESSMENT_MANAGE_VENUES', 'Manage Assessment Venues', 'Create and maintain assessment venues.', 'ASSESSMENTS'),
    ('ASSESSMENT_VIEW_ALL', 'View All Assessments', 'View every assessment in the active branch.', 'ASSESSMENTS'),
    ('ASSESSMENT_MANAGE_PUBLIC_ACCESS', 'Manage Public Assessment Access', 'Turn public assessment visibility and disclosure on or off.', 'ASSESSMENTS')
ON CONFLICT (code) DO NOTHING;

-- Full scheduling control for school leadership.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p ON p.code = ANY (ARRAY[
             'TIMETABLE_VIEW', 'TIMETABLE_CREATE', 'TIMETABLE_UPDATE', 'TIMETABLE_DELETE',
             'TIMETABLE_PUBLISH', 'TIMETABLE_MANAGE_PERIODS', 'TIMETABLE_MANAGE_ROOMS',
             'TIMETABLE_VIEW_ALL', 'TIMETABLE_MANAGE_PUBLIC_ACCESS',
             'ASSESSMENT_VIEW', 'ASSESSMENT_CREATE', 'ASSESSMENT_UPDATE', 'ASSESSMENT_DELETE',
             'ASSESSMENT_PUBLISH', 'ASSESSMENT_MANAGE_CANDIDATES', 'ASSESSMENT_MANAGE_INVIGILATORS',
             'ASSESSMENT_MANAGE_VENUES', 'ASSESSMENT_VIEW_ALL', 'ASSESSMENT_MANAGE_PUBLIC_ACCESS'
         ])
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL', 'VICE_PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- Teachers and class teachers can reach their own timetable/invigilation views.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p ON p.code = 'TIMETABLE_VIEW'
WHERE r.is_system_role = TRUE
  AND r.name IN ('TEACHER', 'CLASS_TEACHER')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- Read-only school roles may open the personal/class timetable screen.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p ON p.code = 'TIMETABLE_VIEW'
WHERE r.is_system_role = TRUE
  AND r.name IN ('ACCOUNTANT', 'FRONT_DESK', 'HR_MANAGER', 'LIBRARIAN', 'PARENT', 'STUDENT')
ON CONFLICT (role_id, permission_id) DO NOTHING;
