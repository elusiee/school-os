-- =====================================================================
-- Media assets: school-owned logos and documents, strictly per organization.
-- (The installer gives this file the next free Flyway version number.)
-- =====================================================================

-- 1. Permissions -----------------------------------------------------
INSERT INTO permissions (code, name, description, module)
VALUES
    ('ASSET_UPLOAD',    'Upload Assets',  'Upload logos and documents to the school media library.', 'MEDIA'),
    ('ASSET_VIEW',      'View Assets',    'List, view and download the school''s uploaded assets.', 'MEDIA'),
    ('ASSET_DELETE',    'Delete Assets',  'Delete assets from the school media library.', 'MEDIA'),
    ('BRANDING_MANAGE', 'Manage Branding','Choose or remove the school logo.', 'MEDIA')
ON CONFLICT (code) DO NOTHING;

-- Default: owner, administrator and principal system roles only.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p
              ON p.code IN ('ASSET_UPLOAD', 'ASSET_VIEW', 'ASSET_DELETE', 'BRANDING_MANAGE')
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 2. Assets ------------------------------------------------------------
CREATE TABLE assets (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id   UUID         NOT NULL,
    branch_id         UUID         NULL,
    category          VARCHAR(20)  NOT NULL,
    display_name      VARCHAR(200) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    storage_key       VARCHAR(255) NOT NULL,
    content_type      VARCHAR(100) NOT NULL,
    size_bytes        BIGINT       NOT NULL,
    sha256            VARCHAR(64)  NOT NULL,
    uploaded_by       UUID         NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_assets_org      FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE CASCADE,
    CONSTRAINT fk_assets_branch   FOREIGN KEY (branch_id)       REFERENCES branches (id)      ON DELETE SET NULL,
    CONSTRAINT fk_assets_uploader FOREIGN KEY (uploaded_by)     REFERENCES users (id),
    CONSTRAINT uq_assets_storage_key UNIQUE (storage_key),
    -- lets other tables point at (organization, asset) so a row can never reference another school's asset
    CONSTRAINT uq_assets_org_id UNIQUE (organization_id, id),
    CONSTRAINT chk_assets_category CHECK (category IN ('LOGO', 'DOCUMENT', 'IMPORT_FILE', 'IMAGE', 'OTHER')),
    CONSTRAINT chk_assets_size CHECK (size_bytes > 0),
    CONSTRAINT chk_assets_name_not_blank CHECK (length(btrim(display_name)) > 0)
);

CREATE INDEX idx_assets_org_created  ON assets (organization_id, created_at DESC);
CREATE INDEX idx_assets_org_category ON assets (organization_id, category);
CREATE INDEX idx_assets_branch       ON assets (branch_id) WHERE branch_id IS NOT NULL;

-- 3. Branding (one row per school) ---------------------------------------
CREATE TABLE organization_branding (
    organization_id UUID        PRIMARY KEY,
    logo_asset_id   UUID        NULL,
    updated_by      UUID        NULL,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_branding_org FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE CASCADE,
    -- composite FK: the logo MUST be an asset of the SAME organization (enforced by the database itself)
    CONSTRAINT fk_branding_logo_same_org
        FOREIGN KEY (organization_id, logo_asset_id) REFERENCES assets (organization_id, id)
);
