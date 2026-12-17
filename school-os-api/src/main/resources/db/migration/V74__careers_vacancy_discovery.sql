-- V74__careers_vacancy_discovery.sql
--
-- RECONSTRUCTED MIGRATION (not the original source).
-- Reconstructed from the current PostgreSQL schema and CareerVacancy entity.
-- Original Flyway checksum from the history: -104857630 (not reproducible
-- from this reconstructed SQL).
--
-- Expected prerequisite: V73 candidate foundation and School OS V1-V73 schema.

CREATE TABLE career_vacancy (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    branch_id UUID,
    title VARCHAR(200) NOT NULL,
    department VARCHAR(120),
    job_category VARCHAR(120),
    employment_type VARCHAR(50) NOT NULL,
    work_mode VARCHAR(30),
    location VARCHAR(200),
    summary VARCHAR(500),
    description TEXT NOT NULL,
    requirements TEXT,
    responsibilities TEXT,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    published_at TIMESTAMP,
    closes_at TIMESTAMP,
    archived_at TIMESTAMP,
    created_by UUID,
    updated_by UUID,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_career_vacancy_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED', 'ARCHIVED')),
    CONSTRAINT career_vacancy_organization_id_fkey
        FOREIGN KEY (organization_id) REFERENCES organizations(id),
    CONSTRAINT career_vacancy_branch_id_fkey
        FOREIGN KEY (branch_id) REFERENCES branches(id)
);

CREATE INDEX idx_career_vacancy_branch
    ON career_vacancy(branch_id);

CREATE INDEX idx_career_vacancy_category
    ON career_vacancy(job_category);

CREATE INDEX idx_career_vacancy_employment_type
    ON career_vacancy(employment_type);

CREATE INDEX idx_career_vacancy_org_status
    ON career_vacancy(organization_id, status);

CREATE INDEX idx_career_vacancy_public
    ON career_vacancy(status, published_at DESC);
