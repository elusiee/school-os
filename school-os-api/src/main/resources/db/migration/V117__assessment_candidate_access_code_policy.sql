ALTER TABLE organizations
    ADD COLUMN candidate_access_code_format VARCHAR(16) NOT NULL DEFAULT 'ALPHANUMERIC',
    ADD CONSTRAINT organizations_candidate_access_code_format_check
        CHECK (candidate_access_code_format IN ('ALPHANUMERIC', 'NUMERIC'));

ALTER TABLE assessment_device_leases
    ADD COLUMN access_code_format VARCHAR(16),
    ADD CONSTRAINT assessment_device_lease_access_code_format_check
        CHECK (access_code_format IS NULL OR access_code_format IN ('ALPHANUMERIC', 'NUMERIC')),
    ADD CONSTRAINT assessment_device_lease_access_code_format_state_check
        CHECK (access_code_format IS NULL OR access_code_hash IS NOT NULL);

CREATE INDEX idx_assessment_active_candidate_codes
    ON assessment_device_leases (organization_id, access_code_hash, access_code_expires_at)
    WHERE status = 'CREDENTIAL_ISSUED' AND access_code_hash IS NOT NULL;
