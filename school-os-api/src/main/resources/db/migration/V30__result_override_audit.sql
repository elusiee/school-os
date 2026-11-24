CREATE TABLE result_override_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    term_result_id UUID NOT NULL REFERENCES term_results(id) ON DELETE CASCADE,
    overridden_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    previous_total NUMERIC(6,2) NOT NULL,
    new_total NUMERIC(6,2) NOT NULL,
    reason TEXT NOT NULL,
    logged_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_result_override_logs_result ON result_override_logs(term_result_id, logged_at DESC);
