ALTER TABLE student_dismissal_authorizations
    ADD CONSTRAINT uq_student_dismissal_authorization_student_scope_id
        UNIQUE (organization_id, branch_id, student_profile_id, id);

ALTER TABLE gate_events
    DROP CONSTRAINT fk_gate_events_dismissal_authorization,
    ADD CONSTRAINT fk_gate_events_dismissal_authorization_student
        FOREIGN KEY (organization_id, branch_id, student_profile_id, dismissal_authorization_id)
        REFERENCES student_dismissal_authorizations
            (organization_id, branch_id, student_profile_id, id) ON DELETE RESTRICT,
    DROP CONSTRAINT chk_gate_events_dismissal_authorization,
    ADD CONSTRAINT chk_gate_events_dismissal_authorization
        CHECK (
            (dismissal_authorization_id IS NULL
                AND dismissal_decision_code IS NULL
                AND dismissal_decision_snapshot IS NULL)
            OR (event_type = 'DEPARTURE'
                AND dismissal_decision_code IS NOT NULL
                AND dismissal_decision_code = 'ALLOWED_TO_LEAVE'
                AND dismissal_decision_snapshot IS NOT NULL
                AND jsonb_typeof(dismissal_decision_snapshot) = 'object')
        );

DROP INDEX idx_gate_events_dismissal_authorization;

CREATE INDEX idx_gate_events_dismissal_authorization
    ON gate_events (
        organization_id,
        branch_id,
        student_profile_id,
        dismissal_authorization_id
    )
    WHERE dismissal_authorization_id IS NOT NULL;
