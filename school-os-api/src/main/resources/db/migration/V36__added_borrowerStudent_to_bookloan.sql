-- 1. Rename must be its own top-level statement.
--    (RENAME is not one of the comma-separated ALTER TABLE sub-actions.)
ALTER TABLE library_loans RENAME COLUMN borrower_id TO borrower_user_id;

-- 2. Everything else can go in one ALTER TABLE.
ALTER TABLE library_loans
    ALTER COLUMN borrower_user_id DROP NOT NULL,
    ADD COLUMN borrower_type       varchar(20) NOT NULL DEFAULT 'USER',
    ADD COLUMN borrower_student_id uuid REFERENCES student_profiles(id);

-- 3. Exactly-one-borrower invariant.
ALTER TABLE library_loans
    ADD CONSTRAINT chk_library_loans_borrower
        CHECK (
            (borrower_type = 'USER'    AND borrower_user_id    IS NOT NULL AND borrower_student_id IS NULL)
                OR (borrower_type = 'STUDENT' AND borrower_student_id IS NOT NULL AND borrower_user_id    IS NULL)
            );

-- 4. Lookup indexes for each branch of the borrower.
CREATE INDEX idx_library_loans_borrower_user
    ON library_loans (borrower_user_id)
    WHERE borrower_user_id IS NOT NULL;

CREATE INDEX idx_library_loans_borrower_student
    ON library_loans (borrower_student_id)
    WHERE borrower_student_id IS NOT NULL;