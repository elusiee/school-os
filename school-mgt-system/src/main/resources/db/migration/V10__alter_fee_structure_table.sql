ALTER TABLE fee_structures
    --  FIX: Wrapped the dynamic fallback organization UUID in single quotes
    ADD COLUMN organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT DEFAULT '10000000-0000-4000-8000-000000000001',
    ADD COLUMN created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_fee_structures_lookup
    ON fee_structures(branch_id, academic_session_id, is_active);
