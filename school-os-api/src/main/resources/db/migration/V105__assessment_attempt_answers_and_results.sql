CREATE TABLE assessment_attempts (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    session_id UUID NOT NULL REFERENCES assessment_sessions(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL REFERENCES assessment_candidates(id) ON DELETE RESTRICT,
    candidate_paper_id UUID NOT NULL REFERENCES assessment_candidate_papers(id) ON DELETE RESTRICT,
    device_lease_id UUID REFERENCES assessment_device_leases(id) ON DELETE RESTRICT,
    attempt_number SMALLINT NOT NULL CHECK (attempt_number BETWEEN 1 AND 10),
    status VARCHAR(24) NOT NULL CHECK (status IN (
        'IN_PROGRESS', 'SUBMITTED', 'AUTO_SUBMITTED', 'ABANDONED', 'RESET'
    )),
    started_at TIMESTAMPTZ NOT NULL,
    deadline_at TIMESTAMPTZ NOT NULL,
    submitted_at TIMESTAMPTZ,
    reset_at TIMESTAMPTZ,
    reset_reason TEXT,
    reset_by UUID REFERENCES users(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT assessment_attempt_deadline_consistent CHECK (
        deadline_at > started_at
        AND ((status IN ('SUBMITTED', 'AUTO_SUBMITTED') AND submitted_at IS NOT NULL)
             OR (status NOT IN ('SUBMITTED', 'AUTO_SUBMITTED')))
    )
);

CREATE UNIQUE INDEX uq_assessment_attempt_candidate_number
    ON assessment_attempts (session_id, candidate_id, attempt_number);
CREATE UNIQUE INDEX uq_assessment_active_attempt_candidate
    ON assessment_attempts (session_id, candidate_id)
    WHERE status = 'IN_PROGRESS';

CREATE TABLE assessment_attempt_answers (
    id UUID PRIMARY KEY,
    attempt_id UUID NOT NULL REFERENCES assessment_attempts(id) ON DELETE RESTRICT,
    question_number INTEGER NOT NULL CHECK (question_number > 0),
    question_version_id UUID NOT NULL REFERENCES question_bank_versions(id) ON DELETE RESTRICT,
    answer_json JSONB NOT NULL CHECK (jsonb_typeof(answer_json) = 'object'),
    sync_version BIGINT NOT NULL DEFAULT 1 CHECK (sync_version > 0),
    client_updated_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_assessment_attempt_answer UNIQUE (attempt_id, question_number)
);

CREATE TABLE assessment_attempt_events (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    attempt_id UUID NOT NULL REFERENCES assessment_attempts(id) ON DELETE RESTRICT,
    event_type VARCHAR(40) NOT NULL,
    details_json JSONB NOT NULL DEFAULT '{}'::jsonb
        CHECK (jsonb_typeof(details_json) = 'object'),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_assessment_attempt_events_attempt_time
    ON assessment_attempt_events (attempt_id, occurred_at DESC);

CREATE TABLE assessment_attempt_results (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    attempt_id UUID NOT NULL UNIQUE REFERENCES assessment_attempts(id) ON DELETE RESTRICT,
    status VARCHAR(24) NOT NULL CHECK (status IN (
        'DRAFT', 'PENDING_MODERATION', 'APPROVED', 'PUBLISHED', 'CORRECTED'
    )),
    total_awarded NUMERIC(10, 2) NOT NULL CHECK (total_awarded >= 0),
    total_maximum NUMERIC(10, 2) NOT NULL CHECK (total_maximum > 0),
    approved_by UUID REFERENCES users(id) ON DELETE RESTRICT,
    approved_at TIMESTAMPTZ,
    published_at TIMESTAMPTZ,
    correction_reason TEXT,
    corrected_by UUID REFERENCES users(id) ON DELETE RESTRICT,
    corrected_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE assessment_attempt_result_marks (
    id UUID PRIMARY KEY,
    result_id UUID NOT NULL REFERENCES assessment_attempt_results(id) ON DELETE RESTRICT,
    question_number INTEGER NOT NULL CHECK (question_number > 0),
    question_version_id UUID NOT NULL REFERENCES question_bank_versions(id) ON DELETE RESTRICT,
    marking_status VARCHAR(24) NOT NULL CHECK (marking_status IN (
        'AUTO_MARKED', 'MANUAL_REVIEW_REQUIRED', 'MANUAL_MARKED'
    )),
    awarded_marks NUMERIC(10, 2) CHECK (awarded_marks >= 0),
    maximum_marks NUMERIC(10, 2) NOT NULL CHECK (maximum_marks > 0),
    reviewer_id UUID REFERENCES users(id) ON DELETE RESTRICT,
    reviewed_at TIMESTAMPTZ,
    review_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_assessment_attempt_result_mark UNIQUE (result_id, question_number),
    CONSTRAINT assessment_mark_manual_status_consistent CHECK (
        (marking_status = 'MANUAL_MARKED'
            AND awarded_marks IS NOT NULL AND reviewer_id IS NOT NULL
            AND reviewed_at IS NOT NULL)
        OR (marking_status <> 'MANUAL_MARKED')
    )
);

CREATE FUNCTION prevent_assessment_attempt_answer_mutation_after_submission() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM assessment_attempts
        WHERE id = OLD.attempt_id
          AND status IN ('SUBMITTED', 'AUTO_SUBMITTED', 'ABANDONED')
    ) THEN
        RAISE EXCEPTION 'Submitted assessment attempt answers are immutable';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_assessment_attempt_answer_submission_guard
    BEFORE UPDATE OR DELETE ON assessment_attempt_answers
    FOR EACH ROW EXECUTE FUNCTION prevent_assessment_attempt_answer_mutation_after_submission();

CREATE FUNCTION prevent_assessment_attempt_event_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Assessment attempt events are immutable';
END;
$$;
CREATE TRIGGER trg_assessment_attempt_events_immutable
    BEFORE UPDATE OR DELETE ON assessment_attempt_events
    FOR EACH ROW EXECUTE FUNCTION prevent_assessment_attempt_event_mutation();
