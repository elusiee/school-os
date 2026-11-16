-- V22: per-school uniqueness and missing tenant indexes.
-- Run the pre-check query first; this migration fails if a school already
-- has two rows with the same name/code.

-- Two schools may both have "JSS 1" or subject code "MTH"; one school may not.
-- (These unique constraints also serve as the organization_id lookup index.)
ALTER TABLE academic_sessions
    ADD CONSTRAINT uq_academic_sessions_org_name UNIQUE (organization_id, name);

ALTER TABLE classes
    ADD CONSTRAINT uq_classes_org_name UNIQUE (organization_id, name);

ALTER TABLE subjects
    ADD CONSTRAINT uq_subjects_org_code UNIQUE (organization_id, code);

-- Tables that had no index on their tenant / parent key.
CREATE INDEX idx_grade_scales_org ON grade_scales (organization_id);
CREATE INDEX idx_terms_session ON terms (academic_session_id);
