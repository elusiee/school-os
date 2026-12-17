
-- V95__careers_onboarding_evidence_replacement.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Based on the final schema and CareerOnboardingEvidence entity.
-- Original Flyway checksum: 784618345.
-- Expected prerequisite: V94 career_onboarding_evidence table.

ALTER TABLE career_onboarding_evidence
    ALTER COLUMN storage_key DROP NOT NULL,
    ALTER COLUMN original_file_name DROP NOT NULL,
    ALTER COLUMN content_type DROP NOT NULL,
    ALTER COLUMN file_size_bytes DROP NOT NULL;