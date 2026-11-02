-- Security: protect platform-wide broadcast execution with an explicit permission.
INSERT INTO platform_permissions (code, description)
VALUES ('NOTIFICATION_MANAGE', 'Send platform-wide notification broadcasts')
ON CONFLICT (code) DO NOTHING;

INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM platform_roles r
CROSS JOIN platform_permissions p
WHERE r.code = 'SUPER_ADMIN' AND p.code = 'NOTIFICATION_MANAGE'
ON CONFLICT DO NOTHING;
