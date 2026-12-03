BEGIN;

-- Report Card Designer: school-scoped templates, versions, assignments, configurable
-- assessment traits/scales, custom sections and their student/term values.
-- This migration is additive only: existing results, remarks and published snapshots are untouched.

INSERT INTO permissions (code, name, description, module) VALUES
    ('REPORT_CARD_TEMPLATE_VIEW', 'View report-card templates', 'View report-card templates and their settings', 'RESULTS'),
    ('REPORT_CARD_TEMPLATE_CREATE', 'Create report-card templates', 'Create and duplicate report-card templates', 'RESULTS'),
    ('REPORT_CARD_TEMPLATE_UPDATE', 'Edit report-card templates', 'Edit report-card template configuration and versions', 'RESULTS'),
    ('REPORT_CARD_TEMPLATE_ACTIVATE', 'Activate report-card templates', 'Publish and activate report-card templates', 'RESULTS'),
    ('REPORT_CARD_TEMPLATE_ASSIGN', 'Assign report-card templates', 'Assign templates to classes and levels', 'RESULTS'),
    ('REPORT_CARD_ASSESSMENT_MANAGE', 'Manage report-card assessments', 'Manage traits, categories and rating scales', 'RESULTS'),
    ('REPORT_CARD_CUSTOM_DATA_ENTRY', 'Enter custom report information', 'Enter student-specific custom report information', 'RESULTS')
ON CONFLICT (code) DO NOTHING;

-- Grant the minimum useful set following the existing role presets.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code = ANY (ARRAY[
    'REPORT_CARD_TEMPLATE_VIEW','REPORT_CARD_TEMPLATE_CREATE','REPORT_CARD_TEMPLATE_UPDATE',
    'REPORT_CARD_TEMPLATE_ACTIVATE','REPORT_CARD_TEMPLATE_ASSIGN','REPORT_CARD_ASSESSMENT_MANAGE',
    'REPORT_CARD_CUSTOM_DATA_ENTRY'
]) WHERE r.name = 'SCHOOL_OWNER' ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code = ANY (ARRAY[
    'REPORT_CARD_TEMPLATE_VIEW','REPORT_CARD_TEMPLATE_CREATE','REPORT_CARD_TEMPLATE_UPDATE',
    'REPORT_CARD_TEMPLATE_ACTIVATE','REPORT_CARD_TEMPLATE_ASSIGN','REPORT_CARD_ASSESSMENT_MANAGE'
]) WHERE r.name = 'SCHOOL_ADMINISTRATOR' ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code = ANY (ARRAY[
    'REPORT_CARD_TEMPLATE_VIEW','REPORT_CARD_ASSESSMENT_MANAGE','REPORT_CARD_CUSTOM_DATA_ENTRY'
]) WHERE r.name IN ('PRINCIPAL', 'VICE_PRINCIPAL') ON CONFLICT DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r JOIN permissions p ON p.code = ANY (ARRAY[
    'REPORT_CARD_TEMPLATE_VIEW','REPORT_CARD_CUSTOM_DATA_ENTRY'
]) WHERE r.name IN ('TEACHER', 'CLASS_TEACHER') ON CONFLICT DO NOTHING;

CREATE TABLE rc_templates (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    built_in_key VARCHAR(60) NULL,
    base_key VARCHAR(60) NULL,
    active BOOLEAN NOT NULL DEFAULT FALSE,
    draft_version_number INT NOT NULL DEFAULT 0,
    active_version_number INT NOT NULL DEFAULT 0,
    created_by UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    updated_by UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_rc_template_org_name UNIQUE (organization_id, name),
    CONSTRAINT uq_rc_template_builtin UNIQUE (organization_id, built_in_key)
);

CREATE TABLE rc_template_versions (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    template_id UUID NOT NULL REFERENCES rc_templates(id) ON DELETE CASCADE,
    version_number INT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    config JSONB NOT NULL,
    published_at TIMESTAMPTZ NULL,
    published_by UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_rc_template_version UNIQUE (template_id, version_number),
    CONSTRAINT chk_rc_template_version_status CHECK (status IN ('DRAFT','PUBLISHED','ARCHIVED'))
);
CREATE INDEX idx_rc_version_template ON rc_template_versions(template_id, version_number DESC);

CREATE TABLE rc_template_assignments (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id UUID NULL,
    scope_type VARCHAR(20) NOT NULL,
    class_id UUID NULL REFERENCES classes(id) ON DELETE CASCADE,
    class_section_id UUID NULL REFERENCES class_sections(id) ON DELETE CASCADE,
    template_id UUID NOT NULL REFERENCES rc_templates(id) ON DELETE CASCADE,
    priority INT NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_rc_assignment_scope CHECK (scope_type IN ('SCHOOL','BRANCH','CLASS','CLASS_SECTION')),
    CONSTRAINT chk_rc_assignment_target CHECK (
        (scope_type = 'SCHOOL') OR
        (scope_type = 'BRANCH' AND branch_id IS NOT NULL) OR
        (scope_type = 'CLASS' AND class_id IS NOT NULL) OR
        (scope_type = 'CLASS_SECTION' AND class_section_id IS NOT NULL)
    )
);
CREATE UNIQUE INDEX uq_rc_assignment_school ON rc_template_assignments(organization_id) WHERE scope_type = 'SCHOOL' AND active;
CREATE UNIQUE INDEX uq_rc_assignment_branch ON rc_template_assignments(organization_id, branch_id) WHERE scope_type = 'BRANCH' AND active;
CREATE UNIQUE INDEX uq_rc_assignment_class ON rc_template_assignments(organization_id, class_id) WHERE scope_type = 'CLASS' AND active;
CREATE UNIQUE INDEX uq_rc_assignment_section ON rc_template_assignments(organization_id, class_section_id) WHERE scope_type = 'CLASS_SECTION' AND active;

CREATE TABLE rc_trait_categories (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    kind VARCHAR(20) NOT NULL,
    description VARCHAR(300),
    sequence INT NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_rc_category_kind CHECK (kind IN ('AFFECTIVE','PSYCHOMOTOR','CUSTOM')),
    CONSTRAINT uq_rc_category_name UNIQUE (organization_id, name)
);

CREATE TABLE rc_traits (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    category_id UUID NOT NULL REFERENCES rc_trait_categories(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    sequence INT NOT NULL DEFAULT 0,
    applicable_levels JSONB NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_rc_trait_name UNIQUE (category_id, name)
);
CREATE INDEX idx_rc_traits_category ON rc_traits(category_id, sequence);

CREATE TABLE rc_rating_scales (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(300),
    kind VARCHAR(20) NOT NULL DEFAULT 'DESCRIPTIVE',
    version_number INT NOT NULL DEFAULT 1,
    values JSONB NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_rc_scale_kind CHECK (kind IN ('NUMERIC','LETTER','DESCRIPTIVE')),
    CONSTRAINT uq_rc_scale_name_version UNIQUE (organization_id, name, version_number)
);

CREATE TABLE rc_trait_scores (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE CASCADE,
    term_id UUID NOT NULL REFERENCES terms(id) ON DELETE CASCADE,
    trait_id UUID NOT NULL REFERENCES rc_traits(id) ON DELETE CASCADE,
    scale_id UUID NOT NULL REFERENCES rc_rating_scales(id) ON DELETE RESTRICT,
    rating_value VARCHAR(40) NOT NULL,
    remark VARCHAR(500),
    recorded_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_rc_trait_score UNIQUE (student_profile_id, term_id, trait_id)
);
CREATE INDEX idx_rc_trait_scores_student_term ON rc_trait_scores(student_profile_id, term_id);

CREATE TABLE rc_custom_sections (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    heading VARCHAR(160),
    description VARCHAR(500),
    scope_type VARCHAR(20) NOT NULL,
    fields JSONB NOT NULL,
    sequence INT NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_rc_custom_scope CHECK (scope_type IN ('STATIC','TERM','STUDENT')),
    CONSTRAINT uq_rc_custom_section_name UNIQUE (organization_id, name)
);

CREATE TABLE rc_custom_values (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    section_id UUID NOT NULL REFERENCES rc_custom_sections(id) ON DELETE CASCADE,
    scope_type VARCHAR(20) NOT NULL,
    template_version_id UUID NULL REFERENCES rc_template_versions(id) ON DELETE CASCADE,
    term_id UUID NULL REFERENCES terms(id) ON DELETE CASCADE,
    student_profile_id UUID NULL REFERENCES student_profiles(id) ON DELETE CASCADE,
    values JSONB NOT NULL,
    updated_by UUID NULL REFERENCES users(id) ON DELETE SET NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_rc_custom_value_scope CHECK (scope_type IN ('STATIC','TERM','STUDENT')),
    CONSTRAINT chk_rc_custom_value_target CHECK (
        (scope_type = 'STATIC' AND template_version_id IS NOT NULL) OR
        (scope_type = 'TERM' AND term_id IS NOT NULL) OR
        (scope_type = 'STUDENT' AND student_profile_id IS NOT NULL AND term_id IS NOT NULL)
    )
);
CREATE INDEX idx_rc_custom_values_student_term ON rc_custom_values(student_profile_id, term_id);
CREATE INDEX idx_rc_custom_values_term ON rc_custom_values(section_id, term_id);

-- Historical integrity: record the exact template version/config used when a result is published.
ALTER TABLE term_results
    ADD COLUMN template_version_id UUID NULL REFERENCES rc_template_versions(id) ON DELETE RESTRICT,
    ADD COLUMN template_snapshot JSONB NULL;

COMMIT;
