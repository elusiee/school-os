-- Fine-grained permissions for authenticated platform-admin self-service endpoints.
INSERT INTO platform_permissions (code, description)
VALUES
    ('ADMIN_SESSION_REVOKE', 'Revoke a platform administrator session'),
    ('ADMIN_PASSWORD_CHANGE', 'Change a platform administrator password'),
    ('ADMIN_PROFILE_VIEW', 'View the current platform administrator profile'),
    ('SYSTEM_MANAGE', 'Manage platform system settings')
ON CONFLICT (code) DO NOTHING;

INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM platform_roles r
CROSS JOIN platform_permissions p
WHERE r.code = 'SUPER_ADMIN'
  AND p.code IN (
      'ADMIN_SESSION_REVOKE',
      'ADMIN_PASSWORD_CHANGE',
      'ADMIN_PROFILE_VIEW',
      'SYSTEM_MANAGE'
  )
ON CONFLICT DO NOTHING;
