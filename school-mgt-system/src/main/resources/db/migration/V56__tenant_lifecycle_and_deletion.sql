-- Tenant lifecycle (school_db).
--
-- A school can be scheduled for deletion while staying fully usable during the grace period.
-- The purge worker only looks at the state recorded here; nothing is deleted by this migration.
-- Archive files and their metadata live in the platform-admin database, which survives a wipe.

DO $$
    BEGIN
        CREATE TYPE organization_lifecycle_status AS ENUM ('ACTIVE', 'PENDING_DELETION');
    EXCEPTION
        WHEN duplicate_object THEN NULL;
    END $$;

ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS lifecycle_status organization_lifecycle_status NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN IF NOT EXISTS deletion_requested_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS deletion_scheduled_for TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS deletion_requested_by UUID,
    ADD COLUMN IF NOT EXISTS deletion_reason VARCHAR(500);

-- The purge sweep is `WHERE lifecycle_status = 'PENDING_DELETION' AND deletion_scheduled_for <= now()`.
CREATE INDEX IF NOT EXISTS idx_organizations_deletion_due
    ON organizations (deletion_scheduled_for)
    WHERE lifecycle_status = 'PENDING_DELETION';

-- Self-service export and deletion are owner capabilities, not everyday administration.
INSERT INTO permissions (code, name, description, module)
VALUES ('SCHOOL_EXPORT', 'Export School Data',
        'Download a complete, restorable copy of everything that belongs to this school.', 'SCHOOL'),
       ('SCHOOL_DELETE', 'Delete School',
        'Schedule the school and all of its data for permanent deletion after a grace period.', 'SCHOOL')
ON CONFLICT (code) DO NOTHING;

-- Existing registrations gave SCHOOL_OWNER every permission that existed at the time,
-- so the two new codes must be granted explicitly to roles that already exist.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p ON p.code IN ('SCHOOL_EXPORT', 'SCHOOL_DELETE')
WHERE r.is_system_role = TRUE
  AND r.name = 'SCHOOL_OWNER'
ON CONFLICT (role_id, permission_id) DO NOTHING;
