-- TOTP two-factor authentication for platform administrators (school_admin_db only).
-- Mirrors the school tables but is bound to platform_admins and never touched
-- through the school datasource.

CREATE TABLE platform_admin_two_factor_auth (
    admin_id UUID PRIMARY KEY,
    secret_ciphertext TEXT,
    pending_secret_ciphertext TEXT,
    pending_expires_at TIMESTAMP WITH TIME ZONE,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    last_accepted_time_step BIGINT,
    enabled_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_platform_admin_2fa_auth_admin FOREIGN KEY (admin_id)
        REFERENCES platform_admins(id) ON DELETE CASCADE
);

CREATE TABLE platform_admin_two_factor_recovery_codes (
    id UUID PRIMARY KEY,
    admin_id UUID NOT NULL,
    code_hash VARCHAR(64) NOT NULL,
    salt VARCHAR(64) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    consumed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT fk_platform_admin_2fa_recovery_auth FOREIGN KEY (admin_id)
        REFERENCES platform_admin_two_factor_auth(admin_id) ON DELETE CASCADE
);

CREATE INDEX idx_platform_admin_2fa_recovery_admin
    ON platform_admin_two_factor_recovery_codes (admin_id);

CREATE TABLE platform_admin_two_factor_challenges (
    id UUID PRIMARY KEY,
    admin_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    purpose VARCHAR(20) NOT NULL,
    domain VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    consumed_at TIMESTAMP WITH TIME ZONE,
    attempts INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT fk_platform_admin_2fa_challenge_admin FOREIGN KEY (admin_id)
        REFERENCES platform_admins(id) ON DELETE CASCADE
);

CREATE UNIQUE INDEX uk_platform_admin_2fa_challenge_token_hash
    ON platform_admin_two_factor_challenges (token_hash);

CREATE INDEX idx_platform_admin_2fa_challenge_admin
    ON platform_admin_two_factor_challenges (admin_id);
