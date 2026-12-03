-- V64__organization_dashboard_and_lifecycle.sql
--
-- 1. Enforce exactly one ACTIVE term per academic session.
-- 2. Add a grantable organization dashboard permission.
-- 3. Add safe archive flags for branches, user accounts and students.
-- 4. Enforce exactly one default (main) branch per organization.

BEGIN;

-- ---------------------------------------------------------------------------
-- 1. Repair any existing duplicate ACTIVE terms, then enforce the invariant.
--    Keep the lowest sequence as ACTIVE; older duplicates become SOFT_LOCKED.
-- ---------------------------------------------------------------------------
UPDATE terms t
SET status = 'SOFT_LOCKED'::term_status_enum
WHERE t.status = 'ACTIVE'::term_status_enum
  AND EXISTS (
      SELECT 1
      FROM terms other
      WHERE other.academic_session_id = t.academic_session_id
        AND other.status = 'ACTIVE'::term_status_enum
        AND (
            other.sequence < t.sequence
            OR (other.sequence = t.sequence AND other.id < t.id)
        )
  );

CREATE UNIQUE INDEX IF NOT EXISTS uq_terms_one_active_per_session
    ON terms (academic_session_id)
    WHERE status = 'ACTIVE'::term_status_enum;

-- ---------------------------------------------------------------------------
-- 2. New grantable permission. Owners receive it automatically; all other
--    roles must be granted it explicitly via the existing role editor.
-- ---------------------------------------------------------------------------
INSERT INTO permissions (code, name, description, module)
VALUES ('ORGANIZATION_DASHBOARD_VIEW', 'View Organization Dashboard', 'View the organization-wide operations dashboard.', 'DASHBOARD')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'ORGANIZATION_DASHBOARD_VIEW'
WHERE r.name = 'SCHOOL_OWNER'
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- 3. Archive flags. These are soft/archive controls, never hard deletes.
-- ---------------------------------------------------------------------------
ALTER TABLE branches
    ADD COLUMN IF NOT EXISTS is_archived BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS is_archived BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE student_profiles
    ADD COLUMN IF NOT EXISTS is_archived BOOLEAN NOT NULL DEFAULT FALSE;

-- ---------------------------------------------------------------------------
-- 4. One default (main) branch per organization.
-- ---------------------------------------------------------------------------
UPDATE branches b
SET is_default = FALSE
WHERE b.is_default = TRUE
  AND EXISTS (
      SELECT 1
      FROM branches other
      WHERE other.organization_id = b.organization_id
        AND other.is_default = TRUE
        AND other.id < b.id
  );

UPDATE organizations o
SET default_branch_id = (
    SELECT b.id FROM branches b
    WHERE b.organization_id = o.id AND b.is_default = TRUE
    LIMIT 1
)
WHERE o.default_branch_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM branches b
      WHERE b.id = o.default_branch_id AND b.is_default = TRUE
  );

CREATE UNIQUE INDEX IF NOT EXISTS uq_branches_one_default_per_org
    ON branches (organization_id)
    WHERE is_default = TRUE AND is_archived = FALSE;

COMMIT;
