-- Step 1: Create the Gender ENUM type
CREATE TYPE gender_enum AS ENUM ('MALE', 'FEMALE', 'OTHER');

-- Step 2: Convert existing VARCHAR data to uppercase to match the ENUM values (defensive cleanup)
UPDATE student_profiles
SET gender = UPPER(TRIM(gender))
WHERE gender IS NOT NULL;

-- Step 3: Alter the column type using explicit casting
ALTER TABLE student_profiles
    ALTER COLUMN gender TYPE gender_enum
        USING gender::gender_enum;