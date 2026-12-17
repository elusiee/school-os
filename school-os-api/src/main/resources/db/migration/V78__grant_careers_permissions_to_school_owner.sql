-- V78__grant_careers_permissions_to_school_owner.sql
--
-- RECONSTRUCTED MIGRATION (not the original source).
-- Reconstructed from the permission catalogue in V76/V77 and the School OS
-- RBAC schema established by V22.
-- Original Flyway checksum from the history: -1653036892 (not reproducible
-- from this reconstructed SQL).
--
-- Grants the recruitment permissions introduced in V76 and V77 to each
-- tenant's built-in SCHOOL_OWNER role. It does not grant these permissions
-- to any other role.

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p
  ON p.code IN (
      'CAREER_VACANCY_VIEW',
      'CAREER_VACANCY_MANAGE',
      'CAREER_APPLICATION_VIEW',
      'CAREER_APPLICATION_MANAGE',
      'CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES'
  )
WHERE r.name = 'SCHOOL_OWNER'
ON CONFLICT (role_id, permission_id) DO NOTHING;
