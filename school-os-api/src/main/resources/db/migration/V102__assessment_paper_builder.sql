INSERT INTO permissions (code, name, description, module)
VALUES (
    'ASSESSMENT_PAPER_TEMPLATE_MANAGE',
    'Manage Assessment Paper Templates',
    'Create and maintain organization-wide assessment paper templates.',
    'ASSESSMENTS'
)
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'ASSESSMENT_PAPER_TEMPLATE_MANAGE'
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;

ALTER TABLE assessment_sessions
    DROP CONSTRAINT chk_assessment_sessions_status,
    ADD CONSTRAINT chk_assessment_sessions_status
        CHECK (status IN ('SCHEDULED', 'POSTPONED', 'CANCELLED')),
    ADD COLUMN status_reason TEXT,
    ADD COLUMN status_changed_by UUID REFERENCES users(id) ON DELETE RESTRICT,
    ADD COLUMN status_changed_at TIMESTAMPTZ;

CREATE TABLE assessment_paper_templates (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    template_json JSONB NOT NULL CHECK (jsonb_typeof(template_json) = 'object'),
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    archived_at TIMESTAMPTZ,
    CONSTRAINT uq_assessment_paper_templates_org_id UNIQUE (organization_id, id),
    CONSTRAINT chk_assessment_paper_templates_name CHECK (length(btrim(name)) > 0)
);
CREATE UNIQUE INDEX uq_assessment_paper_templates_org_name
    ON assessment_paper_templates (organization_id, lower(name))
    WHERE archived_at IS NULL;
CREATE UNIQUE INDEX uq_assessment_paper_templates_org_default
    ON assessment_paper_templates (organization_id)
    WHERE is_default AND archived_at IS NULL;

CREATE TABLE assessment_paper_configs (
    version_id UUID PRIMARY KEY REFERENCES assessment_versions(id) ON DELETE RESTRICT,
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    template_id UUID,
    build_mode VARCHAR(20) NOT NULL
        CHECK (build_mode IN ('MANUAL', 'BLUEPRINT', 'HYBRID')),
    instructions TEXT NOT NULL DEFAULT '',
    duration_minutes INTEGER NOT NULL CHECK (duration_minutes > 0),
    total_marks NUMERIC(10, 2) NOT NULL CHECK (total_marks > 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_assessment_paper_configs_template
        FOREIGN KEY (organization_id, template_id)
        REFERENCES assessment_paper_templates (organization_id, id) ON DELETE RESTRICT
);

CREATE TABLE assessment_paper_sections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    version_id UUID NOT NULL REFERENCES assessment_versions(id) ON DELETE RESTRICT,
    subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE RESTRICT,
    class_id UUID REFERENCES classes(id) ON DELETE RESTRICT,
    title VARCHAR(160) NOT NULL,
    instructions TEXT NOT NULL DEFAULT '',
    time_guidance_minutes INTEGER CHECK (time_guidance_minutes IS NULL OR time_guidance_minutes > 0),
    section_order INTEGER NOT NULL CHECK (section_order > 0),
    required_answer_count INTEGER CHECK (required_answer_count IS NULL OR required_answer_count > 0),
    CONSTRAINT uq_assessment_paper_sections_version_id UNIQUE (version_id, id),
    CONSTRAINT uq_assessment_paper_sections_order UNIQUE (version_id, section_order),
    CONSTRAINT chk_assessment_paper_sections_title CHECK (length(btrim(title)) > 0)
);

CREATE TABLE assessment_paper_pools (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    section_id UUID NOT NULL REFERENCES assessment_paper_sections(id) ON DELETE CASCADE,
    pool_order INTEGER NOT NULL CHECK (pool_order > 0),
    label VARCHAR(160) NOT NULL,
    selection_strategy VARCHAR(20) NOT NULL CHECK (selection_strategy IN ('FIXED', 'BLUEPRINT')),
    selection_count INTEGER NOT NULL CHECK (selection_count > 0),
    criteria_json JSONB NOT NULL DEFAULT '{}'::jsonb
        CHECK (jsonb_typeof(criteria_json) = 'object'),
    shuffle_questions BOOLEAN NOT NULL DEFAULT FALSE,
    shuffle_options BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT uq_assessment_paper_pools_section_id UNIQUE (section_id, id),
    CONSTRAINT uq_assessment_paper_pools_order UNIQUE (section_id, pool_order),
    CONSTRAINT chk_assessment_paper_pools_label CHECK (length(btrim(label)) > 0),
    CONSTRAINT chk_assessment_paper_pools_strategy CHECK (
        (selection_strategy = 'FIXED' AND criteria_json = '{}'::jsonb) OR
        (selection_strategy = 'BLUEPRINT' AND criteria_json <> '{}'::jsonb)
    )
);

CREATE TABLE assessment_paper_pool_questions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pool_id UUID NOT NULL REFERENCES assessment_paper_pools(id) ON DELETE CASCADE,
    question_version_id UUID NOT NULL REFERENCES question_bank_versions(id) ON DELETE RESTRICT,
    question_order INTEGER NOT NULL CHECK (question_order > 0),
    CONSTRAINT uq_assessment_paper_pool_questions_question UNIQUE (pool_id, question_version_id),
    CONSTRAINT uq_assessment_paper_pool_questions_order UNIQUE (pool_id, question_order)
);

CREATE TABLE assessment_paper_snapshots (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    version_id UUID NOT NULL UNIQUE REFERENCES assessment_versions(id) ON DELETE RESTRICT,
    paper_json JSONB NOT NULL CHECK (jsonb_typeof(paper_json) = 'object'),
    answer_key_json JSONB NOT NULL CHECK (jsonb_typeof(answer_key_json) = 'object'),
    print_paper_json JSONB NOT NULL CHECK (jsonb_typeof(print_paper_json) = 'object'),
    print_answer_key_json JSONB NOT NULL CHECK (jsonb_typeof(print_answer_key_json) = 'object'),
    snapshot_sha256 VARCHAR(64) NOT NULL CHECK (snapshot_sha256 ~ '^[0-9a-f]{64}$'),
    published_by UUID REFERENCES users(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE assessment_paper_snapshot_questions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    snapshot_id UUID NOT NULL REFERENCES assessment_paper_snapshots(id) ON DELETE RESTRICT,
    question_version_id UUID NOT NULL REFERENCES question_bank_versions(id) ON DELETE RESTRICT,
    pool_id UUID NOT NULL REFERENCES assessment_paper_pools(id) ON DELETE RESTRICT,
    CONSTRAINT uq_assessment_paper_snapshot_questions
        UNIQUE (snapshot_id, question_version_id, pool_id)
);
CREATE INDEX idx_assessment_paper_snapshot_questions_version
    ON assessment_paper_snapshot_questions (question_version_id);

CREATE TABLE assessment_candidate_papers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    snapshot_id UUID NOT NULL REFERENCES assessment_paper_snapshots(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL UNIQUE REFERENCES assessment_candidates(id) ON DELETE RESTRICT,
    paper_json JSONB NOT NULL CHECK (jsonb_typeof(paper_json) = 'object'),
    answer_key_json JSONB NOT NULL CHECK (jsonb_typeof(answer_key_json) = 'object'),
    variant_sha256 VARCHAR(64) NOT NULL CHECK (variant_sha256 ~ '^[0-9a-f]{64}$'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_assessment_candidate_papers_snapshot
    ON assessment_candidate_papers (snapshot_id);

CREATE TABLE assessment_session_change_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID NOT NULL REFERENCES assessment_sessions(id) ON DELETE RESTRICT,
    previous_status VARCHAR(20) NOT NULL CHECK (previous_status IN ('SCHEDULED', 'POSTPONED', 'CANCELLED')),
    new_status VARCHAR(20) NOT NULL CHECK (new_status IN ('SCHEDULED', 'POSTPONED', 'CANCELLED')),
    previous_date DATE NOT NULL,
    previous_start_time TIME NOT NULL,
    previous_end_time TIME NOT NULL,
    new_date DATE NOT NULL,
    new_start_time TIME NOT NULL,
    new_end_time TIME NOT NULL,
    reason TEXT NOT NULL CHECK (length(btrim(reason)) > 0),
    changed_by UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_assessment_session_change_history_session
    ON assessment_session_change_history (session_id, created_at DESC);

CREATE FUNCTION prevent_assessment_paper_snapshot_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Published assessment paper snapshots are immutable';
END;
$$;
CREATE TRIGGER trg_assessment_paper_snapshots_immutable
    BEFORE UPDATE OR DELETE ON assessment_paper_snapshots
    FOR EACH ROW EXECUTE FUNCTION prevent_assessment_paper_snapshot_mutation();
CREATE TRIGGER trg_assessment_paper_snapshot_questions_immutable
    BEFORE UPDATE OR DELETE ON assessment_paper_snapshot_questions
    FOR EACH ROW EXECUTE FUNCTION prevent_assessment_paper_snapshot_mutation();
CREATE TRIGGER trg_assessment_candidate_papers_immutable
    BEFORE UPDATE OR DELETE ON assessment_candidate_papers
    FOR EACH ROW EXECUTE FUNCTION prevent_assessment_paper_snapshot_mutation();

CREATE FUNCTION prevent_assessment_session_history_mutation() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Assessment session change history is append-only';
END;
$$;
CREATE TRIGGER trg_assessment_session_change_history_immutable
    BEFORE UPDATE OR DELETE ON assessment_session_change_history
    FOR EACH ROW EXECUTE FUNCTION prevent_assessment_session_history_mutation();
