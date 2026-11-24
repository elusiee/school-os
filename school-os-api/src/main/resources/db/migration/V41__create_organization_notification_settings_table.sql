CREATE TABLE organization_notification_settings (
                                                    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                                    organization_id UUID NOT NULL,
                                                    setting_group VARCHAR(50) NOT NULL,   -- 'EMAIL' or 'SMS'
                                                    setting_key VARCHAR(255) NOT NULL,    -- e.g., 'SMTP_HOST', 'TWILIO_AUTH_TOKEN'
                                                    setting_value TEXT NOT NULL,
                                                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                                    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                                    CONSTRAINT uq_organization_notification_setting
                                                        UNIQUE (organization_id, setting_group, setting_key)
);

CREATE INDEX idx_organization_notification_settings_org
    ON organization_notification_settings(organization_id);