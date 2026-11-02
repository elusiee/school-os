-- Add other_names column safely to student_profiles table
ALTER TABLE student_profiles
    ADD COLUMN IF NOT EXISTS other_names VARCHAR(255) NULL;

-- Code Audit: If you ever concatenate full names, update your search indexes if necessary
