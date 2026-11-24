CREATE TABLE IF NOT EXISTS internal_notifications (
                                                      id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
                                                      organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
                                                      branch_id UUID REFERENCES branches(id) ON DELETE RESTRICT,
                                                      title VARCHAR(255) NOT NULL,
                                                      message TEXT NOT NULL,
                                                      is_read BOOLEAN NOT NULL DEFAULT FALSE,
                                                      target_role VARCHAR(50), -- e.g., 'ACCOUNTANT', 'ADMIN' so only relevant staff see it
                                                      created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Optimize notification list scans for active school staff dashboards
CREATE INDEX IF NOT EXISTS idx_internal_notifications_lookup ON internal_notifications(branch_id, is_read);

-- 1. Safely add the organization email column to your schema catalog
ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS email VARCHAR(255);

-- 2. Add an optimization index filter to ensure lookups stay lightning fast
CREATE INDEX IF NOT EXISTS idx_organizations_email ON organizations(email);