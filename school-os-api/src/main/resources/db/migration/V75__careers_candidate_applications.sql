-- V75__careers_candidate_applications.sql
--
-- RECONSTRUCTED MIGRATION (not the original source).
-- Reconstructed from the current PostgreSQL schema and CareerApplication /
-- CareerApplicationDocument entities.
-- Original Flyway checksum from the history: -1121887061 (not reproducible
-- from this reconstructed SQL).
--
-- Expected prerequisites:
--   * V73 candidate authentication foundation
--   * V74 career_vacancy
--
-- The application CV pointer references career_application_document, so the
-- document table is created first and the circular relationship is added last.

CREATE TABLE career_application (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vacancy_id UUID NOT NULL,
    candidate_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    branch_id UUID,
    status VARCHAR(40) NOT NULL DEFAULT 'SUBMITTED',
    cover_letter TEXT,
    phone_snapshot VARCHAR(50),
    cv_document_id UUID,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    withdrawn_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_career_application_status
        CHECK (status IN (
            'SUBMITTED',
            'UNDER_REVIEW',
            'SHORTLISTED',
            'INTERVIEW',
            'OFFERED',
            'HIRED',
            'REJECTED',
            'WITHDRAWN'
        )),
    CONSTRAINT career_application_vacancy_id_fkey
        FOREIGN KEY (vacancy_id) REFERENCES career_vacancy(id),
    CONSTRAINT career_application_candidate_id_fkey
        FOREIGN KEY (candidate_id) REFERENCES career_candidate_account(id),
    CONSTRAINT career_application_organization_id_fkey
        FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT career_application_branch_id_fkey
        FOREIGN KEY (branch_id) REFERENCES branches(id)
);

CREATE TABLE career_application_document (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL,
    candidate_id UUID NOT NULL,
    document_type VARCHAR(50) NOT NULL,
    original_file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    storage_key VARCHAR(500) NOT NULL,
    uploaded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT career_application_document_application_id_fkey
        FOREIGN KEY (application_id)
        REFERENCES career_application(id)
        ON DELETE CASCADE,
    CONSTRAINT career_application_document_candidate_id_fkey
        FOREIGN KEY (candidate_id)
        REFERENCES career_candidate_account(id)
);

ALTER TABLE career_application
    ADD CONSTRAINT fk_career_application_cv_document
    FOREIGN KEY (cv_document_id)
    REFERENCES career_application_document(id);

CREATE INDEX idx_career_application_candidate
    ON career_application(candidate_id, submitted_at DESC);

CREATE INDEX idx_career_application_org
    ON career_application(organization_id, submitted_at DESC);

CREATE INDEX idx_career_application_vacancy
    ON career_application(vacancy_id, submitted_at DESC);

CREATE UNIQUE INDEX uq_career_application_active_candidate_vacancy
    ON public.career_application USING btree (candidate_id, vacancy_id)
    WHERE status NOT IN ('WITHDRAWN', 'REJECTED');

CREATE INDEX idx_career_application_document_application
    ON career_application_document(application_id);
