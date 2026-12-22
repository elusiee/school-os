ALTER TABLE assessment_paper_configs
    ADD COLUMN max_attempts INTEGER NOT NULL DEFAULT 1
        CHECK (max_attempts > 0);

ALTER TABLE assessment_attempts
    ALTER COLUMN attempt_number TYPE INTEGER USING attempt_number::INTEGER;

ALTER TABLE assessment_attempts
    DROP CONSTRAINT assessment_attempts_attempt_number_check,
    ADD CONSTRAINT chk_assessment_attempts_attempt_number_positive
        CHECK (attempt_number > 0);

INSERT INTO permissions (code, name, description, module)
VALUES (
    'ASSESSMENT_ATTEMPT_RESET',
    'Authorize Assessment Attempt Retakes',
    'Reset a completed assessment attempt to permit an authorized retake.',
    'ASSESSMENTS'
)
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'ASSESSMENT_ATTEMPT_RESET'
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;
