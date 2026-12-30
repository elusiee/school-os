ALTER TABLE gate_dismissal_policy_windows
    ALTER COLUMN day_of_week TYPE INTEGER USING day_of_week::INTEGER;

ALTER TABLE student_dismissal_decision_windows
    ALTER COLUMN day_of_week TYPE INTEGER USING day_of_week::INTEGER;
