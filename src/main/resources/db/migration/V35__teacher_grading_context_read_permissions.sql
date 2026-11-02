-- Add the read-only academic context permissions required by the subject markbook.
-- Install as the next unused Flyway version in the Spring Boot backend.
-- These permissions let teachers select sessions and inspect term status; they do not
-- grant assessment configuration management or score creation/submission by themselves.

BEGIN;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = ANY (ARRAY[
    'ACADEMIC_SESSION_VIEW',
    'TERM_VIEW'
])
WHERE r.is_system_role = TRUE
  AND r.name IN ('TEACHER', 'CLASS_TEACHER')
ON CONFLICT DO NOTHING;

COMMIT;
