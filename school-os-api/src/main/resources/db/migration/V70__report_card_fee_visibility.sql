ALTER TABLE fee_structures
    ADD COLUMN fee_category VARCHAR(32) NOT NULL DEFAULT 'SCHOOL_FEES';

ALTER TABLE fee_structures
    ADD CONSTRAINT chk_fee_structures_fee_category
        CHECK (fee_category IN ('SCHOOL_FEES', 'OTHER_FEES'));
