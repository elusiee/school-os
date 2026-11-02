-- Safely append the audit tracking timestamp column to your existing history schema
ALTER TABLE student_enrollment_histories
    ADD COLUMN IF NOT EXISTS transferred_at TIMESTAMPTZ NOT NULL DEFAULT now();

-- Create an index to keep historical timeline generation fast
CREATE INDEX IF NOT EXISTS idx_seh_transferred_at ON student_enrollment_histories(transferred_at);
