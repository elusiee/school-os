-- Stage 3C: school-side application management foundation (additive)
CREATE TABLE career_application_status_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL REFERENCES career_application(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    from_status VARCHAR(40),
    to_status VARCHAR(40) NOT NULL,
    changed_by UUID NULL,
    note VARCHAR(1000),
    changed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_career_application_status_history_app ON career_application_status_history(application_id, changed_at DESC);

CREATE TABLE career_application_note (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL REFERENCES career_application(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    author_id UUID NULL,
    note TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_career_application_note_app ON career_application_note(application_id, created_at DESC);

CREATE TABLE career_application_review (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    application_id UUID NOT NULL REFERENCES career_application(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    reviewer_id UUID NULL,
    recommendation VARCHAR(40),
    feedback TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_career_application_review_app ON career_application_review(application_id, created_at DESC);

-- Recruitment permissions (no automatic role grants)
INSERT INTO permissions (code, name, description, module) VALUES
('CAREER_VACANCY_VIEW', 'View Career Vacancies', 'View recruitment vacancies', 'CAREERS'),
('CAREER_VACANCY_MANAGE', 'Manage Career Vacancies', 'Create, edit, publish, close and archive recruitment vacancies', 'CAREERS'),
('CAREER_APPLICATION_VIEW', 'View Career Applications', 'View candidate applications', 'CAREERS'),
('CAREER_APPLICATION_MANAGE', 'Manage Career Applications', 'Review applications, update status, and add internal notes/reviews', 'CAREERS')
ON CONFLICT (code) DO NOTHING;
