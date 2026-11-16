-- =====================================================================
-- V40: Announcement broadcast worker lifecycle
--
-- Lifecycle:  DRAFT -> PENDING -> PROCESSING -> COMPLETED
--                                            -> PARTIALLY_FAILED
--                                            -> FAILED
-- A broadcast that cannot be fully delivered goes back to PENDING (with a
-- back-off in next_attempt_at) until it succeeds or runs out of attempts.
--
-- NOTE: V37 / V39 are intentionally NOT edited (Flyway checksums). Everything
-- that was wrong in them is corrected here.
-- =====================================================================

-- 1. V37's CHECK constraint did not allow DRAFT, so "save as draft" failed
--    with a constraint violation.
ALTER TABLE announcement_broadcasts
    DROP CONSTRAINT IF EXISTS chk_announcement_broadcasts_status;

ALTER TABLE announcement_broadcasts
    ADD CONSTRAINT chk_announcement_broadcasts_status
        CHECK (dispatch_status IN (
                                   'DRAFT', 'PENDING', 'PROCESSING', 'COMPLETED',
                                   'PARTIALLY_FAILED', 'FAILED'
            ));

-- 2. Rows must never become "ready to send" by accident.
ALTER TABLE announcement_broadcasts
    ALTER COLUMN dispatch_status SET DEFAULT 'DRAFT';

-- 3. New columns.
ALTER TABLE announcement_broadcasts
    ADD COLUMN IF NOT EXISTS next_attempt_at TIMESTAMPTZ NULL,
    ADD COLUMN IF NOT EXISTS custom_variables JSONB NOT NULL DEFAULT '{}'::jsonb;

-- 4. Legacy rows. Before this migration nothing ever updated dispatch_status,
--    so every old row is still 'PENDING' even though the old @Async code
--    already sent it. If we left them PENDING the worker would e-mail/SMS all
--    of those old announcements to parents again.
--    They are moved to DRAFT: nothing is re-sent, and you can still open one
--    and use POST /notifications/broadcasts/{id}/send to send it on purpose.
--    (Delete this statement only if you really want the worker to send them.)
UPDATE announcement_broadcasts
   SET dispatch_status = 'DRAFT',
       updated_at      = CURRENT_TIMESTAMP
 WHERE dispatch_status = 'PENDING'
   AND dispatched_at IS NULL
   AND attempt_count = 0;

-- 5. Worker query support (next_attempt_at is part of the polling filter).
DROP INDEX IF EXISTS idx_announcement_broadcasts_pending;
CREATE INDEX idx_announcement_broadcasts_pending
    ON announcement_broadcasts (next_attempt_at, created_at)
    WHERE dispatch_status = 'PENDING';

-- 6. Per-recipient delivery ledger. This is what makes retries safe: a retry
--    only touches deliveries that are not SENT yet, so people who already got
--    the message are never messaged twice.
CREATE TABLE announcement_broadcast_deliveries (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    broadcast_id  UUID         NOT NULL,
    channel       VARCHAR(20)  NOT NULL,
    recipient     VARCHAR(320) NOT NULL,
    status        VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    attempt_count INTEGER      NOT NULL DEFAULT 0,
    last_error    TEXT         NULL,
    provider      VARCHAR(40)  NULL,
    sent_at       TIMESTAMPTZ  NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_announcement_deliveries_broadcast
        FOREIGN KEY (broadcast_id)
            REFERENCES announcement_broadcasts (id) ON DELETE CASCADE,

    CONSTRAINT chk_announcement_deliveries_channel
        CHECK (channel IN ('EMAIL', 'SMS', 'WHATSAPP', 'IN_APP')),

    CONSTRAINT chk_announcement_deliveries_status
        CHECK (status IN ('PENDING', 'SENT', 'FAILED')),

    CONSTRAINT uk_announcement_deliveries_target
        UNIQUE (broadcast_id, channel, recipient)
);

CREATE INDEX idx_announcement_deliveries_broadcast_status
    ON announcement_broadcast_deliveries (broadcast_id, status);

-- 7. Attachments live in their own table so listing broadcasts never loads
--    file bytes. (V37's attachments JSONB column now only holds metadata.)
CREATE TABLE announcement_broadcast_attachments (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    broadcast_id UUID         NOT NULL,
    file_name    VARCHAR(255) NOT NULL,
    content_type VARCHAR(150) NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    content      BYTEA        NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_announcement_attachments_broadcast
        FOREIGN KEY (broadcast_id)
            REFERENCES announcement_broadcasts (id) ON DELETE CASCADE
);

CREATE INDEX idx_announcement_attachments_broadcast
    ON announcement_broadcast_attachments (broadcast_id);
