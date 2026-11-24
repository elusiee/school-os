-- TOTP two-factor authentication for school users (school_db only).
-- Secrets are AES-256-GCM ciphertext; recovery codes and challenge tokens are
-- stored as hashes. Nothing here is shared with the platform-admin database.

CREATE TABLE user_two_factor_auth (
    user_id UUID PRIMARY KEY,
    organization_id UUID NOT NULL,
    secret_ciphertext TEXT,
    pending_secret_ciphertext TEXT,
    pending_expires_at TIMESTAMP WITH TIME ZONE,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    last_accepted_time_step BIGINT,
    enabled_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_2fa_auth_user FOREIGN KEY (user_id)
        REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_user_2fa_auth_organization FOREIGN KEY (organization_id)
        REFERENCES organizations(id) ON DELETE CASCADE
);

CREATE INDEX idx_user_2fa_auth_organization
    ON user_two_factor_auth (organization_id);

CREATE TABLE user_two_factor_recovery_codes (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    code_hash VARCHAR(64) NOT NULL,
    salt VARCHAR(64) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    consumed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_user_2fa_recovery_auth FOREIGN KEY (user_id)
        REFERENCES user_two_factor_auth(user_id) ON DELETE CASCADE
);

CREATE INDEX idx_user_2fa_recovery_user
    ON user_two_factor_recovery_codes (user_id);

CREATE TABLE user_two_factor_challenges (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    purpose VARCHAR(20) NOT NULL,
    domain VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    consumed_at TIMESTAMP WITH TIME ZONE,
    attempts INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT fk_user_2fa_challenge_user FOREIGN KEY (user_id)
        REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_user_2fa_challenge_organization FOREIGN KEY (organization_id)
        REFERENCES organizations(id) ON DELETE CASCADE
);

CREATE UNIQUE INDEX uk_user_2fa_challenge_token_hash
    ON user_two_factor_challenges (token_hash);

CREATE INDEX idx_user_2fa_challenge_user
    ON user_two_factor_challenges (user_id);
