ALTER TABLE organizations
    ADD COLUMN candidate_access_code_length INTEGER NOT NULL DEFAULT 6,
    ADD CONSTRAINT organizations_candidate_access_code_length_check
        CHECK (candidate_access_code_length BETWEEN 6 AND 12);

ALTER TABLE assessment_device_leases
    ADD COLUMN access_code_length INTEGER,
    ADD CONSTRAINT assessment_device_lease_access_code_length_check
        CHECK (access_code_length IS NULL OR access_code_length BETWEEN 6 AND 12),
    ADD CONSTRAINT assessment_device_lease_access_code_length_state_check
        CHECK (access_code_length IS NULL OR (access_code_format IS NOT NULL AND access_code_hash IS NOT NULL));
