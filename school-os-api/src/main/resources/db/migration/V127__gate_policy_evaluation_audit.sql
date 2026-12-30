CREATE TABLE gate_policy_evaluations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    branch_id UUID NOT NULL,
    student_profile_id UUID NOT NULL,
    actor_user_id UUID,
    outcome VARCHAR(24) NOT NULL,
    pickup_required BOOLEAN NOT NULL,
    restriction_matched BOOLEAN NOT NULL,
    fail_closed BOOLEAN NOT NULL DEFAULT FALSE,
    matched_rule_ids JSONB NOT NULL DEFAULT '[]'::JSONB,
    policy_snapshot JSONB NOT NULL DEFAULT '{}'::JSONB,
    explanation TEXT,
    evaluated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_gate_policy_evaluation_org_id
        UNIQUE (organization_id, id),
    CONSTRAINT fk_gate_policy_evaluation_branch
        FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches(organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_policy_evaluation_student
        FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles(organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_gate_policy_evaluation_actor
        FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users(organization_id, id) ON DELETE SET NULL,
    CONSTRAINT chk_gate_policy_evaluation_outcome
        CHECK (outcome IN (
            'ALLOW_INDEPENDENT',
            'REQUIRE_PICKUP',
            'BLOCK_RESTRICTION',
            'FAIL_CLOSED'
        )),
    CONSTRAINT chk_gate_policy_evaluation_arrays
        CHECK (
            jsonb_typeof(matched_rule_ids) = 'array'
            AND jsonb_typeof(policy_snapshot) = 'object'
        )
);

CREATE INDEX idx_gate_policy_evaluations_student
    ON gate_policy_evaluations (
        organization_id, branch_id, student_profile_id, evaluated_at DESC
    );
CREATE INDEX idx_gate_policy_evaluations_outcome
    ON gate_policy_evaluations (
        organization_id, outcome, evaluated_at DESC
    );

CREATE FUNCTION prevent_gate_policy_evaluation_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Gate policy evaluations are append-only';
END;
$$;

CREATE TRIGGER trg_gate_policy_evaluation_append_only
    BEFORE UPDATE OR DELETE ON gate_policy_evaluations
    FOR EACH ROW EXECUTE FUNCTION prevent_gate_policy_evaluation_mutation();

REVOKE UPDATE, DELETE, TRUNCATE ON gate_policy_evaluations FROM PUBLIC;
