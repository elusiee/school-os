ALTER TABLE parent_student_maps
    ADD COLUMN IF NOT EXISTS organization_id UUID;

UPDATE parent_student_maps psm
SET organization_id = sp.organization_id
FROM student_profiles sp
WHERE psm.student_profile_id = sp.id
  AND EXISTS (
      SELECT 1 FROM users u
      WHERE u.id = psm.parent_user_id
        AND u.organization_id = sp.organization_id
  );

INSERT INTO gate_parent_relationship_reconciliation (
    id, organization_id, student_profile_id, status,
    resolved_parent_user_id, resolved_by, resolved_at,
    resolution_reason, version, created_at, updated_at
)
SELECT gen_random_uuid(),
       sp.organization_id,
       sp.id,
       CASE WHEN count(psm.id) = 0 THEN 'ZERO_PARENT_LINK'
            ELSE 'MULTIPLE_PARENT_LINKS'
       END,
       NULL, NULL, NULL,
       NULL,
       0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM student_profiles sp
LEFT JOIN parent_student_maps psm ON psm.student_profile_id = sp.id
GROUP BY sp.id, sp.organization_id
HAVING count(psm.id) <> 1
ON CONFLICT (organization_id, student_profile_id) DO NOTHING;

INSERT INTO gate_parent_relationship_reconciliation (
    id, organization_id, student_profile_id, status,
    resolved_parent_user_id, resolved_by, resolved_at,
    resolution_reason, version, created_at, updated_at
)
SELECT gen_random_uuid(),
       sp.organization_id,
       sp.id,
       'MULTIPLE_PARENT_LINKS',
       NULL, NULL, NULL,
       NULL,
       0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM student_profiles sp
JOIN parent_student_maps psm ON psm.student_profile_id = sp.id
JOIN users u ON u.id = psm.parent_user_id
WHERE psm.organization_id IS NULL
   OR u.organization_id <> sp.organization_id
ON CONFLICT (organization_id, student_profile_id) DO NOTHING;

INSERT INTO gate_parent_relationship_history (
    id, organization_id, reconciliation_id, action, actor_user_id,
    reason, before_state, after_state, recorded_at
)
SELECT gen_random_uuid(),
       r.organization_id,
       r.id,
       'FLAGGED',
       NULL,
       'Forward-only reconciliation inventory; no parent account was selected or merged.',
       '{}'::JSONB,
       jsonb_build_object(
           'status', r.status,
           'selection', 'NONE',
           'legacyMappingsPreserved', true
       ),
       CURRENT_TIMESTAMP
FROM gate_parent_relationship_reconciliation r
WHERE r.status IN ('ZERO_PARENT_LINK', 'MULTIPLE_PARENT_LINKS');

CREATE INDEX IF NOT EXISTS idx_parent_student_maps_organization_student
    ON parent_student_maps (organization_id, student_profile_id);
CREATE INDEX IF NOT EXISTS idx_parent_student_maps_organization_parent
    ON parent_student_maps (organization_id, parent_user_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_parent_student_maps_tenant_pair
    ON parent_student_maps (organization_id, parent_user_id, student_profile_id)
    WHERE organization_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_users_org_id
    ON users (organization_id, id);

ALTER TABLE parent_student_maps
    ADD CONSTRAINT fk_parent_student_mapping_org_parent
    FOREIGN KEY (organization_id, parent_user_id)
    REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_parent_student_mapping_org_student
    FOREIGN KEY (organization_id, student_profile_id)
    REFERENCES student_profiles (organization_id, id) ON DELETE RESTRICT;

CREATE OR REPLACE FUNCTION prevent_parent_student_cross_tenant_mapping()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    parent_org UUID;
    student_org UUID;
BEGIN
    IF NEW.organization_id IS NULL THEN
        SELECT u.organization_id INTO parent_org
        FROM users u WHERE u.id = NEW.parent_user_id;
        SELECT sp.organization_id INTO student_org
        FROM student_profiles sp WHERE sp.id = NEW.student_profile_id;
        IF parent_org IS NULL OR student_org IS NULL OR parent_org <> student_org THEN
            RAISE EXCEPTION 'Parent-student mapping cannot reconcile a cross-tenant relationship automatically';
        END IF;
        NEW.organization_id := student_org;
    ELSE
        SELECT u.organization_id INTO parent_org
        FROM users u WHERE u.id = NEW.parent_user_id;
        SELECT sp.organization_id INTO student_org
        FROM student_profiles sp WHERE sp.id = NEW.student_profile_id;
        IF NEW.organization_id <> parent_org OR NEW.organization_id <> student_org THEN
            RAISE EXCEPTION 'Parent-student mapping organization must match parent and student';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_prevent_parent_student_cross_tenant_mapping_insert
    ON parent_student_maps;
CREATE TRIGGER trg_prevent_parent_student_cross_tenant_mapping_insert
    BEFORE INSERT OR UPDATE ON parent_student_maps
    FOR EACH ROW EXECUTE FUNCTION prevent_parent_student_cross_tenant_mapping();
