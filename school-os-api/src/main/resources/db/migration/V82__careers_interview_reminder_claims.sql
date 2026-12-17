-- V83__careers_interview_reminder_claims.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Reconstructed from the current career_interview schema, repository query,
-- and reminder scheduler implementation.
-- Original Flyway checksum: -1012613831 (cannot be reproduced from the schema).
-- Expected prerequisite: V81 career_interview table.

ALTER TABLE career_interview
    ADD COLUMN reminder_status VARCHAR(20),
    ADD COLUMN reminder_claimed_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN reminder_dispatched_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN reminder_failed_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN reminder_last_error TEXT,
    ADD COLUMN reminder_attempt_count INTEGER NOT NULL DEFAULT 0;

CREATE INDEX idx_career_interview_reminder_claim
    ON career_interview(reminder_status, scheduled_start_at)
    WHERE reminder_status IS NULL
       OR reminder_status IN ('NOT_SENT', 'FAILED_RETRYABLE');

CREATE INDEX idx_career_interview_claimed_timeout
    ON public.career_interview USING btree (reminder_status, reminder_claimed_at)
    WHERE reminder_status = 'CLAIMED';