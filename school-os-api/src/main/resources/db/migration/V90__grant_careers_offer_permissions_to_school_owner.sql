
-- V91__grant_careers_offer_permissions_to_school_owner.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Permission codes confirmed by original V90.
-- SCHOOL_OWNER grant follows the established RBAC grant pattern.
-- Original Flyway checksum: 755807468.

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'CAREER_OFFER_VIEW',
    'CAREER_OFFER_MANAGE'
)
WHERE r.name = 'SCHOOL_OWNER'
ON CONFLICT (role_id, permission_id) DO NOTHING;