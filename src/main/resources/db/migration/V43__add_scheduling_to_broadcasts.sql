ALTER TABLE announcement_broadcasts
    ADD COLUMN scheduled_for TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;

-- Create a highly optimized composite covering index for your background worker polling queries
CREATE INDEX idx_announcement_broadcasts_polling_v2
    ON announcement_broadcasts(dispatch_status, scheduled_for, next_attempt_at);
