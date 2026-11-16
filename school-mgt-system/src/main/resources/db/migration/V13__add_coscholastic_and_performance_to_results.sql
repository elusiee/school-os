-- 1. Add flexible JSONB tracking storage spaces to the master term results ledger table
ALTER TABLE term_results
    ADD COLUMN IF NOT EXISTS coscholastic_metadata JSONB DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS performance_metadata JSONB DEFAULT '{}'::jsonb;

-- 2. Backfill existing rows with empty objects to prevent application-layer null pointer exceptions
UPDATE term_results SET coscholastic_metadata = '{}'::jsonb WHERE coscholastic_metadata IS NULL;
UPDATE term_results SET performance_metadata = '{}'::jsonb WHERE performance_metadata IS NULL;
