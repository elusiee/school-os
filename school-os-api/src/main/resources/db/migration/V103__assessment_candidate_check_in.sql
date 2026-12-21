CREATE TABLE assessment_candidate_check_ins (
    candidate_id UUID PRIMARY KEY
        REFERENCES assessment_candidates(id) ON DELETE RESTRICT,
    checked_in_by UUID NOT NULL
        REFERENCES users(id) ON DELETE RESTRICT,
    student_id_card_version INTEGER NOT NULL
        CHECK (student_id_card_version > 0),
    checked_in_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE FUNCTION prevent_assessment_candidate_check_in_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Assessment candidate check-in records are immutable';
END;
$$;

CREATE TRIGGER trg_assessment_candidate_check_ins_immutable
    BEFORE UPDATE OR DELETE ON assessment_candidate_check_ins
    FOR EACH ROW EXECUTE FUNCTION prevent_assessment_candidate_check_in_mutation();
