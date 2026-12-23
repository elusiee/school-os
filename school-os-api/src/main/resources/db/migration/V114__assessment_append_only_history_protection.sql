-- Assessment history rows are append-only audit records.
-- Inserts remain permitted; ordinary UPDATE and DELETE operations are rejected.

CREATE OR REPLACE FUNCTION prevent_assessment_history_mutation()
RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Assessment history records are append-only: %', TG_TABLE_NAME
        USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER trg_assessment_attempt_result_mark_history_append_only
    BEFORE UPDATE OR DELETE ON assessment_attempt_result_mark_history
    FOR EACH ROW EXECUTE FUNCTION prevent_assessment_history_mutation();

CREATE TRIGGER trg_assessment_attempt_result_corrections_append_only
    BEFORE UPDATE OR DELETE ON assessment_attempt_result_corrections
    FOR EACH ROW EXECUTE FUNCTION prevent_assessment_history_mutation();

CREATE TRIGGER trg_assessment_cbt_score_reconciliations_append_only
    BEFORE UPDATE OR DELETE ON assessment_cbt_score_reconciliations
    FOR EACH ROW EXECUTE FUNCTION prevent_assessment_history_mutation();
