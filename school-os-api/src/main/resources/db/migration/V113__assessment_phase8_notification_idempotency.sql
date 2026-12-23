ALTER TABLE internal_notifications
    ADD COLUMN idempotency_key VARCHAR(128);

CREATE UNIQUE INDEX uq_internal_notifications_organization_idempotency
    ON internal_notifications (organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
