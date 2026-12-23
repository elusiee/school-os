-- Versioned, organization-owned curriculum schemes and section-level teaching progress.
-- Existing Question Bank topics and question associations are intentionally untouched.

INSERT INTO permissions (code, name, description, module)
VALUES
    ('SCHEME_OF_WORK_VIEW', 'View Scheme of Work', 'View curriculum schemes within an assigned teaching or management scope.', 'ACADEMICS'),
    ('SCHEME_OF_WORK_MANAGE', 'Manage Scheme of Work', 'Create and edit draft curriculum schemes.', 'ACADEMICS'),
    ('SCHEME_OF_WORK_PUBLISH', 'Publish Scheme of Work', 'Publish and revise curriculum schemes for teachers and parents.', 'ACADEMICS'),
    ('CURRICULUM_PROGRESS_VIEW', 'View Curriculum Progress', 'View teaching progress within an authorized section or organization scope.', 'ACADEMICS'),
    ('CURRICULUM_PROGRESS_UPDATE', 'Update Curriculum Progress', 'Record teaching progress for assigned class sections and subjects.', 'ACADEMICS'),
    ('CURRICULUM_PROGRESS_HISTORY_VIEW', 'View Curriculum Progress History', 'View curriculum progress history within an authorized teaching scope.', 'ACADEMICS')
ON CONFLICT (code) DO NOTHING;

-- Teachers receive only read/update/history capabilities. Services additionally require the
-- exact active section-subject teacher allocation for every read and update.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'SCHEME_OF_WORK_VIEW',
    'CURRICULUM_PROGRESS_UPDATE',
    'CURRICULUM_PROGRESS_HISTORY_VIEW'
)
WHERE r.is_system_role = TRUE
  AND r.name IN ('TEACHER', 'CLASS_TEACHER')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- Owner and administrator can manage and publish; Principal gets management visibility only.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'SCHEME_OF_WORK_VIEW',
    'SCHEME_OF_WORK_MANAGE',
    'SCHEME_OF_WORK_PUBLISH',
    'CURRICULUM_PROGRESS_VIEW',
    'CURRICULUM_PROGRESS_UPDATE',
    'CURRICULUM_PROGRESS_HISTORY_VIEW'
)
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR')
ON CONFLICT (role_id, permission_id) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'SCHEME_OF_WORK_VIEW',
    'CURRICULUM_PROGRESS_VIEW',
    'CURRICULUM_PROGRESS_HISTORY_VIEW'
)
WHERE r.is_system_role = TRUE
  AND r.name = 'PRINCIPAL'
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- Composite keys support tenant-safe foreign keys in the new tables.
ALTER TABLE academic_sessions
    ADD CONSTRAINT uq_academic_sessions_org_id UNIQUE (organization_id, id);
ALTER TABLE terms
    ADD CONSTRAINT uq_terms_id_session UNIQUE (id, academic_session_id);
ALTER TABLE classes
    ADD CONSTRAINT uq_classes_org_id UNIQUE (organization_id, id);
ALTER TABLE subjects
    ADD CONSTRAINT uq_subjects_org_id UNIQUE (organization_id, id);
ALTER TABLE class_sections
    ADD CONSTRAINT uq_class_sections_scope_context
        UNIQUE (organization_id, id, academic_session_id, class_id);

CREATE TABLE curriculum_schemes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    academic_session_id UUID NOT NULL,
    term_id UUID NOT NULL,
    class_id UUID NOT NULL,
    subject_id UUID NOT NULL,
    created_by UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    updated_by UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    archived_at TIMESTAMPTZ,
    CONSTRAINT uq_curriculum_schemes_org_id UNIQUE (organization_id, id),
    CONSTRAINT uq_curriculum_schemes_context
        UNIQUE (organization_id, id, academic_session_id, term_id, class_id, subject_id),
    CONSTRAINT fk_curriculum_schemes_session
        FOREIGN KEY (organization_id, academic_session_id)
        REFERENCES academic_sessions (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_curriculum_schemes_term
        FOREIGN KEY (term_id, academic_session_id)
        REFERENCES terms (id, academic_session_id) ON DELETE RESTRICT,
    CONSTRAINT fk_curriculum_schemes_class
        FOREIGN KEY (organization_id, class_id)
        REFERENCES classes (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_curriculum_schemes_subject
        FOREIGN KEY (organization_id, subject_id)
        REFERENCES subjects (organization_id, id) ON DELETE RESTRICT
);
CREATE UNIQUE INDEX uq_curriculum_schemes_one_context
    ON curriculum_schemes (organization_id, academic_session_id, term_id, class_id, subject_id)
    WHERE archived_at IS NULL;
CREATE INDEX idx_curriculum_schemes_filter
    ON curriculum_schemes (organization_id, academic_session_id, term_id, class_id, subject_id)
    WHERE archived_at IS NULL;

CREATE TABLE curriculum_scheme_revisions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    scheme_id UUID NOT NULL,
    academic_session_id UUID NOT NULL,
    term_id UUID NOT NULL,
    class_id UUID NOT NULL,
    subject_id UUID NOT NULL,
    revision_number INTEGER NOT NULL CHECK (revision_number > 0),
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'SUPERSEDED')),
    created_by UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    published_by UUID REFERENCES users (id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMPTZ,
    lock_version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_curriculum_scheme_revisions_org_id UNIQUE (organization_id, id),
    CONSTRAINT uq_curriculum_scheme_revisions_context
        UNIQUE (organization_id, id, academic_session_id, term_id, class_id, subject_id),
    CONSTRAINT uq_curriculum_scheme_revisions_revision UNIQUE (scheme_id, revision_number),
    CONSTRAINT fk_curriculum_scheme_revisions_scheme
        FOREIGN KEY (organization_id, scheme_id, academic_session_id, term_id, class_id, subject_id)
        REFERENCES curriculum_schemes
            (organization_id, id, academic_session_id, term_id, class_id, subject_id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_curriculum_scheme_revision_publication
        CHECK ((status = 'DRAFT' AND published_by IS NULL AND published_at IS NULL)
            OR (status <> 'DRAFT' AND published_by IS NOT NULL AND published_at IS NOT NULL))
);
CREATE UNIQUE INDEX uq_curriculum_scheme_one_draft
    ON curriculum_scheme_revisions (scheme_id) WHERE status = 'DRAFT';
CREATE UNIQUE INDEX uq_curriculum_scheme_one_published
    ON curriculum_scheme_revisions (scheme_id) WHERE status = 'PUBLISHED';
CREATE INDEX idx_curriculum_scheme_revisions_org_status
    ON curriculum_scheme_revisions (organization_id, status, created_at DESC);

CREATE TABLE curriculum_scheme_weeks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    revision_id UUID NOT NULL,
    week_order INTEGER NOT NULL CHECK (week_order > 0),
    label VARCHAR(100) NOT NULL CHECK (length(btrim(label)) > 0),
    description TEXT,
    CONSTRAINT uq_curriculum_scheme_weeks_org_id UNIQUE (organization_id, id),
    CONSTRAINT uq_curriculum_scheme_weeks_revision_id UNIQUE (organization_id, revision_id, id),
    CONSTRAINT uq_curriculum_scheme_weeks_order UNIQUE (revision_id, week_order),
    CONSTRAINT fk_curriculum_scheme_weeks_revision
        FOREIGN KEY (organization_id, revision_id)
        REFERENCES curriculum_scheme_revisions (organization_id, id) ON DELETE RESTRICT
);
CREATE INDEX idx_curriculum_scheme_weeks_revision
    ON curriculum_scheme_weeks (organization_id, revision_id, week_order);

CREATE TABLE curriculum_scheme_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    revision_id UUID NOT NULL,
    week_id UUID NOT NULL,
    parent_item_id UUID,
    item_type VARCHAR(12) NOT NULL CHECK (item_type IN ('TOPIC', 'SUBTOPIC')),
    item_order INTEGER NOT NULL CHECK (item_order > 0),
    title VARCHAR(240) NOT NULL CHECK (length(btrim(title)) > 0),
    description TEXT,
    teaching_notes TEXT,
    CONSTRAINT uq_curriculum_scheme_items_org_id UNIQUE (organization_id, id),
    CONSTRAINT uq_curriculum_scheme_items_revision_id UNIQUE (organization_id, revision_id, id),
    CONSTRAINT uq_curriculum_scheme_items_week_id UNIQUE (organization_id, revision_id, week_id, id),
    CONSTRAINT fk_curriculum_scheme_items_week
        FOREIGN KEY (organization_id, revision_id, week_id)
        REFERENCES curriculum_scheme_weeks (organization_id, revision_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_curriculum_scheme_items_parent
        FOREIGN KEY (organization_id, revision_id, week_id, parent_item_id)
        REFERENCES curriculum_scheme_items (organization_id, revision_id, week_id, id) ON DELETE RESTRICT,
    CONSTRAINT chk_curriculum_scheme_items_parent_type
        CHECK ((item_type = 'TOPIC' AND parent_item_id IS NULL)
            OR (item_type = 'SUBTOPIC' AND parent_item_id IS NOT NULL))
);
CREATE UNIQUE INDEX uq_curriculum_scheme_topics_order
    ON curriculum_scheme_items (week_id, item_order) WHERE parent_item_id IS NULL;
CREATE UNIQUE INDEX uq_curriculum_scheme_subtopics_order
    ON curriculum_scheme_items (parent_item_id, item_order) WHERE parent_item_id IS NOT NULL;
CREATE INDEX idx_curriculum_scheme_items_revision
    ON curriculum_scheme_items (organization_id, revision_id, week_id, parent_item_id, item_order);

CREATE TABLE curriculum_progress (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    revision_id UUID NOT NULL,
    academic_session_id UUID NOT NULL,
    term_id UUID NOT NULL,
    class_id UUID NOT NULL,
    subject_id UUID NOT NULL,
    section_id UUID NOT NULL,
    item_id UUID NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'NOT_STARTED'
        CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'PENDING', 'COMPLETED')),
    note VARCHAR(1000),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    updated_by UUID REFERENCES users (id) ON DELETE RESTRICT,
    updated_at TIMESTAMPTZ,
    CONSTRAINT uq_curriculum_progress_org_id UNIQUE (organization_id, id),
    CONSTRAINT uq_curriculum_progress_current UNIQUE (organization_id, section_id, item_id),
    CONSTRAINT fk_curriculum_progress_revision
        FOREIGN KEY (organization_id, revision_id, academic_session_id, term_id, class_id, subject_id)
        REFERENCES curriculum_scheme_revisions
            (organization_id, id, academic_session_id, term_id, class_id, subject_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_curriculum_progress_section
        FOREIGN KEY (organization_id, section_id, academic_session_id, class_id)
        REFERENCES class_sections (organization_id, id, academic_session_id, class_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_curriculum_progress_section_subject
        FOREIGN KEY (section_id, subject_id)
        REFERENCES class_section_subjects (class_section_id, subject_id) ON DELETE RESTRICT,
    CONSTRAINT fk_curriculum_progress_item
        FOREIGN KEY (organization_id, revision_id, item_id)
        REFERENCES curriculum_scheme_items (organization_id, revision_id, id) ON DELETE RESTRICT
);
CREATE INDEX idx_curriculum_progress_section_revision
    ON curriculum_progress (organization_id, section_id, revision_id, status);
CREATE INDEX idx_curriculum_progress_revision_status
    ON curriculum_progress (organization_id, revision_id, status, updated_at DESC);

CREATE TABLE curriculum_progress_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    section_id UUID NOT NULL,
    item_id UUID NOT NULL,
    previous_status VARCHAR(16) NOT NULL
        CHECK (previous_status IN ('NOT_STARTED', 'IN_PROGRESS', 'PENDING', 'COMPLETED')),
    new_status VARCHAR(16) NOT NULL
        CHECK (new_status IN ('NOT_STARTED', 'IN_PROGRESS', 'PENDING', 'COMPLETED')),
    note VARCHAR(1000),
    changed_by UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_curriculum_progress_history_current
        FOREIGN KEY (organization_id, section_id, item_id)
        REFERENCES curriculum_progress (organization_id, section_id, item_id) ON DELETE RESTRICT
);
CREATE INDEX idx_curriculum_progress_history_lookup
    ON curriculum_progress_history (organization_id, section_id, item_id, created_at DESC);

CREATE FUNCTION prevent_curriculum_history_mutation()
RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Curriculum progress history is append-only: %', TG_TABLE_NAME
        USING ERRCODE = '55000';
END;
$$;
CREATE TRIGGER trg_curriculum_progress_history_append_only
    BEFORE UPDATE OR DELETE ON curriculum_progress_history
    FOR EACH ROW EXECUTE FUNCTION prevent_curriculum_history_mutation();

CREATE FUNCTION prevent_published_curriculum_content_mutation()
RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    revision_status VARCHAR(16);
BEGIN
    SELECT status INTO revision_status
    FROM curriculum_scheme_revisions
    WHERE id = OLD.revision_id;
    IF revision_status IS DISTINCT FROM 'DRAFT' THEN
        RAISE EXCEPTION 'Published curriculum revision content is immutable: %', TG_TABLE_NAME
            USING ERRCODE = '55000';
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    IF NEW.revision_id IS DISTINCT FROM OLD.revision_id THEN
        SELECT status INTO revision_status
        FROM curriculum_scheme_revisions
        WHERE id = NEW.revision_id;
        IF revision_status IS DISTINCT FROM 'DRAFT' THEN
            RAISE EXCEPTION 'Published curriculum revision content is immutable: %', TG_TABLE_NAME
                USING ERRCODE = '55000';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_curriculum_scheme_weeks_revision_immutable
    BEFORE UPDATE OR DELETE ON curriculum_scheme_weeks
    FOR EACH ROW EXECUTE FUNCTION prevent_published_curriculum_content_mutation();
CREATE TRIGGER trg_curriculum_scheme_items_revision_immutable
    BEFORE UPDATE OR DELETE ON curriculum_scheme_items
    FOR EACH ROW EXECUTE FUNCTION prevent_published_curriculum_content_mutation();

CREATE FUNCTION protect_curriculum_revision_history()
RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF OLD.status <> 'DRAFT' THEN
            RAISE EXCEPTION 'Published curriculum revisions cannot be deleted'
                USING ERRCODE = '55000';
        END IF;
        RETURN OLD;
    END IF;

    IF OLD.status <> 'DRAFT'
       AND NOT (
           OLD.status = 'PUBLISHED'
           AND NEW.status = 'SUPERSEDED'
           AND (to_jsonb(NEW) - 'status') = (to_jsonb(OLD) - 'status')
       ) THEN
        RAISE EXCEPTION 'Published curriculum revisions are immutable'
            USING ERRCODE = '55000';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER trg_curriculum_scheme_revision_history_protection
    BEFORE UPDATE OR DELETE ON curriculum_scheme_revisions
    FOR EACH ROW EXECUTE FUNCTION protect_curriculum_revision_history();
