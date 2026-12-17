
-- V88__grant_careers_evaluation_permissions_to_school_owner.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Reconstructed from V87 evaluation permissions
-- and the existing School OS RBAC grant pattern.
-- Original Flyway checksum: 485009754
-- Expected prerequisite: V87 evaluation permissions.

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'CAREER_EVALUATION_TEMPLATE_MANAGE',
    'CAREER_EVALUATION_VIEW',
    'CAREER_EVALUATION_SUBMIT'
)
WHERE r.name = 'SCHOOL_OWNER'
ON CONFLICT (role_id, permission_id) DO NOTHING;
