-- 3. Core Administrative Score Override Audit Ledger
CREATE TABLE score_override_logs (
                                     id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                     student_score_id UUID NOT NULL,
                                     overridden_by UUID NOT NULL,
                                     previous_score NUMERIC(5,2) NOT NULL,
                                     new_score NUMERIC(5,2) NOT NULL,
                                     reason TEXT NOT NULL,
                                     logged_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                     CONSTRAINT fk_sol_score FOREIGN KEY (student_score_id) REFERENCES student_scores(id) ON DELETE CASCADE,
                                     CONSTRAINT fk_sol_admin FOREIGN KEY (overridden_by) REFERENCES users(id) ON DELETE SET NULL
);

ALTER TABLE student_scores
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT now();

CREATE INDEX IF NOT EXISTS idx_seh_updated_at ON student_scores(updated_at);
