-- =====================================================================
-- Per-form access mode (PUBLIC / PRIVATE) and role-based audience
-- targeting (ALL / SELECTED via form_target_roles).
-- =====================================================================

-- 1. Enable composite tenant-safe foreign keys from form_target_roles -> roles
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'uq_roles_org_id'
          AND conrelid = 'roles'::regclass
    ) THEN
        ALTER TABLE roles
            ADD CONSTRAINT uq_roles_org_id UNIQUE (organization_id, id);
    END IF;
END $$;

-- 2. Add per-form access_mode & audience_mode columns on custom_forms
ALTER TABLE custom_forms
    ADD COLUMN IF NOT EXISTS access_mode   VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    ADD COLUMN IF NOT EXISTS audience_mode VARCHAR(20) NOT NULL DEFAULT 'ALL';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_custom_forms_access_mode'
          AND conrelid = 'custom_forms'::regclass
    ) THEN
        ALTER TABLE custom_forms
            ADD CONSTRAINT chk_custom_forms_access_mode CHECK (access_mode IN ('PUBLIC', 'PRIVATE'));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_custom_forms_audience_mode'
          AND conrelid = 'custom_forms'::regclass
    ) THEN
        ALTER TABLE custom_forms
            ADD CONSTRAINT chk_custom_forms_audience_mode CHECK (audience_mode IN ('ALL', 'SELECTED'));
    END IF;
END $$;

-- Backward-compatible backfill: preserve existing public form links for
-- schools that previously enabled public forms in schedule_public_settings.
UPDATE custom_forms cf
SET access_mode = 'PUBLIC'
WHERE cf.purpose = 'STANDALONE'
  AND cf.status = 'PUBLISHED'
  AND EXISTS (
      SELECT 1
      FROM schedule_public_settings sps
      WHERE sps.organization_id = cf.organization_id
        AND sps.public_forms_enabled = TRUE
  );

CREATE INDEX IF NOT EXISTS idx_custom_forms_org_purpose_status_access
    ON custom_forms (organization_id, purpose, status, access_mode);

-- 3. Selected target roles per form (composite FKs guarantee single-tenant isolation)
CREATE TABLE IF NOT EXISTS form_target_roles (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID        NOT NULL,
    form_id         UUID        NOT NULL,
    role_id         UUID        NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_form_target_roles_form
        FOREIGN KEY (organization_id, form_id) REFERENCES custom_forms (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_form_target_roles_role
        FOREIGN KEY (organization_id, role_id) REFERENCES roles (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_form_target_roles_form_role UNIQUE (form_id, role_id)
);

CREATE INDEX IF NOT EXISTS idx_form_target_roles_org_form
    ON form_target_roles (organization_id, form_id);

CREATE INDEX IF NOT EXISTS idx_form_target_roles_org_role
    ON form_target_roles (organization_id, role_id);
