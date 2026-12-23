ALTER TABLE assessment_device_leases
    ADD COLUMN cleanup_nonce_hash VARCHAR(64),
    ADD COLUMN cleanup_nonce_expires_at TIMESTAMPTZ,
    ADD COLUMN cleanup_required_at TIMESTAMPTZ,
    ADD COLUMN cleanup_completed_at TIMESTAMPTZ;

ALTER TABLE assessment_device_leases
    ADD CONSTRAINT chk_assessment_device_cleanup_nonce
        CHECK (
            (cleanup_nonce_hash IS NULL)
            OR (
                length(cleanup_nonce_hash) = 64
                AND cleanup_nonce_expires_at IS NOT NULL
                AND cleanup_required_at IS NOT NULL
            )
        ),
    ADD CONSTRAINT chk_assessment_device_cleanup_completion
        CHECK (
            cleanup_completed_at IS NULL
            OR (cleanup_nonce_hash IS NOT NULL AND cleanup_required_at IS NOT NULL)
        );
