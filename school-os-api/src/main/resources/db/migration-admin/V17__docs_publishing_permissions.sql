-- Platform permissions that gate the file-backed handbook editor (admin database).
INSERT INTO platform_permissions (code, description)
VALUES
    ('PLATFORM_DOCS_VIEW',    'View handbook article files in the file editor'),
    ('PLATFORM_DOCS_MANAGE',  'Create, update and delete handbook article files'),
    ('PLATFORM_DOCS_PUBLISH', 'Reserved for documentation administration workflows')
ON CONFLICT (code) DO NOTHING;

-- Only SUPER_ADMIN receives them automatically. Grant the others through the platform role API.
INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM platform_roles r
         JOIN platform_permissions p
              ON p.code IN ('PLATFORM_DOCS_VIEW', 'PLATFORM_DOCS_MANAGE', 'PLATFORM_DOCS_PUBLISH')
WHERE r.code = 'SUPER_ADMIN'
ON CONFLICT DO NOTHING;
