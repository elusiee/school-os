CREATE OR REPLACE FUNCTION prevent_assessment_attempt_answer_mutation_after_submission() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM assessment_attempts
        WHERE id = OLD.attempt_id
          AND status IN ('SUBMITTED', 'AUTO_SUBMITTED', 'ABANDONED', 'RESET')
    ) THEN
        RAISE EXCEPTION 'Submitted assessment attempt answers are immutable';
    END IF;
    RETURN NEW;
END;
$$;
