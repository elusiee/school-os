CREATE TABLE password_reset_tokens (
                                       id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                       token VARCHAR(500) NOT NULL UNIQUE,
                                       user_id UUID NOT NULL,
                                       expiry_date TIMESTAMP WITH TIME ZONE NOT NULL,

    -- 💡 Cascades automatically if a user account is deleted from the core table
                                       CONSTRAINT fk_password_reset_user
                                           FOREIGN KEY (user_id)
                                               REFERENCES users (id)
                                               ON DELETE CASCADE
);

-- 💡 High-Performance Optimization: Adds an index for near-instant token verification lookups
CREATE INDEX idx_password_reset_token_lookup ON password_reset_tokens (token);
