-- Question Bank foundation, immutable versions and governed sharing.

INSERT INTO permissions (code, name, description, module)
VALUES
    ('QUESTION_BANK_VIEW', 'View Question Bank', 'View questions permitted by school, branch and resource scope.', 'ASSESSMENTS'),
    ('QUESTION_BANK_CREATE', 'Create Questions', 'Create questions within an authorized teaching scope.', 'ASSESSMENTS'),
    ('QUESTION_BANK_UPDATE', 'Update Questions', 'Create new versions of questions the user is authorized to manage.', 'ASSESSMENTS'),
    ('QUESTION_BANK_SHARE', 'Submit Questions for Sharing', 'Submit owned questions for branch or school sharing.', 'ASSESSMENTS'),
    ('QUESTION_BANK_REVIEW', 'Review Question Submissions', 'View and review submitted question versions.', 'ASSESSMENTS'),
    ('QUESTION_BANK_APPROVE', 'Approve Questions', 'Approve submitted question versions for sharing.', 'ASSESSMENTS'),
    ('QUESTION_BANK_REJECT', 'Reject Questions', 'Reject submitted question versions with a reason.', 'ASSESSMENTS'),
    ('QUESTION_BANK_PUBLISH_SHARED', 'Publish Shared Questions', 'Create and publish shared questions directly.', 'ASSESSMENTS'),
    ('QUESTION_BANK_ARCHIVE', 'Archive Questions', 'Archive owned or authorized shared questions without deleting history.', 'ASSESSMENTS'),
    ('QUESTION_BANK_RESTORE', 'Restore Questions', 'Restore archived questions.', 'ASSESSMENTS'),
    ('QUESTION_BANK_IMPORT', 'Import Questions', 'Preview and import questions from CSV or Excel.', 'ASSESSMENTS'),
    ('QUESTION_BANK_TOPIC_MANAGE', 'Manage Question Topics', 'Create and archive school curriculum and custom topics.', 'ASSESSMENTS'),
    ('QUESTION_BANK_DIFFICULTY_MANAGE', 'Manage Question Difficulty Labels', 'Create and archive school-defined difficulty labels.', 'ASSESSMENTS'),
    ('QUESTION_BANK_ANSWER_KEY_VIEW', 'View Question Answer Keys', 'View answer keys and marking schemes for authorized questions.', 'ASSESSMENTS'),
    ('QUESTION_BANK_NEGATIVE_MARKING_CONFIGURE', 'Configure Negative Marking', 'Configure negative marking rules for questions.', 'ASSESSMENTS'),
    ('QUESTION_BANK_REASSIGN', 'Reassign Question Ownership', 'Reassign question management while preserving authorship and history.', 'ASSESSMENTS')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'QUESTION_BANK_VIEW', 'QUESTION_BANK_CREATE', 'QUESTION_BANK_UPDATE',
    'QUESTION_BANK_SHARE', 'QUESTION_BANK_IMPORT', 'QUESTION_BANK_ANSWER_KEY_VIEW'
)
WHERE r.is_system_role = TRUE
  AND r.name IN ('TEACHER', 'CLASS_TEACHER')
ON CONFLICT (role_id, permission_id) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code LIKE 'QUESTION_BANK_%'
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;

ALTER TABLE assets DROP CONSTRAINT chk_assets_category;
ALTER TABLE assets ADD CONSTRAINT chk_assets_category
    CHECK (category IN ('LOGO', 'DOCUMENT', 'IMPORT_FILE', 'IMAGE', 'OTHER', 'QUESTION_MEDIA'));

CREATE TABLE question_bank_questions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    owner_user_id UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    created_by UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    share_scope VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    branch_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    archived_at TIMESTAMPTZ,
    CONSTRAINT uq_question_bank_questions_org_id UNIQUE (organization_id, id),
    CONSTRAINT fk_question_bank_questions_branch
        FOREIGN KEY (organization_id, branch_id) REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT chk_question_bank_questions_scope CHECK (
        (share_scope = 'PRIVATE') OR
        (share_scope = 'BRANCH' AND branch_id IS NOT NULL) OR
        (share_scope = 'ORGANIZATION' AND branch_id IS NULL)
    )
);

CREATE TABLE question_bank_versions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    question_id UUID NOT NULL,
    version_number INTEGER NOT NULL CHECK (version_number > 0),
    previous_version_id UUID REFERENCES question_bank_versions (id) ON DELETE RESTRICT,
    question_type VARCHAR(30) NOT NULL CHECK (question_type IN (
        'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'TRUE_FALSE', 'SHORT_ANSWER',
        'ESSAY', 'FILL_IN_THE_BLANK', 'MATCHING', 'ORDERING', 'NUMERICAL'
    )),
    subject_id UUID NOT NULL REFERENCES subjects (id) ON DELETE RESTRICT,
    class_id UUID REFERENCES classes (id) ON DELETE RESTRICT,
    max_marks NUMERIC(8, 2) NOT NULL CHECK (max_marks > 0),
    difficulty VARCHAR(80),
    prompt_json JSONB NOT NULL CHECK (jsonb_typeof(prompt_json) = 'object'),
    options_json JSONB NOT NULL DEFAULT '[]'::jsonb
        CHECK (jsonb_typeof(options_json) IN ('array', 'object')),
    answer_key_json JSONB CHECK (answer_key_json IS NULL OR jsonb_typeof(answer_key_json) = 'object'),
    marking_rules_json JSONB NOT NULL DEFAULT '{}'::jsonb CHECK (jsonb_typeof(marking_rules_json) = 'object'),
    tags_json JSONB NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(tags_json) = 'array'),
    tags_text TEXT NOT NULL DEFAULT '',
    prompt_text TEXT NOT NULL,
    prompt_hash VARCHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED')),
    requested_share_scope VARCHAR(20) NOT NULL DEFAULT 'PRIVATE'
        CHECK (requested_share_scope IN ('PRIVATE', 'BRANCH', 'ORGANIZATION')),
    requested_branch_id UUID,
    created_by UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    submitted_by UUID REFERENCES users (id) ON DELETE RESTRICT,
    submitted_at TIMESTAMPTZ,
    reviewed_by UUID REFERENCES users (id) ON DELETE RESTRICT,
    reviewed_at TIMESTAMPTZ,
    review_note VARCHAR(2000),
    CONSTRAINT uq_question_bank_versions_question_version UNIQUE (question_id, version_number),
    CONSTRAINT uq_question_bank_versions_org_id UNIQUE (organization_id, id),
    CONSTRAINT fk_question_bank_versions_question
        FOREIGN KEY (organization_id, question_id)
        REFERENCES question_bank_questions (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_question_bank_versions_requested_branch
        FOREIGN KEY (organization_id, requested_branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT chk_question_bank_versions_requested_scope CHECK (
        (requested_share_scope = 'PRIVATE' AND requested_branch_id IS NULL) OR
        (requested_share_scope = 'BRANCH' AND requested_branch_id IS NOT NULL) OR
        (requested_share_scope = 'ORGANIZATION' AND requested_branch_id IS NULL)
    ),
    CONSTRAINT chk_question_bank_versions_review_state CHECK (
        (status IN ('DRAFT', 'SUBMITTED') AND reviewed_by IS NULL AND reviewed_at IS NULL) OR
        (status IN ('APPROVED', 'REJECTED') AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL)
    ),
    CONSTRAINT chk_question_bank_versions_submission_state CHECK (
        (submitted_by IS NULL) = (submitted_at IS NULL)
        AND (status <> 'SUBMITTED' OR submitted_by IS NOT NULL)
    )
);

CREATE INDEX idx_question_bank_questions_org_created
    ON question_bank_questions (organization_id, created_at DESC, id);
CREATE INDEX idx_question_bank_questions_org_owner
    ON question_bank_questions (organization_id, owner_user_id, updated_at DESC);
CREATE INDEX idx_question_bank_questions_org_branch
    ON question_bank_questions (organization_id, branch_id, share_scope)
    WHERE archived_at IS NULL;
CREATE INDEX idx_question_bank_versions_org_status
    ON question_bank_versions (organization_id, status, created_at DESC);
CREATE INDEX idx_question_bank_versions_question_version
    ON question_bank_versions (question_id, version_number DESC);
CREATE INDEX idx_question_bank_versions_prompt_hash
    ON question_bank_versions (organization_id, prompt_hash);

CREATE TABLE question_bank_topics (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    branch_id UUID,
    subject_id UUID REFERENCES subjects (id) ON DELETE RESTRICT,
    name VARCHAR(160) NOT NULL,
    topic_kind VARCHAR(20) NOT NULL CHECK (topic_kind IN ('CURRICULUM', 'CUSTOM')),
    created_by UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    archived_at TIMESTAMPTZ,
    CONSTRAINT uq_question_bank_topics_org_id UNIQUE (organization_id, id),
    CONSTRAINT fk_question_bank_topics_branch
        FOREIGN KEY (organization_id, branch_id) REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT chk_question_bank_topics_name CHECK (length(btrim(name)) > 0)
);
CREATE UNIQUE INDEX uq_question_bank_topics_scope_name
    ON question_bank_topics (organization_id, COALESCE(branch_id, '00000000-0000-0000-0000-000000000000'::uuid),
                             COALESCE(subject_id, '00000000-0000-0000-0000-000000000000'::uuid), lower(name))
    WHERE archived_at IS NULL;
CREATE INDEX idx_question_bank_topics_org_subject
    ON question_bank_topics (organization_id, subject_id, lower(name))
    WHERE archived_at IS NULL;

CREATE TABLE question_bank_difficulties (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    label VARCHAR(80) NOT NULL,
    created_by UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    archived_at TIMESTAMPTZ,
    CONSTRAINT uq_question_bank_difficulties_org_id UNIQUE (organization_id, id),
    CONSTRAINT chk_question_bank_difficulties_label CHECK (length(btrim(label)) > 0)
);
CREATE UNIQUE INDEX uq_question_bank_difficulties_org_label
    ON question_bank_difficulties (organization_id, lower(label))
    WHERE archived_at IS NULL;

CREATE TABLE question_bank_version_topics (
    organization_id UUID NOT NULL,
    version_id UUID NOT NULL,
    topic_id UUID NOT NULL,
    PRIMARY KEY (version_id, topic_id),
    CONSTRAINT fk_question_bank_version_topics_version
        FOREIGN KEY (organization_id, version_id)
        REFERENCES question_bank_versions (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_question_bank_version_topics_topic
        FOREIGN KEY (organization_id, topic_id)
        REFERENCES question_bank_topics (organization_id, id) ON DELETE RESTRICT
);
CREATE INDEX idx_question_bank_version_topics_topic ON question_bank_version_topics (organization_id, topic_id);

CREATE TABLE question_bank_version_media (
    organization_id UUID NOT NULL,
    version_id UUID NOT NULL,
    asset_id UUID NOT NULL,
    media_role VARCHAR(20) NOT NULL CHECK (media_role IN ('INLINE', 'ATTACHMENT', 'AUDIO', 'VIDEO')),
    sort_order INTEGER NOT NULL DEFAULT 0 CHECK (sort_order >= 0),
    PRIMARY KEY (version_id, asset_id),
    CONSTRAINT fk_question_bank_version_media_version
        FOREIGN KEY (organization_id, version_id)
        REFERENCES question_bank_versions (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_question_bank_version_media_asset
        FOREIGN KEY (organization_id, asset_id)
        REFERENCES assets (organization_id, id) ON DELETE RESTRICT
);
CREATE INDEX idx_question_bank_version_media_asset ON question_bank_version_media (organization_id, asset_id);

CREATE TABLE question_bank_import_batches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations (id) ON DELETE CASCADE,
    created_by UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    branch_id UUID,
    file_name VARCHAR(255) NOT NULL,
    file_sha256 VARCHAR(64) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PREVIEWED' CHECK (status IN ('PREVIEWED', 'CONFIRMED', 'EXPIRED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_question_bank_import_batches_org_id UNIQUE (organization_id, id),
    CONSTRAINT fk_question_bank_import_batches_branch
        FOREIGN KEY (organization_id, branch_id) REFERENCES branches (organization_id, id) ON DELETE RESTRICT
);
CREATE INDEX idx_question_bank_import_batches_expiry
    ON question_bank_import_batches (expires_at)
    WHERE status = 'PREVIEWED';

CREATE TABLE question_bank_import_rows (
    batch_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    row_number INTEGER NOT NULL CHECK (row_number > 0),
    payload_json JSONB NOT NULL CHECK (jsonb_typeof(payload_json) = 'object'),
    errors_json JSONB NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(errors_json) = 'array'),
    duplicate_candidates_json JSONB NOT NULL DEFAULT '[]'::jsonb
        CHECK (jsonb_typeof(duplicate_candidates_json) = 'array'),
    status VARCHAR(20) NOT NULL CHECK (status IN ('VALID', 'INVALID', 'IMPORTED', 'SKIPPED')),
    question_id UUID,
    PRIMARY KEY (batch_id, row_number),
    CONSTRAINT fk_question_bank_import_rows_batch
        FOREIGN KEY (organization_id, batch_id)
        REFERENCES question_bank_import_batches (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_question_bank_import_rows_question
        FOREIGN KEY (organization_id, question_id)
        REFERENCES question_bank_questions (organization_id, id) ON DELETE RESTRICT
);
