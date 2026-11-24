-- Tenant lifecycle control plane (school_admin_db).
--
-- Everything here must survive the deletion of the school rows themselves, which is why it lives
-- in the platform database: export archives, the tombstones that reserve a deleted school's
-- address, and the permissions that guard each step.

INSERT INTO platform_permissions (code, description)
VALUES ('ORGANIZATION_EXPORT', 'Create and download a complete archive of one school''s data'),
       ('ORGANIZATION_DELETE', 'Schedule a school and all of its data for permanent deletion'),
       ('ORGANIZATION_RESTORE', 'Cancel a scheduled deletion, or restore a school from an archive'),
       ('ORGANIZATION_PURGE', 'Wipe a scheduled school immediately, skipping the remaining grace period')
ON CONFLICT (code) DO NOTHING;

-- Only SUPER_ADMIN receives these automatically. A dedicated role can be granted a subset through
-- the platform role API (for example, support may export and restore but never purge).
INSERT INTO platform_role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM platform_roles r
         JOIN platform_permissions p
              ON p.code IN ('ORGANIZATION_EXPORT', 'ORGANIZATION_DELETE', 'ORGANIZATION_RESTORE', 'ORGANIZATION_PURGE')
WHERE r.code = 'SUPER_ADMIN'
ON CONFLICT DO NOTHING;

-- One row per archive. `kind` distinguishes an owner's own download, an admin download and the
-- final archive taken immediately before a purge. The file itself is stored outside the database.
CREATE TABLE tenant_exports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    organization_slug VARCHAR(120) NOT NULL,
    organization_name VARCHAR(255) NOT NULL,
    kind VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    requested_by_kind VARCHAR(20) NOT NULL,
    requested_by_id UUID,
    requested_by_email VARCHAR(255),
    file_name VARCHAR(255),
    storage_path VARCHAR(500),
    size_bytes BIGINT,
    sha256 VARCHAR(64),
    encrypted BOOLEAN NOT NULL DEFAULT FALSE,
    format_version INTEGER NOT NULL DEFAULT 1,
    table_counts JSONB,
    failure_reason VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at TIMESTAMP WITH TIME ZONE,
    ready_at TIMESTAMP WITH TIME ZONE,
    expires_at TIMESTAMP WITH TIME ZONE,
    downloaded_at TIMESTAMP WITH TIME ZONE,
    download_count INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT ck_tenant_exports_kind
        CHECK (kind IN ('OWNER', 'ADMIN', 'PRE_PURGE')),
    CONSTRAINT ck_tenant_exports_status
        CHECK (status IN ('PENDING', 'RUNNING', 'READY', 'FAILED', 'EXPIRED'))
);

CREATE INDEX idx_tenant_exports_org_created
    ON tenant_exports (organization_id, created_at DESC);

CREATE INDEX idx_tenant_exports_status
    ON tenant_exports (status);

CREATE INDEX idx_tenant_exports_expiry
    ON tenant_exports (expires_at)
    WHERE status = 'READY';

-- One tombstone per deleted school identity. It keeps the name/slug after the organizations row is
-- gone, reserves the address so nobody can register it and phish former users, and points at the
-- archive a restore would use. A later restore marks the row restored instead of deleting it, so the
-- full history of a deleted-and-returned school stays visible.
CREATE TABLE tenant_tombstones (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    slug VARCHAR(120) NOT NULL,
    name VARCHAR(255) NOT NULL,
    requested_by_kind VARCHAR(20) NOT NULL,
    requested_by_id UUID,
    requested_by_email VARCHAR(255),
    reason VARCHAR(500),
    requested_at TIMESTAMP WITH TIME ZONE NOT NULL,
    purged_at TIMESTAMP WITH TIME ZONE,
    archive_export_id UUID,
    slug_reserved_until TIMESTAMP WITH TIME ZONE NOT NULL,
    restored_at TIMESTAMP WITH TIME ZONE,
    restored_organization_id UUID,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_tenant_tombstones_archive
        FOREIGN KEY (archive_export_id) REFERENCES tenant_exports (id) ON DELETE SET NULL
);

-- At most one open tombstone per school identity; a restored school can be deleted again later.
CREATE UNIQUE INDEX uq_tenant_tombstones_open_org
    ON tenant_tombstones (organization_id)
    WHERE restored_at IS NULL;

CREATE INDEX idx_tenant_tombstones_slug
    ON tenant_tombstones (lower(slug));

CREATE INDEX idx_tenant_tombstones_purged
    ON tenant_tombstones (purged_at);
