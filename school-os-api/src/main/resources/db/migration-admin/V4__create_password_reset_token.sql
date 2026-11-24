CREATE TABLE platform_password_reset_tokens (
                                       id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                       token VARCHAR(500) NOT NULL UNIQUE,
                                       admin_id UUID NOT NULL,
                                       expiry_date TIMESTAMP WITH TIME ZONE NOT NULL,

    -- 💡 Cascades automatically if a user account is deleted from the core table
                                       CONSTRAINT fk_platform_password_reset_user
                                           FOREIGN KEY (admin_id)
                                               REFERENCES platform_admins (id)
                                               ON DELETE CASCADE
);

-- 💡 High-Performance Optimization: Adds an index for near-instant token verification lookups
CREATE INDEX idx_platform_password_reset_token_lookup ON platform_password_reset_tokens (token);
