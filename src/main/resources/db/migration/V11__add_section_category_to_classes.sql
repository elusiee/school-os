-- 1. Create a safe varchar field to store our new enum keys string
ALTER TABLE classes
    ADD COLUMN IF NOT EXISTS section_category VARCHAR(50);

-- 2. Backfill existing seeded school classes with a default safe fallback category to prevent NULL errors
UPDATE classes SET section_category = 'PRIMARY' WHERE section_category IS NULL;

-- 3. Apply a strict NOT NULL structural constraint constraint gate going forward
ALTER TABLE classes ALTER COLUMN section_category SET NOT NULL;

-- 4. Create an index optimization node to ensure dashboard filtering stays lightning fast
CREATE INDEX IF NOT EXISTS idx_classes_section_category ON classes(section_category);
