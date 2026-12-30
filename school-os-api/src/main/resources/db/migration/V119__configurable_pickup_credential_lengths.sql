ALTER TABLE gate_configurations
    ADD COLUMN pickup_credential_code_length INTEGER NOT NULL DEFAULT 6
        CHECK (pickup_credential_code_length BETWEEN 6 AND 12),
    ADD COLUMN pickup_credential_secret_length INTEGER NOT NULL DEFAULT 6
        CHECK (pickup_credential_secret_length BETWEEN 6 AND 12);
