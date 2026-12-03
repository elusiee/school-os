CREATE TABLE IF NOT EXISTS rc_fee_access_policies (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL UNIQUE REFERENCES organizations(id) ON DELETE CASCADE,
    allow_part_payment_access BOOLEAN NOT NULL DEFAULT TRUE,
    allow_owing_school_fees BOOLEAN NOT NULL DEFAULT TRUE,
    allow_owing_other_fees BOOLEAN NOT NULL DEFAULT TRUE,
    updated_by UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
