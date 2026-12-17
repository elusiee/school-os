
-- V93__grant_careers_onboarding_permissions_to_school_owner.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Permission codes confirmed by original V92.
-- SCHOOL_OWNER grant follows the established RBAC grant pattern.
-- Original Flyway checksum: 238918201.

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'CAREER_ONBOARDING_VIEW',
    'CAREER_ONBOARDING_MANAGE',
    'CAREER_ONBOARDING_TEMPLATE_MANAGE',
    'CAREER_ONBOARDING_APPROVE'
)
WHERE r.name = 'SCHOOL_OWNER'
ON CONFLICT (role_id, permission_id) DO NOTHING;