-- 1. Drop the restrictive old check constraint
ALTER TABLE announcement_broadcasts
DROP CONSTRAINT IF EXISTS chk_announcement_broadcasts_status;

-- 2. Re-create the constraint with 'SCHEDULED' added to the valid status pool
ALTER TABLE announcement_broadcasts
    ADD CONSTRAINT chk_announcement_broadcasts_status
        CHECK (dispatch_status IN ('DRAFT', 'SCHEDULED', 'PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'PARTIALLY_FAILED'));
