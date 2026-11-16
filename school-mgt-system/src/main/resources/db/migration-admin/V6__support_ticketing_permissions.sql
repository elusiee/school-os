-- Platform support permissions (admin database).
-- These are enforced independently of school permissions: a school JWT can never
-- carry them, and they are only ever granted to platform roles.
INSERT INTO platform_permissions (code, description)
VALUES
    ('PLATFORM_SUPPORT_VIEW',   'View support tickets across all organizations, their history and attachments'),
    ('PLATFORM_SUPPORT_REPLY',  'Reply publicly to support tickets and add internal notes'),
    ('PLATFORM_SUPPORT_ASSIGN', 'Assign and reassign support tickets to platform support agents'),
    ('PLATFORM_SUPPORT_MANAGE', 'Change support ticket status and priority')
ON CONFLICT (code) DO NOTHING;

-- Only the built-in SUPER_ADMIN role receives them automatically.
-- Grant them to other platform roles (for example a "Support Agent" role)
-- through the existing platform role-management API.
INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM platform_roles r
         JOIN platform_permissions p
              ON p.code IN ('PLATFORM_SUPPORT_VIEW', 'PLATFORM_SUPPORT_REPLY',
                            'PLATFORM_SUPPORT_ASSIGN', 'PLATFORM_SUPPORT_MANAGE')
WHERE r.code = 'SUPER_ADMIN'
ON CONFLICT DO NOTHING;
