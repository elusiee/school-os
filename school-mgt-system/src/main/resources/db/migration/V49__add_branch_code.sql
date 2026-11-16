-- Optional short code used by branch-aware admission-number formats ({BRANCH}).
-- Nullable on purpose: existing campuses keep working unchanged.
ALTER TABLE branches
    ADD COLUMN code VARCHAR(20);

-- Stored codes are normalized to uppercase by the application. This is a final guard.
ALTER TABLE branches
    ADD CONSTRAINT chk_branches_code_format
        CHECK (code IS NULL OR code ~ '^[A-Z0-9-]+$');

-- PostgreSQL treats NULLs as distinct, so any number of campuses may omit a code.
ALTER TABLE branches
    ADD CONSTRAINT uq_branches_organization_code
        UNIQUE (organization_id, code);
