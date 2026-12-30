CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE branches
    ADD CONSTRAINT uq_branches_org_id UNIQUE (organization_id, id);

ALTER TABLE student_profiles
    ADD CONSTRAINT uq_student_profiles_scope
        UNIQUE (organization_id, branch_id, id);

ALTER TABLE gate_configurations
    ADD CONSTRAINT uq_gate_configurations_org_id UNIQUE (organization_id, id),
    ADD COLUMN self_dismissal_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN parent_self_dismissal_management_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN school_self_dismissal_management_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN self_dismissal_minimum_age SMALLINT,
    ADD COLUMN self_dismissal_maximum_age SMALLINT,
    ADD CONSTRAINT chk_gate_self_dismissal_minimum_age
        CHECK (self_dismissal_minimum_age IS NULL OR self_dismissal_minimum_age BETWEEN 0 AND 120),
    ADD CONSTRAINT chk_gate_self_dismissal_maximum_age
        CHECK (self_dismissal_maximum_age IS NULL OR self_dismissal_maximum_age BETWEEN 0 AND 120),
    ADD CONSTRAINT chk_gate_self_dismissal_age_range
        CHECK (
            self_dismissal_minimum_age IS NULL
            OR self_dismissal_maximum_age IS NULL
            OR self_dismissal_minimum_age <= self_dismissal_maximum_age
        );

CREATE TABLE gate_dismissal_policy_windows (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    gate_configuration_id UUID NOT NULL REFERENCES gate_configurations(id) ON DELETE CASCADE,
    day_of_week SMALLINT NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    CONSTRAINT chk_gate_dismissal_policy_weekday CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT chk_gate_dismissal_policy_time_window CHECK (start_time < end_time),
    CONSTRAINT ex_gate_dismissal_policy_windows_no_overlap EXCLUDE USING gist (
        gate_configuration_id WITH =,
        tsrange(
            TIMESTAMP '2000-01-03 00:00:00'
                + ((day_of_week - 1) * INTERVAL '1 day')
                + (start_time - TIME '00:00:00'),
            TIMESTAMP '2000-01-03 00:00:00'
                + ((day_of_week - 1) * INTERVAL '1 day')
                + (end_time - TIME '00:00:00'),
            '[)'
        ) WITH &&
    )
);

CREATE INDEX idx_gate_dismissal_policy_windows_order
    ON gate_dismissal_policy_windows (gate_configuration_id, day_of_week, start_time);

CREATE TABLE gate_dismissal_policy_classes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    gate_configuration_id UUID NOT NULL,
    class_id UUID NOT NULL,
    CONSTRAINT uq_gate_dismissal_policy_class
        UNIQUE (gate_configuration_id, class_id),
    CONSTRAINT fk_gate_dismissal_policy_class_configuration
        FOREIGN KEY (organization_id, gate_configuration_id)
        REFERENCES gate_configurations (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_gate_dismissal_policy_class_class
        FOREIGN KEY (organization_id, class_id)
        REFERENCES classes (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_gate_dismissal_policy_classes_class
    ON gate_dismissal_policy_classes (organization_id, class_id);

CREATE TABLE student_dismissal_authorizations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    branch_id UUID NOT NULL,
    student_profile_id UUID NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_student_dismissal_authorization_scope
        UNIQUE (organization_id, branch_id, student_profile_id),
    CONSTRAINT uq_student_dismissal_authorization_org_id
        UNIQUE (organization_id, id),
    CONSTRAINT fk_student_dismissal_authorization_branch
        FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_student_dismissal_authorization_student
        FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT
);

CREATE TABLE student_dismissal_decisions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    authorization_id UUID NOT NULL,
    decision_source VARCHAR(12) NOT NULL,
    decision_status VARCHAR(12) NOT NULL,
    effective_start_date DATE,
    effective_end_date DATE,
    decided_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reason TEXT,
    decided_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_student_dismissal_decision_source
        UNIQUE (authorization_id, decision_source),
    CONSTRAINT uq_student_dismissal_decision_org_id
        UNIQUE (organization_id, id),
    CONSTRAINT fk_student_dismissal_decision_authorization
        FOREIGN KEY (organization_id, authorization_id)
        REFERENCES student_dismissal_authorizations (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT chk_student_dismissal_decision_source
        CHECK (decision_source IN ('PARENT', 'SCHOOL')),
    CONSTRAINT chk_student_dismissal_decision_status
        CHECK (decision_status IN ('ENABLED', 'DISABLED', 'REVOKED')),
    CONSTRAINT chk_student_dismissal_decision_revoke_source
        CHECK (decision_status <> 'REVOKED' OR decision_source = 'SCHOOL'),
    CONSTRAINT chk_student_dismissal_school_reason
        CHECK (decision_source <> 'SCHOOL' OR COALESCE(length(btrim(reason)), 0) > 0),
    CONSTRAINT chk_student_dismissal_decision_dates
        CHECK (
            effective_start_date IS NULL
            OR effective_end_date IS NULL
            OR effective_start_date <= effective_end_date
        )
);

CREATE INDEX idx_student_dismissal_decision_current
    ON student_dismissal_decisions (authorization_id, decision_status, effective_start_date, effective_end_date);

CREATE TABLE student_dismissal_decision_windows (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    decision_id UUID NOT NULL REFERENCES student_dismissal_decisions(id) ON DELETE CASCADE,
    day_of_week SMALLINT NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    CONSTRAINT chk_student_dismissal_decision_weekday CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT chk_student_dismissal_decision_time_window CHECK (start_time < end_time),
    CONSTRAINT ex_student_dismissal_decision_windows_no_overlap EXCLUDE USING gist (
        decision_id WITH =,
        tsrange(
            TIMESTAMP '2000-01-03 00:00:00'
                + ((day_of_week - 1) * INTERVAL '1 day')
                + (start_time - TIME '00:00:00'),
            TIMESTAMP '2000-01-03 00:00:00'
                + ((day_of_week - 1) * INTERVAL '1 day')
                + (end_time - TIME '00:00:00'),
            '[)'
        ) WITH &&
    )
);

CREATE INDEX idx_student_dismissal_decision_windows_order
    ON student_dismissal_decision_windows (decision_id, day_of_week, start_time);

CREATE TABLE student_dismissal_suspensions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    authorization_id UUID NOT NULL,
    suspended_by UUID REFERENCES users(id) ON DELETE SET NULL,
    suspension_reason TEXT NOT NULL,
    suspended_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    suspended_through DATE,
    status VARCHAR(12) NOT NULL DEFAULT 'SUSPENDED',
    reinstated_by UUID REFERENCES users(id) ON DELETE SET NULL,
    reinstated_at TIMESTAMPTZ,
    reinstatement_reason TEXT,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_student_dismissal_suspension_authorization
        FOREIGN KEY (organization_id, authorization_id)
        REFERENCES student_dismissal_authorizations (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT chk_student_dismissal_suspension_status
        CHECK (status IN ('SUSPENDED', 'REINSTATED', 'EXPIRED')),
    CONSTRAINT chk_student_dismissal_suspension_reason
        CHECK (length(btrim(suspension_reason)) > 0),
    CONSTRAINT chk_student_dismissal_suspension_reinstatement
        CHECK (
            (status = 'REINSTATED'
                AND reinstated_at IS NOT NULL
                AND COALESCE(length(btrim(reinstatement_reason)), 0) > 0)
            OR (status <> 'REINSTATED' AND reinstated_at IS NULL)
        )
);

CREATE UNIQUE INDEX uq_student_dismissal_one_active_suspension
    ON student_dismissal_suspensions (authorization_id)
    WHERE status = 'SUSPENDED';

CREATE INDEX idx_student_dismissal_suspension_current
    ON student_dismissal_suspensions (organization_id, authorization_id, status, suspended_through);

CREATE TABLE student_dismissal_decision_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    authorization_id UUID NOT NULL,
    decision_source VARCHAR(12) NOT NULL,
    action VARCHAR(24) NOT NULL,
    actor_user_id UUID,
    reason TEXT,
    before_state JSONB,
    after_state JSONB NOT NULL DEFAULT '{}'::JSONB,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_student_dismissal_history_authorization
        FOREIGN KEY (organization_id, authorization_id)
        REFERENCES student_dismissal_authorizations (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT chk_student_dismissal_history_source
        CHECK (decision_source IN ('PARENT', 'SCHOOL')),
    CONSTRAINT chk_student_dismissal_history_action
        CHECK (action IN (
            'PARENT_ENABLED',
            'PARENT_DISABLED',
            'SCHOOL_GRANTED',
            'SCHOOL_DISABLED',
            'SCHOOL_REVOKED',
            'SUSPENDED',
            'REINSTATED',
            'SUSPENSION_EXPIRED'
        )),
    CONSTRAINT chk_student_dismissal_history_source_action
        CHECK (
            (decision_source = 'PARENT' AND action IN ('PARENT_ENABLED', 'PARENT_DISABLED'))
            OR (decision_source = 'SCHOOL' AND action IN (
                'SCHOOL_GRANTED',
                'SCHOOL_DISABLED',
                'SCHOOL_REVOKED',
                'SUSPENDED',
                'REINSTATED',
                'SUSPENSION_EXPIRED'
            ))
        )
);

CREATE INDEX idx_student_dismissal_history_timeline
    ON student_dismissal_decision_history (organization_id, authorization_id, recorded_at DESC);

CREATE FUNCTION prevent_student_dismissal_history_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Student dismissal decision history is append-only';
END;
$$;

CREATE TRIGGER trg_student_dismissal_history_append_only
    BEFORE UPDATE OR DELETE ON student_dismissal_decision_history
    FOR EACH ROW EXECUTE FUNCTION prevent_student_dismissal_history_mutation();
