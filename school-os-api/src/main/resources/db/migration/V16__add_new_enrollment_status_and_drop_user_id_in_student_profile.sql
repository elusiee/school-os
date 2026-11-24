-- flyway:clean-disabled=true
-- flyway:execute-in-transaction=false
ALTER TYPE enrollment_status_enum ADD VALUE 'EXPELLED';

ALTER TABLE student_profiles
    DROP COLUMN IF EXISTS user_id;
