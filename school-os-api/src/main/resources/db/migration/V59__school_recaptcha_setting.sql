-- Per-school reCAPTCHA toggle. The platform-wide RECAPTCHA_ENABLED feature flag
-- remains the master gate; this value can only take effect when that flag is on.
ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS recaptcha_enabled BOOLEAN NOT NULL DEFAULT FALSE;
