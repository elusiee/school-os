INSERT INTO permissions (code, name, description, module)
VALUES (
    'GATE_STUDENT_DISMISSAL_MANAGE',
    'Manage Student Dismissal Permissions',
    'Manage student-level independent dismissal permissions, restrictions and suspensions within an authorized student scope.',
    'GATE'
)
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'GATE_STUDENT_DISMISSAL_MANAGE'
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
ON CONFLICT DO NOTHING;

ALTER TABLE student_dismissal_authorizations
    ADD CONSTRAINT uq_student_dismissal_authorization_branch_id
        UNIQUE (organization_id, branch_id, id);

ALTER TABLE gate_events
    ADD COLUMN dismissal_authorization_id UUID,
    ADD COLUMN dismissal_decision_code VARCHAR(40),
    ADD COLUMN dismissal_decision_snapshot JSONB,
    ADD CONSTRAINT fk_gate_events_dismissal_authorization
        FOREIGN KEY (organization_id, branch_id, dismissal_authorization_id)
        REFERENCES student_dismissal_authorizations (organization_id, branch_id, id) ON DELETE RESTRICT,
    ADD CONSTRAINT chk_gate_events_dismissal_authorization
        CHECK (
            (dismissal_authorization_id IS NULL
                AND dismissal_decision_code IS NULL
                AND dismissal_decision_snapshot IS NULL)
            OR (event_type = 'DEPARTURE'
                AND dismissal_authorization_id IS NOT NULL
                AND dismissal_decision_code = 'ALLOWED_TO_LEAVE'
                AND dismissal_decision_snapshot IS NOT NULL
                AND jsonb_typeof(dismissal_decision_snapshot) = 'object')
        );

CREATE INDEX idx_gate_events_dismissal_authorization
    ON gate_events (organization_id, branch_id, dismissal_authorization_id)
    WHERE dismissal_authorization_id IS NOT NULL;
