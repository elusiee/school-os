-- V82__grant_careers_interview_permissions_to_school_owner.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Reconstructed from V81 permission catalogue and current RBAC schema.
-- Original Flyway checksum: 1531543099 (cannot be reproduced from the schema).
-- Expected prerequisite: V81 interview permissions.

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'CAREER_INTERVIEW_VIEW',
    'CAREER_INTERVIEW_ASSIGNED_VIEW',
    'CAREER_INTERVIEW_MANAGE'
)
WHERE r.name = 'SCHOOL_OWNER'
ON CONFLICT (role_id, permission_id) DO NOTHING;