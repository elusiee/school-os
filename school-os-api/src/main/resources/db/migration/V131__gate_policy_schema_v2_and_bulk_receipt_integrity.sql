ALTER TABLE gate_policy_rules
    DROP CONSTRAINT IF EXISTS chk_gate_policy_rule_expression_schema;

ALTER TABLE gate_policy_rules
    ADD CONSTRAINT chk_gate_policy_rule_expression_schema
        CHECK (expression_schema_version IN (1, 2));

ALTER TABLE gate_policy_bulk_operations
    ADD COLUMN IF NOT EXISTS failed_at TIMESTAMPTZ;

ALTER TABLE gate_policy_bulk_operations
    ADD CONSTRAINT chk_gate_policy_bulk_operation_failure
        CHECK (
            (status = 'FAILED'
                AND failed_student_id IS NOT NULL
                AND COALESCE(length(btrim(failure_validation)), 0) > 0)
            OR status <> 'FAILED'
        );

CREATE INDEX IF NOT EXISTS idx_gate_policy_bulk_operations_replay
    ON gate_policy_bulk_operations (
        organization_id,
        operation_id,
        parent_user_id,
        status,
        payload_fingerprint
    );

CREATE OR REPLACE FUNCTION gate_policy_reject_duplicate_active_student_pickup()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    rule_authority VARCHAR(12);
    rule_category VARCHAR(24);
    rule_status VARCHAR(12);
BEGIN
    SELECT authority_source, category, status
    INTO rule_authority, rule_category, rule_status
    FROM gate_policy_rules
    WHERE organization_id = NEW.organization_id
      AND id = NEW.rule_id;

    IF rule_authority = 'SCHOOL'
       AND rule_category = 'PICKUP_REQUIREMENT'
       AND rule_status = 'ACTIVE'
       AND NEW.target_type = 'STUDENT' THEN
        IF EXISTS (
            SELECT 1
            FROM gate_policy_rule_targets existing_target
            JOIN gate_policy_rules existing_rule
              ON existing_rule.organization_id = existing_target.organization_id
             AND existing_rule.id = existing_target.rule_id
            WHERE existing_target.organization_id = NEW.organization_id
              AND existing_target.target_type = 'STUDENT'
              AND existing_target.target_id = NEW.target_id
              AND existing_rule.authority_source = 'SCHOOL'
              AND existing_rule.category = 'PICKUP_REQUIREMENT'
              AND existing_rule.status = 'ACTIVE'
              AND existing_rule.id <> NEW.rule_id
        ) THEN
            RAISE EXCEPTION 'A student already has an active school pickup requirement';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_gate_policy_reject_duplicate_active_student_pickup
    ON gate_policy_rule_targets;
CREATE TRIGGER trg_gate_policy_reject_duplicate_active_student_pickup
    BEFORE INSERT OR UPDATE ON gate_policy_rule_targets
    FOR EACH ROW
    EXECUTE FUNCTION gate_policy_reject_duplicate_active_student_pickup();
