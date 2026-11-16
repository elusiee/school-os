-- V53__assessment_schedule_view_permission.sql
--
-- Dedicated read permission for personal assessment schedules. ASSESSMENT_VIEW belongs to the
-- grading domain and must not be granted to students/parents just so they can read a published
-- examination timetable.

INSERT INTO permissions (code, name, description, module)
VALUES ('ASSESSMENT_SCHEDULE_VIEW', 'View Assessment Schedule',
        'View published assessment and examination sessions relevant to the signed-in user or a linked child.',
        'ASSESSMENTS')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p ON p.code = 'ASSESSMENT_SCHEDULE_VIEW'
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL', 'VICE_PRINCIPAL',
                 'TEACHER', 'CLASS_TEACHER', 'STUDENT', 'PARENT')
ON CONFLICT (role_id, permission_id) DO NOTHING;
