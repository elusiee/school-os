ALTER TABLE student_scores
    ADD COLUMN cbt_attempt_id UUID,
    ADD COLUMN cbt_result_id UUID,
    ADD COLUMN cbt_transfer_key VARCHAR(64);

ALTER TABLE assessment_attempts
    ADD COLUMN is_practice BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX uq_student_scores_cbt_transfer_key
    ON student_scores (cbt_transfer_key)
    WHERE cbt_transfer_key IS NOT NULL;
CREATE INDEX idx_student_scores_cbt_result
    ON student_scores (cbt_result_id)
    WHERE cbt_result_id IS NOT NULL;

CREATE TABLE assessment_cbt_score_transfers (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    attempt_id UUID NOT NULL REFERENCES assessment_attempts(id) ON DELETE RESTRICT,
    result_id UUID NOT NULL UNIQUE REFERENCES assessment_attempt_results(id) ON DELETE RESTRICT,
    student_score_id UUID NOT NULL UNIQUE REFERENCES student_scores(id) ON DELETE RESTRICT,
    assessment_config_id UUID NOT NULL REFERENCES assessment_configs(id) ON DELETE RESTRICT,
    class_section_id UUID NOT NULL REFERENCES class_sections(id) ON DELETE RESTRICT,
    transfer_key VARCHAR(64) NOT NULL UNIQUE,
    transferred_marks NUMERIC(10, 2) NOT NULL CHECK (transferred_marks >= 0),
    transferred_maximum NUMERIC(10, 2) NOT NULL CHECK (transferred_maximum > 0),
    transferred_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    transferred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uq_assessment_cbt_score_attempt
    ON assessment_cbt_score_transfers (attempt_id);

CREATE TABLE assessment_attendance (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    session_id UUID NOT NULL REFERENCES assessment_sessions(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL REFERENCES assessment_candidates(id) ON DELETE RESTRICT,
    status VARCHAR(24) NOT NULL CHECK (status IN (
        'PRESENT_VERIFIED', 'ABSENT', 'LATE', 'EXCUSED', 'DENIED_ENTRY',
        'CHECKED_IN_NOT_STARTED', 'LEFT_EARLY', 'OTHER_AUTHORISED'
    )),
    occurred_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    explanation TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_assessment_attendance_candidate UNIQUE (session_id, candidate_id)
);

CREATE TABLE assessment_incidents (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    session_id UUID NOT NULL REFERENCES assessment_sessions(id) ON DELETE RESTRICT,
    candidate_id UUID REFERENCES assessment_candidates(id) ON DELETE RESTRICT,
    attempt_id UUID REFERENCES assessment_attempts(id) ON DELETE RESTRICT,
    incident_type VARCHAR(32) NOT NULL CHECK (incident_type IN (
        'SUSPECTED_CHEATING', 'IDENTITY_VERIFICATION', 'TECHNICAL_COMPUTER',
        'CONNECTIVITY', 'DISRUPTIVE_BEHAVIOUR', 'MEDICAL_EMERGENCY'
    )),
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'INVESTIGATING', 'RESOLVED', 'DISMISSED')),
    observed_facts TEXT NOT NULL,
    allegation TEXT,
    outcome TEXT,
    restricted_evidence_asset_ids JSONB NOT NULL DEFAULT '[]'::jsonb
        CHECK (jsonb_typeof(restricted_evidence_asset_ids) = 'array'),
    reported_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    resolved_by UUID REFERENCES users(id) ON DELETE RESTRICT,
    occurred_at TIMESTAMPTZ NOT NULL,
    resolved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_assessment_incidents_session_status
    ON assessment_incidents (organization_id, branch_id, session_id, status, occurred_at DESC);
