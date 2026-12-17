-- V84__careers_interview_reminder_claim_token.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Reconstructed from the current career_interview schema and CareerInterview entity.
-- Original Flyway checksum: 726972155 (cannot be reproduced from the schema).
-- Expected prerequisite: V83 reminder-claim columns.

ALTER TABLE career_interview
    ADD COLUMN reminder_claim_token VARCHAR(64);