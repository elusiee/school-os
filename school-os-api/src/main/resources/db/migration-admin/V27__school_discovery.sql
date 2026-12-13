-- Technical, pre-authentication discovery challenges. These rows contain no
-- school-user, platform-admin, membership or password data: only keyed hashes,
-- expiry/attempt state and timestamps. All school account lookup remains in
-- school_db against the existing users/organizations tables.
CREATE TABLE school_discovery_challenges (
    id               UUID PRIMARY KEY,
    email_hmac       VARCHAR(128) NOT NULL,
    key_version      VARCHAR(16)  NOT NULL,
    code_hmac        VARCHAR(128) NOT NULL,
    attempts         INTEGER      NOT NULL DEFAULT 0,
    code_consumed_at TIMESTAMP WITH TIME ZONE,
    expires_at       TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at       TIMESTAMP WITH TIME ZONE,
    last_sent_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    sends_day        DATE         NOT NULL,
    sends_today      INTEGER      NOT NULL DEFAULT 1,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_discovery_challenge_email  ON school_discovery_challenges (email_hmac);
CREATE UNIQUE INDEX uq_discovery_challenge_email ON school_discovery_challenges (email_hmac);
CREATE INDEX idx_discovery_challenge_expiry ON school_discovery_challenges (expires_at);

CREATE TABLE school_discovery_sessions (
    id           UUID PRIMARY KEY,
    challenge_id UUID NOT NULL
        REFERENCES school_discovery_challenges(id) ON DELETE CASCADE,
    email_hmac   VARCHAR(128) NOT NULL,
    token_hash   VARCHAR(128) NOT NULL UNIQUE,
    expires_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    consumed_at  TIMESTAMP WITH TIME ZONE,
    revoked_at   TIMESTAMP WITH TIME ZONE,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_discovery_session_email  ON school_discovery_sessions (email_hmac);
CREATE INDEX idx_discovery_session_expiry ON school_discovery_sessions (expires_at);
