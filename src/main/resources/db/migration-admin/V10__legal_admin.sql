-- Platform permissions for the legal module (admin database).
INSERT INTO platform_permissions (code, description)
VALUES
    ('PLATFORM_LEGAL_VIEW',      'View legal documents, versions, settings and school acceptances'),
    ('PLATFORM_LEGAL_MANAGE',    'Create legal documents and draft versions; edit the legal settings'),
    ('PLATFORM_LEGAL_PUBLISH',   'Publish a legal document version (makes it live and binding)'),
    ('PLATFORM_PRIVACY_MANAGE',  'View and handle data-subject requests (access, correction, deletion ...)')
ON CONFLICT (code) DO NOTHING;

-- Only SUPER_ADMIN receives them automatically. Give them to a "Legal / Privacy officer" role through the platform role API.
INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM platform_roles r
         JOIN platform_permissions p
              ON p.code IN ('PLATFORM_LEGAL_VIEW', 'PLATFORM_LEGAL_MANAGE', 'PLATFORM_LEGAL_PUBLISH', 'PLATFORM_PRIVACY_MANAGE')
WHERE r.code = 'SUPER_ADMIN'
ON CONFLICT DO NOTHING;
