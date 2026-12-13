-- Article/Blog-News CMS permissions.
-- Additive; follows existing CMS permission grant conventions.

INSERT INTO platform_permissions (code, description) VALUES
    ('CMS_ARTICLE_VIEW',             'View CMS articles and revisions'),
    ('CMS_ARTICLE_CREATE',           'Create CMS articles'),
    ('CMS_ARTICLE_EDIT',             'Edit CMS articles and drafts'),
    ('CMS_ARTICLE_PUBLISH',          'Publish, schedule, or unpublish CMS articles'),
    ('CMS_ARTICLE_ARCHIVE',          'Archive CMS articles'),
    ('CMS_ARTICLE_HARD_DELETE',      'Permanently delete archived CMS articles'),
    ('CMS_ARTICLE_REVISION_RESTORE', 'Restore CMS article revisions'),
    ('CMS_ARTICLE_CATEGORY_MANAGE',  'Manage CMS article categories'),
    ('CMS_ARTICLE_TAG_MANAGE',       'Manage CMS article tags')
ON CONFLICT (code) DO NOTHING;

-- SUPER_ADMIN gets all article permissions (explicit, fail-visible).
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
        RAISE EXCEPTION 'SUPER_ADMIN role is missing; cannot grant CMS article permissions.';
    END IF;

    SELECT string_agg(expected.code, ', ' ORDER BY expected.code)
    INTO missing_permissions
    FROM (
        VALUES
            ('CMS_ARTICLE_VIEW'),
            ('CMS_ARTICLE_CREATE'),
            ('CMS_ARTICLE_EDIT'),
            ('CMS_ARTICLE_PUBLISH'),
            ('CMS_ARTICLE_ARCHIVE'),
            ('CMS_ARTICLE_HARD_DELETE'),
            ('CMS_ARTICLE_REVISION_RESTORE'),
            ('CMS_ARTICLE_CATEGORY_MANAGE'),
            ('CMS_ARTICLE_TAG_MANAGE')
    ) AS expected(code)
    LEFT JOIN platform_permissions p ON p.code = expected.code
    WHERE p.id IS NULL;

    IF missing_permissions IS NOT NULL THEN
        RAISE EXCEPTION 'Required CMS article permissions are missing: %', missing_permissions;
    END IF;

    INSERT INTO platform_role_permissions (role_id, permission_id)
    SELECT super_admin_role_id, p.id
    FROM platform_permissions p
    WHERE p.code IN (
        'CMS_ARTICLE_VIEW',
        'CMS_ARTICLE_CREATE',
        'CMS_ARTICLE_EDIT',
        'CMS_ARTICLE_PUBLISH',
        'CMS_ARTICLE_ARCHIVE',
        'CMS_ARTICLE_HARD_DELETE',
        'CMS_ARTICLE_REVISION_RESTORE',
        'CMS_ARTICLE_CATEGORY_MANAGE',
        'CMS_ARTICLE_TAG_MANAGE'
    )
    ON CONFLICT DO NOTHING;

    GET DIAGNOSTICS inserted_count = ROW_COUNT;
    RAISE NOTICE 'Granted % CMS article permission(s) to SUPER_ADMIN (0 means already present).', inserted_count;
END $$;

-- WEBSITE_PUBLISHER: view/create/edit/publish/archive/restore + taxonomy manage; NO hard delete.
INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM platform_roles r
JOIN platform_permissions p ON p.code IN (
    'CMS_ARTICLE_VIEW',
    'CMS_ARTICLE_CREATE',
    'CMS_ARTICLE_EDIT',
    'CMS_ARTICLE_PUBLISH',
    'CMS_ARTICLE_ARCHIVE',
    'CMS_ARTICLE_REVISION_RESTORE',
    'CMS_ARTICLE_CATEGORY_MANAGE',
    'CMS_ARTICLE_TAG_MANAGE'
)
WHERE r.code = 'WEBSITE_PUBLISHER'
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- WEBSITE_EDITOR: view/create/edit/restore + taxonomy manage; NO publish/archive/hard delete.
INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM platform_roles r
JOIN platform_permissions p ON p.code IN (
    'CMS_ARTICLE_VIEW',
    'CMS_ARTICLE_CREATE',
    'CMS_ARTICLE_EDIT',
    'CMS_ARTICLE_REVISION_RESTORE',
    'CMS_ARTICLE_CATEGORY_MANAGE',
    'CMS_ARTICLE_TAG_MANAGE'
)
WHERE r.code = 'WEBSITE_EDITOR'
ON CONFLICT (role_id, permission_id) DO NOTHING;
