-- V73__careers_candidate_auth_foundation.sql
--
-- RECONSTRUCTED MIGRATION
-- This is a proposed reconstruction based on the previously reviewed draft.
-- It is NOT the original migration and will NOT reproduce the original
-- Flyway checksum (-1983260042).
--
-- Test this on a disposable PostgreSQL database with the same V1-V72
-- baseline as School OS. Do not run it against staging or production.
--
-- Review the resulting schema against school_db_schema_20261212.sql
-- before treating this reconstruction as authoritative.

CREATE TABLE career_candidate_account (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email_normalized VARCHAR(320) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    phone VARCHAR(50),
    email_verified_at TIMESTAMP,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_career_candidate_account_email
        UNIQUE (email_normalized)
);

CREATE TABLE career_candidate_profile (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    candidate_id UUID NOT NULL,
    headline VARCHAR(255),
    location VARCHAR(255),
    bio TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_career_candidate_profile_candidate
        UNIQUE (candidate_id),
    CONSTRAINT fk_career_candidate_profile_candidate
        FOREIGN KEY (candidate_id)
        REFERENCES career_candidate_account(id)
        ON DELETE CASCADE
);

CREATE TABLE career_candidate_email_verification_token (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    candidate_id UUID NOT NULL,
    token_hash VARCHAR(255) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    consumed_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_career_candidate_email_verification_token_hash
        UNIQUE (token_hash),
    CONSTRAINT fk_career_candidate_email_verification_token_candidate
        FOREIGN KEY (candidate_id)
        REFERENCES career_candidate_account(id)
        ON DELETE CASCADE
);

CREATE TABLE career_candidate_password_reset_token (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    candidate_id UUID NOT NULL,
    token_hash VARCHAR(255) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    consumed_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_career_candidate_password_reset_token_hash
        UNIQUE (token_hash),
    CONSTRAINT fk_career_candidate_password_reset_token_candidate
        FOREIGN KEY (candidate_id)
        REFERENCES career_candidate_account(id)
        ON DELETE CASCADE
);

CREATE TABLE career_candidate_refresh_token (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    candidate_id UUID NOT NULL,
    token_hash VARCHAR(512) NOT NULL,
    token_family UUID NOT NULL,
    issued_at TIMESTAMP NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    revoked_at TIMESTAMP,
    replaced_by_token_id UUID,
    device_info VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_career_candidate_refresh_token_hash
        UNIQUE (token_hash),
    CONSTRAINT fk_career_candidate_refresh_token_candidate
        FOREIGN KEY (candidate_id)
        REFERENCES career_candidate_account(id)
        ON DELETE CASCADE,
    CONSTRAINT fk_career_candidate_refresh_token_replaced_by
        FOREIGN KEY (replaced_by_token_id)
        REFERENCES career_candidate_refresh_token(id)
);

CREATE INDEX idx_career_candidate_email_verification_candidate
    ON career_candidate_email_verification_token(candidate_id);

CREATE INDEX idx_career_candidate_password_reset_candidate
    ON career_candidate_password_reset_token(candidate_id);

CREATE INDEX idx_career_candidate_refresh_token_candidate
    ON career_candidate_refresh_token(candidate_id);

CREATE INDEX idx_career_candidate_refresh_token_family
    ON career_candidate_refresh_token(token_family);
