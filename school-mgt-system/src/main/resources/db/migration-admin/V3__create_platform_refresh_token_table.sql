CREATE TABLE platform_refresh_tokens (
                                id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                admin_id UUID NOT NULL,
                                token_hash VARCHAR(512) NOT NULL UNIQUE,
                                device_info VARCHAR(255),
                                issued_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                                expires_at TIMESTAMPTZ NOT NULL,
                                revoked_at TIMESTAMPTZ,
                                CONSTRAINT fk_platform_refresh_tokens_user FOREIGN KEY (admin_id) REFERENCES platform_admins(id) ON DELETE CASCADE
);

-- Index user_id and token_hash for ultra-fast lookup during verification and logout
CREATE INDEX idx_platform_refresh_tokens_admin_id ON platform_refresh_tokens(admin_id);
CREATE INDEX idx_platform_refresh_tokens_hash ON platform_refresh_tokens(token_hash);
