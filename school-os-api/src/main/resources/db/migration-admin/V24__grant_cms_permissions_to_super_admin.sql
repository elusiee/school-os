-- Grant CMS permissions to the built-in SUPER_ADMIN role.
-- V22__website_cms.sql created the CMS permissions and granted them to
-- WEBSITE_EDITOR / WEBSITE_PUBLISHER, but missed the SUPER_ADMIN grant.
-- Other admin permission migrations (V6, V8, V9, V10, V12, V17) grant new
-- permissions to SUPER_ADMIN automatically; this migration restores that
-- convention for CMS.

DO $$
DECLARE
    missing_permissions TEXT;
    super_admin_role_id UUID;
    inserted_count INTEGER;
BEGIN
    SELECT r.id INTO super_admin_role_id
    FROM platform_roles r
    WHERE r.code = 'SUPER_ADMIN';

    IF super_admin_role_id IS NULL THEN
        RAISE EXCEPTION 'SUPER_ADMIN role is missing; cannot grant CMS permissions.';
    END IF;

    SELECT string_agg(expected.code, ', ' ORDER BY expected.code)
    INTO missing_permissions
    FROM (
        VALUES
            ('CMS_PAGE_VIEW'),
            ('CMS_PAGE_CREATE'),
            ('CMS_PAGE_EDIT'),
            ('CMS_PAGE_PUBLISH'),
            ('CMS_PAGE_DELETE'),
            ('CMS_MEDIA_VIEW'),
            ('CMS_MEDIA_UPLOAD'),
            ('CMS_MEDIA_DELETE'),
            ('CMS_NAV_EDIT'),
            ('CMS_SETTINGS_EDIT'),
            ('CMS_REVISION_RESTORE')
    ) AS expected(code)
    LEFT JOIN platform_permissions p ON p.code = expected.code
    WHERE p.id IS NULL;

    IF missing_permissions IS NOT NULL THEN
        RAISE EXCEPTION 'Required CMS permissions are missing: %', missing_permissions;
    END IF;

    INSERT INTO platform_role_permissions (role_id, permission_id)
    SELECT super_admin_role_id, p.id
    FROM platform_permissions p
    WHERE p.code IN (
        'CMS_PAGE_VIEW',
        'CMS_PAGE_CREATE',
        'CMS_PAGE_EDIT',
        'CMS_PAGE_PUBLISH',
        'CMS_PAGE_DELETE',
        'CMS_MEDIA_VIEW',
        'CMS_MEDIA_UPLOAD',
        'CMS_MEDIA_DELETE',
        'CMS_NAV_EDIT',
        'CMS_SETTINGS_EDIT',
        'CMS_REVISION_RESTORE'
    )
    ON CONFLICT DO NOTHING;

    GET DIAGNOSTICS inserted_count = ROW_COUNT;
    RAISE NOTICE 'Granted % CMS permission(s) to SUPER_ADMIN (0 means already present).', inserted_count;
END $$;
