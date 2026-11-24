
-- 1. Add administrative notification permission
INSERT INTO permissions (code, name, description, module)
VALUES (
           'NOTIFICATION_ADMIN_MANAGE',
           'Manage Administrative Notifications',
           'Receive and manage administrative notifications, including account onboarding alerts.',
           'NOTIFICATION'
       )
    ON CONFLICT (code) DO NOTHING;


-- 2. Grant administrative notification permission to School Owners
-- Applies to every organization using the SCHOOL_OWNER system role.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p
              ON p.code = 'NOTIFICATION_ADMIN_MANAGE'
WHERE r.is_system_role = TRUE
  AND r.name = 'SCHOOL_OWNER'
    ON CONFLICT (role_id, permission_id) DO NOTHING;
