ALTER TABLE assessment_paper_configs
    ADD COLUMN navigation_mode VARCHAR(20) NOT NULL DEFAULT 'FREE'
        CHECK (navigation_mode IN ('FREE', 'SEQUENTIAL'));

ALTER TABLE assessment_attempts
    ADD COLUMN current_question_number INTEGER NOT NULL DEFAULT 1
        CHECK (current_question_number > 0);

CREATE INDEX idx_assessment_attempts_expired_deadline
    ON assessment_attempts (deadline_at)
    WHERE status = 'IN_PROGRESS';

ALTER TABLE assessment_incidents
    ALTER COLUMN reported_by DROP NOT NULL,
    ADD COLUMN reported_by_device_id UUID
        REFERENCES assessment_computers(id) ON DELETE RESTRICT,
    ADD COLUMN computer_id UUID
        REFERENCES assessment_computers(id) ON DELETE RESTRICT,
    ADD COLUMN source_attempt_event_id UUID
        REFERENCES assessment_attempt_events(id) ON DELETE RESTRICT,
    ADD CONSTRAINT chk_assessment_incidents_reporter
        CHECK ((reported_by IS NOT NULL AND reported_by_device_id IS NULL)
            OR (reported_by IS NULL AND reported_by_device_id IS NOT NULL));

CREATE UNIQUE INDEX uq_assessment_incidents_source_attempt_event
    ON assessment_incidents (source_attempt_event_id)
    WHERE source_attempt_event_id IS NOT NULL;
