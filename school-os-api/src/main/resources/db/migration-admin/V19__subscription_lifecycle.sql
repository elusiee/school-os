-- V19: trial lifecycle, academic-session instalments and auditable manual overrides.

ALTER TABLE subscriptions
    ADD COLUMN IF NOT EXISTS trial_started_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS trial_ends_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS billing_arrangement VARCHAR(40) NOT NULL DEFAULT 'FULL_UPFRONT',
    ADD COLUMN IF NOT EXISTS instalment_count INTEGER;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_subscriptions_billing_arrangement') THEN
        ALTER TABLE subscriptions
            ADD CONSTRAINT chk_subscriptions_billing_arrangement
                CHECK (billing_arrangement IN ('FULL_UPFRONT', 'MONTHLY_INSTALMENTS'));
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS subscription_instalments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    subscription_id UUID NOT NULL REFERENCES subscriptions(id) ON DELETE CASCADE,
    payment_id UUID REFERENCES payments(id) ON DELETE SET NULL,
    sequence INTEGER NOT NULL,
    due_date TIMESTAMPTZ NOT NULL,
    amount NUMERIC(15, 2) NOT NULL,
    currency VARCHAR(10) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    paid_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_subscription_instalment_sequence UNIQUE (subscription_id, sequence),
    CONSTRAINT chk_subscription_instalment_status
        CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'SKIPPED'))
);

CREATE INDEX IF NOT EXISTS idx_subscription_instalments_due
    ON subscription_instalments (due_date) WHERE status = 'PENDING';

CREATE TABLE IF NOT EXISTS subscription_entitlement_overrides (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    resource_code VARCHAR(80) NOT NULL,
    value VARCHAR(80) NOT NULL,
    reason TEXT,
    actor_admin_id UUID REFERENCES platform_admins(id) ON DELETE SET NULL,
    expires_at TIMESTAMPTZ,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_subscription_override_value CHECK (btrim(value) <> '')
);

CREATE INDEX IF NOT EXISTS idx_subscription_overrides_org
    ON subscription_entitlement_overrides (organization_id, resource_code)
    WHERE active = TRUE;

-- One 30-day trial per organisation is enforced in code by checking for an
-- existing subscription whose plan code is TRIAL; no schema-level counter is needed.
