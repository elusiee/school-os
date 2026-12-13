-- =====================================================================
-- Website CMS: content pages, draft/publish versions, media, navigation,
-- footer, global settings and audit log. All data lives in the platform
-- (admin) database, not in any tenant database.
--
-- Migration order notes:
--  1. cms_pages is created first without version foreign keys.
--  2. cms_page_versions references cms_pages(slug).
--  3. cms_pages then gains current_published_version_id /
--     current_draft_version_id referencing cms_page_versions(id).
--  4. Circular FKs are safe because both sides are nullable and the
--     application always writes versions before flipping pointers.
-- =====================================================================

-- 1. CMS pages -----------------------------------------------------------
CREATE TABLE cms_pages (
    slug                    VARCHAR(200) PRIMARY KEY,
    title                   VARCHAR(300) NOT NULL,
    status                  VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    seo_title               VARCHAR(300),
    seo_meta_description    TEXT,
    og_title                VARCHAR(300),
    og_description          TEXT,
    og_image                VARCHAR(500),
    canonical_url           VARCHAR(500),
    is_indexable            BOOLEAN NOT NULL DEFAULT TRUE,
    current_published_version_id UUID NULL,
    current_draft_version_id     UUID NULL,
    published_at            TIMESTAMPTZ NULL,
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by              UUID NULL,

    CONSTRAINT chk_cms_pages_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED'))
);

-- 2. CMS page versions (immutable revision snapshots) -------------------
CREATE TABLE cms_page_versions (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    page_slug     VARCHAR(200) NOT NULL,
    version_no    INTEGER NOT NULL,
    blocks_json   JSONB NOT NULL DEFAULT '[]'::jsonb,
    status        VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    created_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    UUID NULL,

    CONSTRAINT fk_cms_page_versions_page
        FOREIGN KEY (page_slug)
            REFERENCES cms_pages (slug) ON DELETE CASCADE,
    CONSTRAINT chk_cms_page_versions_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT uq_cms_page_versions_slug_no
        UNIQUE (page_slug, version_no)
);

CREATE INDEX idx_cms_page_versions_page ON cms_page_versions (page_slug, version_no DESC);
CREATE INDEX idx_cms_page_versions_status ON cms_page_versions (status);

ALTER TABLE cms_pages
    ADD CONSTRAINT fk_cms_pages_published_version
        FOREIGN KEY (current_published_version_id)
            REFERENCES cms_page_versions (id) ON DELETE SET NULL,
    ADD CONSTRAINT fk_cms_pages_draft_version
        FOREIGN KEY (current_draft_version_id)
            REFERENCES cms_page_versions (id) ON DELETE SET NULL;

-- 3. CMS media (platform-level, not tenant-scoped) ----------------------
CREATE TABLE cms_media (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    storage_key    VARCHAR(255) NOT NULL UNIQUE,
    original_filename VARCHAR(255) NOT NULL,
    content_type   VARCHAR(100) NOT NULL,
    size_bytes     BIGINT NOT NULL,
    sha256         VARCHAR(64) NOT NULL,
    alt_text       VARCHAR(300),
    caption        VARCHAR(500),
    uploaded_by    UUID NULL,
    is_published   BOOLEAN NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_cms_media_size CHECK (size_bytes > 0),
    CONSTRAINT chk_cms_media_sha256 CHECK (length(sha256) = 64)
);

CREATE INDEX idx_cms_media_published ON cms_media (is_published, created_at DESC);

-- 4. Page <-> media references (supports sharing one image across pages) --
CREATE TABLE cms_page_media_refs (
    page_slug       VARCHAR(200) NOT NULL,
    media_storage_key VARCHAR(255) NOT NULL,
    alt_override    VARCHAR(300),
    caption_override VARCHAR(500),

    PRIMARY KEY (page_slug, media_storage_key),
    CONSTRAINT fk_cms_page_media_refs_page
        FOREIGN KEY (page_slug) REFERENCES cms_pages (slug) ON DELETE CASCADE,
    CONSTRAINT fk_cms_page_media_refs_media
        FOREIGN KEY (media_storage_key) REFERENCES cms_media (storage_key) ON DELETE CASCADE
);

-- 5. CMS navigation items ------------------------------------------------
CREATE TABLE cms_nav_items (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    label       VARCHAR(100) NOT NULL,
    url         VARCHAR(500) NOT NULL,
    target      VARCHAR(20) NOT NULL DEFAULT 'INTERNAL',
    order_idx   INTEGER NOT NULL DEFAULT 0,
    parent_id   UUID NULL,
    visible     BOOLEAN NOT NULL DEFAULT TRUE,

    CONSTRAINT fk_cms_nav_items_parent
        FOREIGN KEY (parent_id) REFERENCES cms_nav_items (id) ON DELETE SET NULL,
    CONSTRAINT chk_cms_nav_items_target
        CHECK (target IN ('INTERNAL', 'EXTERNAL'))
);

CREATE INDEX idx_cms_nav_items_parent ON cms_nav_items (parent_id, order_idx);
CREATE INDEX idx_cms_nav_items_visible ON cms_nav_items (visible, order_idx);

-- 6. CMS footer groups ---------------------------------------------------
CREATE TABLE cms_footer (
    group_key   VARCHAR(100) PRIMARY KEY,
    config_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by  UUID NULL
);

-- 7. CMS global settings -------------------------------------------------
CREATE TABLE cms_settings (
    key         VARCHAR(200) PRIMARY KEY,
    value_json  JSONB NOT NULL DEFAULT '{}'::jsonb,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by  UUID NULL
);

-- 8. CMS audit log -------------------------------------------------------
CREATE TABLE cms_audit_log (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_id    UUID NULL,
    admin_email VARCHAR(300),
    action      VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100) NOT NULL,
    entity_id   VARCHAR(200) NOT NULL,
    details_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_cms_audit_log_created ON cms_audit_log (created_at DESC);
CREATE INDEX idx_cms_audit_log_admin ON cms_audit_log (admin_id, created_at DESC);

-- 9. CMS permission codes ------------------------------------------------
INSERT INTO platform_permissions (code, description) VALUES
    ('CMS_PAGE_VIEW',    'View website CMS pages'),
    ('CMS_PAGE_CREATE',  'Create website CMS pages'),
    ('CMS_PAGE_EDIT',    'Edit website CMS page content'),
    ('CMS_PAGE_PUBLISH', 'Publish or unpublish website CMS pages'),
    ('CMS_PAGE_DELETE',  'Archive or delete website CMS pages'),
    ('CMS_MEDIA_VIEW',   'View website CMS media library'),
    ('CMS_MEDIA_UPLOAD', 'Upload or replace website CMS media'),
    ('CMS_MEDIA_DELETE', 'Delete website CMS media'),
    ('CMS_NAV_EDIT',     'Edit website navigation'),
    ('CMS_SETTINGS_EDIT','Edit website global settings'),
    ('CMS_REVISION_RESTORE','Restore previous website page versions')
ON CONFLICT (code) DO NOTHING;

-- 10. CMS roles ----------------------------------------------------------
INSERT INTO platform_roles (name, code, description, is_system_role) VALUES
    ('Website Editor', 'WEBSITE_EDITOR', 'Can create and edit website pages and media, but cannot publish.', TRUE),
    ('Website Publisher', 'WEBSITE_PUBLISHER', 'Can create, edit, publish and unpublish website pages and media.', TRUE)
ON CONFLICT (code) DO NOTHING;

-- 11. Grant all CMS permissions to Website Publisher ---------------------
INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM platform_roles r
JOIN platform_permissions p ON p.code LIKE 'CMS_%'
WHERE r.code = 'WEBSITE_PUBLISHER'
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 12. Grant edit-only (no publish) to Website Editor ---------------------
INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM platform_roles r
JOIN platform_permissions p ON p.code IN (
    'CMS_PAGE_VIEW', 'CMS_PAGE_CREATE', 'CMS_PAGE_EDIT',
    'CMS_MEDIA_VIEW', 'CMS_MEDIA_UPLOAD', 'CMS_NAV_EDIT', 'CMS_SETTINGS_EDIT',
    'CMS_REVISION_RESTORE'
)
WHERE r.code = 'WEBSITE_EDITOR'
ON CONFLICT (role_id, permission_id) DO NOTHING;
