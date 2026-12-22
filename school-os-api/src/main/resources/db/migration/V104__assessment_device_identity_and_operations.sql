ALTER TABLE assessment_sessions
    ADD COLUMN check_in_opens_minutes_before INTEGER NOT NULL DEFAULT 30
        CHECK (check_in_opens_minutes_before BETWEEN 0 AND 1440),
    ADD COLUMN late_check_in_minutes_after INTEGER NOT NULL DEFAULT 15
        CHECK (late_check_in_minutes_after BETWEEN 0 AND 120);

ALTER TABLE assessment_candidate_check_ins
    ALTER COLUMN student_id_card_version DROP NOT NULL,
    ADD COLUMN verification_method VARCHAR(24) NOT NULL DEFAULT 'ID_CARD'
        CHECK (verification_method IN ('ID_CARD', 'MANUAL_EXCEPTION')),
    ADD COLUMN manual_reason TEXT,
    ADD CONSTRAINT assessment_candidate_check_in_verification_consistent
        CHECK (
            (verification_method = 'ID_CARD'
                AND student_id_card_version IS NOT NULL
                AND manual_reason IS NULL)
            OR
            (verification_method = 'MANUAL_EXCEPTION'
                AND student_id_card_version IS NULL
                AND manual_reason IS NOT NULL
                AND length(trim(manual_reason)) BETWEEN 1 AND 500)
        );

CREATE TABLE assessment_computers (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    venue_id UUID NOT NULL REFERENCES venues(id) ON DELETE RESTRICT,
    code VARCHAR(32) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    seat_label VARCHAR(50),
    operational_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
        CHECK (operational_status IN ('ACTIVE', 'MAINTENANCE', 'RETIRED')),
    enrollment_code_hash VARCHAR(64),
    enrollment_expires_at TIMESTAMPTZ,
    enrolled_at TIMESTAMPTZ,
    device_token_hash VARCHAR(64) UNIQUE,
    last_heartbeat_at TIMESTAMPTZ,
    failed_credential_attempts SMALLINT NOT NULL DEFAULT 0
        CHECK (failed_credential_attempts BETWEEN 0 AND 5),
    credential_blocked_until TIMESTAMPTZ,
    created_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT assessment_computer_code_per_branch UNIQUE (organization_id, branch_id, code),
    CONSTRAINT assessment_computer_enrollment_state_consistent CHECK (
        (enrollment_code_hash IS NULL) = (enrollment_expires_at IS NULL)
    ),
    CONSTRAINT assessment_computer_enrollment_code_not_enrolled CHECK (
        enrollment_code_hash IS NULL OR enrolled_at IS NULL
    )
);

CREATE INDEX idx_assessment_computers_venue_status
    ON assessment_computers (organization_id, branch_id, venue_id, operational_status);

CREATE TABLE assessment_device_leases (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    computer_id UUID NOT NULL REFERENCES assessment_computers(id) ON DELETE RESTRICT,
    session_id UUID NOT NULL REFERENCES assessment_sessions(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL REFERENCES assessment_candidates(id) ON DELETE RESTRICT,
    status VARCHAR(32) NOT NULL
        CHECK (status IN (
            'RESERVED',
            'CREDENTIAL_ISSUED',
            'CREDENTIAL_REDEEMED',
            'IN_USE',
            'SUBMITTED_PENDING_RELEASE',
            'RECOVERY_REQUIRED',
            'RELEASED'
        )),
    assignment_reason TEXT,
    assigned_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    access_code_hash VARCHAR(64),
    access_code_expires_at TIMESTAMPTZ,
    access_code_issued_at TIMESTAMPTZ,
    access_code_redeemed_at TIMESTAMPTZ,
    candidate_token_hash VARCHAR(64),
    candidate_token_expires_at TIMESTAMPTZ,
    submission_reference UUID,
    submission_confirmed_at TIMESTAMPTZ,
    release_confirmed_at TIMESTAMPTZ,
    released_by UUID REFERENCES users(id) ON DELETE RESTRICT,
    release_reason TEXT,
    last_heartbeat_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT assessment_device_lease_code_state_consistent CHECK (
        (access_code_hash IS NULL) = (access_code_expires_at IS NULL)
    ),
    CONSTRAINT assessment_device_lease_candidate_token_consistent CHECK (
        (candidate_token_hash IS NULL) = (candidate_token_expires_at IS NULL)
    ),
    CONSTRAINT assessment_device_lease_submission_state_consistent CHECK (
        (status <> 'SUBMITTED_PENDING_RELEASE'
            OR (submission_reference IS NOT NULL AND submission_confirmed_at IS NOT NULL))
    ),
    CONSTRAINT assessment_device_lease_release_state_consistent CHECK (
        (status <> 'RELEASED'
            OR (release_confirmed_at IS NOT NULL
                AND (released_by IS NOT NULL OR release_reason = 'SECURE_DEVICE_RELEASE'
                    OR (release_reason IS NOT NULL
                        AND length(trim(release_reason)) BETWEEN 1 AND 500)))
    )
));

CREATE UNIQUE INDEX uq_assessment_active_lease_per_computer
    ON assessment_device_leases (computer_id)
    WHERE status <> 'RELEASED';

CREATE UNIQUE INDEX uq_assessment_active_lease_per_candidate
    ON assessment_device_leases (candidate_id)
    WHERE status <> 'RELEASED';

CREATE INDEX idx_assessment_device_leases_session_status
    ON assessment_device_leases (organization_id, branch_id, session_id, status);

CREATE TABLE assessment_device_events (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    computer_id UUID NOT NULL REFERENCES assessment_computers(id) ON DELETE RESTRICT,
    lease_id UUID REFERENCES assessment_device_leases(id) ON DELETE RESTRICT,
    actor_user_id UUID REFERENCES users(id) ON DELETE RESTRICT,
    event_type VARCHAR(40) NOT NULL,
    reason TEXT,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_assessment_device_events_computer_time
    ON assessment_device_events (organization_id, branch_id, computer_id, occurred_at DESC);

CREATE FUNCTION prevent_assessment_device_event_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Assessment device event records are immutable';
END;
$$;

CREATE TRIGGER trg_assessment_device_events_immutable
    BEFORE UPDATE OR DELETE ON assessment_device_events
    FOR EACH ROW EXECUTE FUNCTION prevent_assessment_device_event_mutation();
