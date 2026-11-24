CREATE TABLE refresh_tokens (
                                id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                user_id UUID NOT NULL,
                                token_hash VARCHAR(512) NOT NULL UNIQUE,
                                device_info VARCHAR(255),
                                issued_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                expires_at TIMESTAMPTZ NOT NULL,
                                revoked_at TIMESTAMPTZ,
                                CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- Index user_id and token_hash for ultra-fast lookup during verification and logout
CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens(user_id);
CREATE INDEX idx_refresh_tokens_hash ON refresh_tokens(token_hash);

-- Add a last_login_at column to your existing users table for the audit trail
ALTER TABLE users ADD COLUMN last_login_at TIMESTAMPTZ;
