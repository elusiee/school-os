ALTER TABLE gate_policy_bulk_operations
    ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX IF NOT EXISTS uq_gate_policy_active_student_pickup
    ON gate_policy_rule_targets (organization_id, rule_id, target_id)
    WHERE target_type = 'STUDENT';
