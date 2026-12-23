INSERT INTO permissions (code, name, description, module)
VALUES
    ('ASSESSMENT_MARK_SUBMIT', 'Submit Assessment Marking', 'Mark submitted subjective responses and submit marking for moderation.', 'ASSESSMENTS'),
    ('ASSESSMENT_MODERATE_RESULTS', 'Moderate Assessment Results', 'Review, return or clear assessment marking for moderation.', 'ASSESSMENTS'),
    ('ASSESSMENT_APPROVE_RESULTS', 'Approve Assessment Results', 'Approve assessment attempt results after marking is complete.', 'ASSESSMENTS'),
    ('ASSESSMENT_PUBLISH_RESULTS', 'Publish Assessment Results', 'Publish approved assessment attempt results.', 'ASSESSMENTS'),
    ('ASSESSMENT_CORRECT_RESULTS', 'Correct Assessment Results', 'Create a reasoned correction for approved or published assessment results.', 'ASSESSMENTS')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'ASSESSMENT_MARK_SUBMIT'
WHERE r.is_system_role = TRUE
  AND r.name IN ('TEACHER', 'CLASS_TEACHER')
ON CONFLICT (role_id, permission_id) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'ASSESSMENT_MARK_SUBMIT',
    'ASSESSMENT_MODERATE_RESULTS',
    'ASSESSMENT_APPROVE_RESULTS',
    'ASSESSMENT_PUBLISH_RESULTS',
    'ASSESSMENT_CORRECT_RESULTS'
)
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;

CREATE TABLE assessment_attempt_result_mark_history (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    mark_id UUID NOT NULL REFERENCES assessment_attempt_result_marks(id) ON DELETE RESTRICT,
    result_id UUID NOT NULL REFERENCES assessment_attempt_results(id) ON DELETE RESTRICT,
    attempt_id UUID NOT NULL REFERENCES assessment_attempts(id) ON DELETE RESTRICT,
    question_number INTEGER NOT NULL CHECK (question_number > 0),
    previous_marking_status VARCHAR(24),
    previous_awarded_marks NUMERIC(10, 2),
    previous_reviewer_id UUID REFERENCES users(id) ON DELETE RESTRICT,
    previous_reviewed_at TIMESTAMPTZ,
    previous_review_reason TEXT,
    new_marking_status VARCHAR(24) NOT NULL,
    new_awarded_marks NUMERIC(10, 2),
    new_reviewer_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    new_reviewed_at TIMESTAMPTZ NOT NULL,
    new_review_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_assessment_mark_history_mark_time
    ON assessment_attempt_result_mark_history (mark_id, created_at DESC);
CREATE INDEX idx_assessment_mark_history_attempt
    ON assessment_attempt_result_mark_history (organization_id, branch_id, attempt_id);

CREATE TABLE assessment_attempt_result_corrections (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    result_id UUID NOT NULL REFERENCES assessment_attempt_results(id) ON DELETE RESTRICT,
    attempt_id UUID NOT NULL REFERENCES assessment_attempts(id) ON DELETE RESTRICT,
    previous_status VARCHAR(24) NOT NULL,
    corrected_status VARCHAR(24) NOT NULL
        CHECK (corrected_status IN ('CORRECTED')),
    previous_total_awarded NUMERIC(10, 2) NOT NULL,
    corrected_total_awarded NUMERIC(10, 2) NOT NULL,
    total_maximum NUMERIC(10, 2) NOT NULL,
    reason TEXT NOT NULL CHECK (length(trim(reason)) BETWEEN 1 AND 2000),
    corrected_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    corrected_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_assessment_result_corrections_result
    ON assessment_attempt_result_corrections (result_id, corrected_at DESC);
