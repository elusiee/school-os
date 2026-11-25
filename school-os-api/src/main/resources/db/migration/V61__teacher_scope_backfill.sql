-- V61: Teacher resource-scope backfill
-- Existing BRANCH-scoped TEACHER / CLASS_TEACHER assignments predate derived scopes. Populate the
-- missing rows from their real academic assignments so reference-data and student-data access stay
-- consistent for teachers who are already in service.
--
-- Additive only: ON CONFLICT DO NOTHING leaves every manually granted scope untouched, and no row
-- is ever deleted. Resource rows must belong to the same organization (and, for branch-scoped
-- sections, the same branch) as the role assignment.
--
-- Scopes are deliberately NOT added to ORGANIZATION-scoped assignments: those are unrestricted
-- organization-wide by design.
--
-- Derivation vs manual grants: backfilled rows are marked DERIVED so a later sync can remove
-- scopes for assignments the teacher no longer has. Rows a school admin granted manually keep
-- the MANUAL marker and are never removed by that sync.

ALTER TABLE assignment_resource_scopes
    ADD COLUMN IF NOT EXISTS source VARCHAR(20) NOT NULL DEFAULT 'MANUAL';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_assignment_resource_scopes_source'
    ) THEN
        ALTER TABLE assignment_resource_scopes
            ADD CONSTRAINT chk_assignment_resource_scopes_source
            CHECK (source IN ('MANUAL', 'DERIVED'));
    END IF;
END $$;

-- 1. Homeroom sections ---------------------------------------------------
INSERT INTO assignment_resource_scopes (id, assignment_id, resource_type, resource_id, created_at, source)
SELECT uuid_generate_v4(), a.id, 'CLASS_SECTION', cs.id, CURRENT_TIMESTAMP, 'DERIVED'
FROM user_role_assignments a
JOIN roles r ON r.id = a.role_id
JOIN class_sections cs ON cs.class_teacher_id = a.user_id
WHERE a.scope_type = 'BRANCH'
  AND a.branch_id IS NOT NULL
  AND r.is_active = TRUE
  AND r.name IN ('TEACHER', 'CLASS_TEACHER')
  AND r.organization_id = a.organization_id
  AND cs.organization_id = a.organization_id
  AND cs.branch_id = a.branch_id
ON CONFLICT DO NOTHING;

-- 2. Sections where the teacher teaches a subject ------------------------
INSERT INTO assignment_resource_scopes (id, assignment_id, resource_type, resource_id, created_at, source)
SELECT uuid_generate_v4(), a.id, 'CLASS_SECTION', cs.id, CURRENT_TIMESTAMP, 'DERIVED'
FROM user_role_assignments a
JOIN roles r ON r.id = a.role_id
JOIN class_section_subjects css ON css.teacher_id = a.user_id
JOIN class_sections cs ON cs.id = css.class_section_id
WHERE a.scope_type = 'BRANCH'
  AND a.branch_id IS NOT NULL
  AND r.is_active = TRUE
  AND r.name IN ('TEACHER', 'CLASS_TEACHER')
  AND r.organization_id = a.organization_id
  AND cs.organization_id = a.organization_id
  AND cs.branch_id = a.branch_id
ON CONFLICT DO NOTHING;

-- 3. Parent classes of all sections above (both homeroom and teaching) ---
INSERT INTO assignment_resource_scopes (id, assignment_id, resource_type, resource_id, created_at, source)
SELECT DISTINCT ON (a.id, c.id)
       uuid_generate_v4(), a.id, 'CLASS', c.id, CURRENT_TIMESTAMP, 'DERIVED'
FROM user_role_assignments a
JOIN roles r ON r.id = a.role_id
JOIN class_sections cs ON cs.class_teacher_id = a.user_id OR cs.id IN (
    SELECT css.class_section_id FROM class_section_subjects css WHERE css.teacher_id = a.user_id
)
JOIN classes c ON c.id = cs.class_id
WHERE a.scope_type = 'BRANCH'
  AND a.branch_id IS NOT NULL
  AND r.is_active = TRUE
  AND r.name IN ('TEACHER', 'CLASS_TEACHER')
  AND r.organization_id = a.organization_id
  AND cs.organization_id = a.organization_id
  AND cs.branch_id = a.branch_id
  AND c.organization_id = a.organization_id
ON CONFLICT DO NOTHING;

-- 4. Subjects the teacher actually teaches -------------------------------
INSERT INTO assignment_resource_scopes (id, assignment_id, resource_type, resource_id, created_at, source)
SELECT DISTINCT ON (a.id, s.id)
       uuid_generate_v4(), a.id, 'SUBJECT', s.id, CURRENT_TIMESTAMP, 'DERIVED'
FROM user_role_assignments a
JOIN roles r ON r.id = a.role_id
JOIN class_section_subjects css ON css.teacher_id = a.user_id
JOIN class_sections cs ON cs.id = css.class_section_id
JOIN subjects s ON s.id = css.subject_id
WHERE a.scope_type = 'BRANCH'
  AND a.branch_id IS NOT NULL
  AND r.is_active = TRUE
  AND r.name IN ('TEACHER', 'CLASS_TEACHER')
  AND r.organization_id = a.organization_id
  AND cs.organization_id = a.organization_id
  AND cs.branch_id = a.branch_id
  AND s.organization_id = a.organization_id
ON CONFLICT DO NOTHING;

-- Lookup support for the derivation queries above and for runtime syncScopes().
CREATE INDEX IF NOT EXISTS idx_class_sections_class_teacher_id
    ON class_sections (class_teacher_id);
CREATE INDEX IF NOT EXISTS idx_class_section_subjects_teacher_id
    ON class_section_subjects (teacher_id);
