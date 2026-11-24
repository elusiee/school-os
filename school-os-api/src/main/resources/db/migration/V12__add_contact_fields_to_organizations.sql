-- 1. Safely add the address and phone text string fields to the organizations table
ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS address VARCHAR(500),
    ADD COLUMN IF NOT EXISTS phone VARCHAR(50);

-- 2. Backfill existing data columns with temporary test strings to prevent empty constraints
UPDATE organizations SET address = 'Unconfigured Corporate Address', phone = '+2340000000000' WHERE address IS NULL;

-- 3. Optimization Step: Inject index flags for fast support desk tenant lookups later
CREATE INDEX IF NOT EXISTS idx_organizations_contact_lookup ON organizations(phone);
