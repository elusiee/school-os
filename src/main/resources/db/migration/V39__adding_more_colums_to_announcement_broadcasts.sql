ALTER TABLE announcement_broadcasts
    ADD COLUMN claimed_at TIMESTAMPTZ NULL,
    ADD COLUMN claim_token UUID NULL,
    ADD COLUMN attempt_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN last_error TEXT NULL;

ALTER TABLE announcement_broadcasts
    ADD COLUMN delivery_started_at TIMESTAMPTZ NULL;

CREATE INDEX idx_announcement_broadcasts_pending
    ON announcement_broadcasts (created_at)
    WHERE dispatch_status = 'PENDING';

CREATE INDEX idx_announcement_broadcasts_processing
    ON announcement_broadcasts (claimed_at)
    WHERE dispatch_status = 'PROCESSING';