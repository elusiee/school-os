-- Per-school payment configuration: manual bank details shown to parents and
-- school-specific Paystack credentials. One row per organization.
CREATE TABLE IF NOT EXISTS school_payment_settings (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL UNIQUE REFERENCES organizations(id) ON DELETE CASCADE,
    manual_payment_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    bank_name VARCHAR(150),
    account_name VARCHAR(200),
    account_number VARCHAR(60),
    payment_instructions TEXT,
    payment_provider VARCHAR(30) NOT NULL DEFAULT 'PAYSTACK',
    paystack_secret_key TEXT,
    paystack_public_key VARCHAR(200),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_school_payment_settings_org
    ON school_payment_settings(organization_id);
