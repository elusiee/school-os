INSERT INTO permissions (code, name, description, module)
VALUES (
    'ASSESSMENT_CBT_RECONCILE',
    'Reconcile CBT Gradebook Transfer',
    'Reconcile a corrected CBT result into an existing draft subject score.',
    'ASSESSMENTS'
)
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'ASSESSMENT_CBT_RECONCILE'
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;

CREATE TABLE assessment_cbt_score_reconciliations (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    attempt_id UUID NOT NULL REFERENCES assessment_attempts(id) ON DELETE RESTRICT,
    result_id UUID NOT NULL REFERENCES assessment_attempt_results(id) ON DELETE RESTRICT,
    student_score_id UUID NOT NULL REFERENCES student_scores(id) ON DELETE RESTRICT,
    assessment_config_id UUID NOT NULL REFERENCES assessment_configs(id) ON DELETE RESTRICT,
    class_section_id UUID NOT NULL REFERENCES class_sections(id) ON DELETE RESTRICT,
    previous_score NUMERIC(10, 2) NOT NULL,
    reconciled_score NUMERIC(10, 2) NOT NULL,
    maximum_score NUMERIC(10, 2) NOT NULL CHECK (maximum_score > 0),
    reason TEXT NOT NULL CHECK (length(trim(reason)) BETWEEN 1 AND 2000),
    reconciled_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    reconciled_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_assessment_cbt_reconciliation_result
    ON assessment_cbt_score_reconciliations (result_id, reconciled_at DESC);
