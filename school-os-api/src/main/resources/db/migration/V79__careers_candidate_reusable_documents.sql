-- V80__careers_candidate_reusable_documents.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Reconstructed from the 2026-12-12 schema export and CareerCandidateDocument entity.
-- Original Flyway checksum: -2124737911 (cannot be reproduced from the schema).
-- Expected prerequisite: V73 candidate account foundation.

CREATE TABLE career_candidate_document (
    id UUID DEFAULT gen_random_uuid() NOT NULL,
    candidate_id UUID NOT NULL,
    document_type VARCHAR(50) NOT NULL,
    original_file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    storage_key VARCHAR(500) NOT NULL,
    uploaded_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT career_candidate_document_pkey
        PRIMARY KEY (id),

    CONSTRAINT ck_career_candidate_document_type
        CHECK (document_type IN ('CV', 'RESUME', 'SUPPORTING_DOCUMENT')),

    CONSTRAINT uq_career_candidate_document_storage_key
        UNIQUE (storage_key),

    CONSTRAINT career_candidate_document_candidate_id_fkey
        FOREIGN KEY (candidate_id)
        REFERENCES career_candidate_account(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_career_candidate_document_candidate
    ON career_candidate_document(candidate_id, uploaded_at DESC);