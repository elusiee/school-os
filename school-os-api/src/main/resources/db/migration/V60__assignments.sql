-- V60: Assignment Management & Tracking
-- One assignment row per assignment, however many sections or students it targets.
-- Audience ids are stored as target rows; the eligible students are snapshotted at publish
-- time so later enrollment changes never rewrite an existing record.
-- Teachers record completion manually; there is no student account, submission upload or
-- parent view receipt.

-- 1. Permissions -------------------------------------------------------
INSERT INTO permissions (code, name, description, module)
VALUES
    ('ASSIGNMENT_VIEW', 'View Assignments', 'View assignments within the authorized school, branch, class, section or subject scope.', 'ASSIGNMENTS'),
    ('ASSIGNMENT_CREATE', 'Create Assignments', 'Create draft assignments within the authorized scope.', 'ASSIGNMENTS'),
    ('ASSIGNMENT_UPDATE', 'Update Assignments', 'Edit draft assignments within the authorized scope.', 'ASSIGNMENTS'),
    ('ASSIGNMENT_PUBLISH', 'Publish Assignments', 'Publish drafts, resolving the audience into eligible students.', 'ASSIGNMENTS'),
    ('ASSIGNMENT_TRACK', 'Track Assignments', 'View the assignment roster and record submitted/pending status.', 'ASSIGNMENTS'),
    ('ASSIGNMENT_SCORE', 'Score Assignments', 'Record optional awarded marks and feedback for an assignment.', 'ASSIGNMENTS'),
    ('ASSIGNMENT_ARCHIVE', 'Archive Assignments', 'Archive assignments without deleting their history.', 'ASSIGNMENTS'),
    ('ASSIGNMENT_VIEW_REPORTS', 'View Assignment Reports', 'View assignment completion statistics and oversight reports.', 'ASSIGNMENTS')
ON CONFLICT (code) DO NOTHING;

-- School owners, administrators and principals get the full set. Teachers and class teachers
-- get the instructional subset; resource scopes decide which classes/sections/subjects they
-- may use it for (see AuthorizationService.hasResourceAccess).
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'ASSIGNMENT_VIEW', 'ASSIGNMENT_CREATE', 'ASSIGNMENT_UPDATE', 'ASSIGNMENT_PUBLISH',
    'ASSIGNMENT_TRACK', 'ASSIGNMENT_SCORE', 'ASSIGNMENT_ARCHIVE', 'ASSIGNMENT_VIEW_REPORTS'
)
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'ASSIGNMENT_VIEW', 'ASSIGNMENT_CREATE', 'ASSIGNMENT_UPDATE', 'ASSIGNMENT_PUBLISH',
    'ASSIGNMENT_TRACK', 'ASSIGNMENT_SCORE'
)
WHERE r.is_system_role = TRUE
  AND r.name IN ('TEACHER', 'CLASS_TEACHER')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 2. Assignment records ------------------------------------------------
CREATE TABLE assignments (
    id                   UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id      UUID          NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id            UUID          NULL REFERENCES branches(id) ON DELETE RESTRICT,
    academic_session_id  UUID          NOT NULL REFERENCES academic_sessions(id) ON DELETE RESTRICT,
    subject_id           UUID          NULL REFERENCES subjects(id) ON DELETE RESTRICT,
    created_by           UUID          NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    title                VARCHAR(200)  NOT NULL,
    description          TEXT          NULL,
    assignment_type      VARCHAR(30)   NOT NULL,
    audience             VARCHAR(30)   NOT NULL,
    status               VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    assigned_date        DATE          NOT NULL,
    due_date             DATE          NULL,
    allotted_marks       NUMERIC(8,2)  NULL,
    published_at         TIMESTAMPTZ   NULL,
    published_by         UUID          NULL REFERENCES users(id) ON DELETE SET NULL,
    archived_at          TIMESTAMPTZ   NULL,
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    row_version          BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_assignments_org_id UNIQUE (organization_id, id),
    CONSTRAINT chk_assignments_type CHECK (assignment_type IN (
        'HOMEWORK', 'CLASSWORK', 'PROJECT', 'HOLIDAY_PROJECT', 'RESEARCH', 'REVISION', 'OTHER')),
    CONSTRAINT chk_assignments_audience CHECK (audience IN (
        'SCHOOL', 'BRANCH', 'CLASS', 'CLASS_SECTION', 'SUBJECT', 'CLASS_SECTIONS', 'STUDENTS')),
    CONSTRAINT chk_assignments_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT chk_assignments_title CHECK (length(btrim(title)) > 0),
    CONSTRAINT chk_assignments_marks CHECK (allotted_marks IS NULL OR allotted_marks >= 0),
    CONSTRAINT chk_assignments_due_date CHECK (due_date IS NULL OR due_date >= assigned_date),
    CONSTRAINT chk_assignments_published CHECK (
        (status = 'PUBLISHED' AND published_at IS NOT NULL) OR
        (status <> 'PUBLISHED' AND published_at IS NULL))
);

CREATE INDEX idx_assignments_org_session ON assignments (organization_id, academic_session_id, status);
CREATE INDEX idx_assignments_org_branch ON assignments (organization_id, branch_id, status);
CREATE INDEX idx_assignments_org_type ON assignments (organization_id, assignment_type);
CREATE INDEX idx_assignments_creator ON assignments (created_by);

-- 3. Targets: one row per target id, never one row per assignment copy.
CREATE TABLE assignment_targets (
    id            UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    assignment_id UUID NOT NULL REFERENCES assignments(id) ON DELETE CASCADE,
    target_type   VARCHAR(30) NOT NULL,
    target_id     UUID        NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_assignment_targets UNIQUE (assignment_id, target_type, target_id),
    CONSTRAINT chk_assignment_targets_type CHECK (target_type IN (
        'BRANCH', 'CLASS', 'CLASS_SECTION', 'SUBJECT', 'STUDENT'))
);

CREATE INDEX idx_assignment_targets_target ON assignment_targets (target_type, target_id);

-- 4. Recipient snapshot: the students eligible at publication.
CREATE TABLE assignment_recipients (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    assignment_id     UUID        NOT NULL REFERENCES assignments(id) ON DELETE CASCADE,
    student_profile_id UUID       NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
    source            VARCHAR(20) NOT NULL DEFAULT 'DERIVED',
    included          BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_assignment_recipients UNIQUE (assignment_id, student_profile_id),
    CONSTRAINT chk_assignment_recipients_source CHECK (source IN ('DERIVED', 'INDIVIDUAL'))
);

CREATE INDEX idx_assignment_recipients_student ON assignment_recipients (student_profile_id, included);
CREATE INDEX idx_assignment_recipients_assignment ON assignment_recipients (assignment_id, included);

-- 5. Teacher-owned tracking. Score and status are independent and both optional.
CREATE TABLE assignment_tracking (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    assignment_id     UUID         NOT NULL REFERENCES assignments(id) ON DELETE CASCADE,
    student_profile_id UUID        NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
    status            VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    awarded_score     NUMERIC(8,2) NULL,
    feedback          TEXT         NULL,
    recorded_by       UUID         NULL REFERENCES users(id) ON DELETE SET NULL,
    recorded_at       TIMESTAMPTZ  NULL,
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    row_version       BIGINT       NOT NULL DEFAULT 0,

    CONSTRAINT uq_assignment_tracking UNIQUE (assignment_id, student_profile_id),
    CONSTRAINT chk_assignment_tracking_status CHECK (status IN ('PENDING', 'SUBMITTED')),
    CONSTRAINT chk_assignment_tracking_score CHECK (awarded_score IS NULL OR awarded_score >= 0)
);

CREATE INDEX idx_assignment_tracking_assignment_status ON assignment_tracking (assignment_id, status);
CREATE INDEX idx_assignment_tracking_student ON assignment_tracking (student_profile_id);

-- 6. Attachments reference the private media library. The composite FK guarantees that an
-- attachment can never point at an asset belonging to another school.
CREATE TABLE assignment_attachments (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    assignment_id   UUID NOT NULL REFERENCES assignments(id) ON DELETE CASCADE,
    organization_id UUID NOT NULL,
    asset_id        UUID NOT NULL,

    CONSTRAINT uq_assignment_attachments UNIQUE (assignment_id, asset_id),
    CONSTRAINT fk_assignment_attachments_asset_same_org
        FOREIGN KEY (organization_id, asset_id) REFERENCES assets (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_assignment_attachments_asset ON assignment_attachments (asset_id);
