-- Free-form manual payment details: schools write all bank/routing/instruction
-- text in one box instead of being limited to fixed fields.
ALTER TABLE school_payment_settings
    ADD COLUMN IF NOT EXISTS bank_details TEXT;

UPDATE school_payment_settings
SET bank_details = CONCAT_WS(E'\n',
    CASE WHEN bank_name IS NOT NULL AND bank_name <> '' THEN CONCAT('Bank: ', bank_name) END,
    CASE WHEN account_name IS NOT NULL AND account_name <> '' THEN CONCAT('Account name: ', account_name) END,
    CASE WHEN account_number IS NOT NULL AND account_number <> '' THEN CONCAT('Account number: ', account_number) END,
    CASE WHEN payment_instructions IS NOT NULL AND payment_instructions <> '' THEN payment_instructions END)
WHERE bank_details IS NULL AND (bank_name IS NOT NULL OR account_name IS NOT NULL
    OR account_number IS NOT NULL OR payment_instructions IS NOT NULL);
