-- V51__academic_scheduling.sql
--
-- Academic scheduling, split into two independent domains:
--   * regular weekly timetable (timetables -> timetable_versions -> timetable_entries)
--   * dated assessments       (assessments -> assessment_versions -> assessment_sessions)
--
-- Shared infrastructure: venues and per-branch public visibility settings.
-- Existing academic entities (organizations, branches, class_sections, subjects, users,
-- academic_sessions, terms, student_profiles) are referenced, never duplicated.

BEGIN;

-- ============================================================
-- 1. SHARED: VENUES
-- ============================================================

CREATE TABLE venues (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    name VARCHAR(150) NOT NULL,
    venue_type VARCHAR(30) NOT NULL DEFAULT 'CLASSROOM',
    capacity INT,
    is_exam_venue BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_venues_branch_name UNIQUE (branch_id, name),
    CONSTRAINT chk_venues_type CHECK (venue_type IN ('CLASSROOM', 'EXAMINATION_HALL', 'LABORATORY', 'OTHER')),
    CONSTRAINT chk_venues_capacity CHECK (capacity IS NULL OR capacity > 0)
);

CREATE INDEX idx_venues_branch_active ON venues (branch_id, is_active);
CREATE INDEX idx_venues_org ON venues (organization_id);

-- ============================================================
-- 2. SHARED: PUBLIC VISIBILITY SETTINGS (per branch, off by default)
-- ============================================================

CREATE TABLE schedule_public_settings (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE CASCADE,

    public_timetable_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    public_show_teacher_names BOOLEAN NOT NULL DEFAULT FALSE,
    public_show_room_names BOOLEAN NOT NULL DEFAULT FALSE,
    public_timetable_search_engine_indexing BOOLEAN NOT NULL DEFAULT FALSE,

    public_assessments_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    public_assessments_show_invigilator_names BOOLEAN NOT NULL DEFAULT FALSE,
    public_assessments_show_venues BOOLEAN NOT NULL DEFAULT FALSE,
    public_assessments_search_engine_indexing BOOLEAN NOT NULL DEFAULT FALSE,

    updated_by UUID REFERENCES users(id) ON DELETE SET NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_schedule_public_settings_branch UNIQUE (organization_id, branch_id)
);

-- ============================================================
-- 3. REGULAR TIMETABLE: CONFIGURABLE PERIODS
-- ============================================================

CREATE TABLE timetable_periods (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    name VARCHAR(50) NOT NULL,
    sequence INT NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    is_break BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_timetable_periods_branch_sequence UNIQUE (branch_id, sequence),
    CONSTRAINT chk_timetable_periods_time CHECK (end_time > start_time),
    CONSTRAINT chk_timetable_periods_sequence CHECK (sequence > 0)
);

CREATE INDEX idx_timetable_periods_branch_active ON timetable_periods (branch_id, is_active, sequence);
CREATE INDEX idx_timetable_periods_org ON timetable_periods (organization_id);

-- ============================================================
-- 4. REGULAR TIMETABLE: LOGICAL TIMETABLE AND VERSIONS
-- ============================================================

CREATE TABLE timetables (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    academic_session_id UUID NOT NULL REFERENCES academic_sessions(id) ON DELETE RESTRICT,
    term_id UUID NOT NULL REFERENCES terms(id) ON DELETE RESTRICT,
    name VARCHAR(150) NOT NULL,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_timetables_logical UNIQUE (organization_id, branch_id, academic_session_id, term_id)
);

CREATE INDEX idx_timetables_branch_term ON timetables (branch_id, term_id);

CREATE TABLE timetable_versions (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    timetable_id UUID NOT NULL REFERENCES timetables(id) ON DELETE CASCADE,
    version_number INT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    -- Immutable copy of the period definitions used when this version was created/published.
    period_snapshot JSONB NOT NULL DEFAULT '[]'::jsonb,
    validated_at TIMESTAMPTZ,
    published_at TIMESTAMPTZ,
    published_by UUID REFERENCES users(id) ON DELETE SET NULL,
    superseded_at TIMESTAMPTZ,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    row_version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_timetable_versions_number UNIQUE (timetable_id, version_number),
    CONSTRAINT chk_timetable_versions_status CHECK (status IN ('DRAFT', 'VALIDATED', 'PUBLISHED', 'SUPERSEDED', 'ARCHIVED')),
    CONSTRAINT chk_timetable_versions_number CHECK (version_number > 0)
);

-- At most one PUBLISHED version per logical timetable.
CREATE UNIQUE INDEX uq_timetable_versions_one_published
    ON timetable_versions (timetable_id)
    WHERE status = 'PUBLISHED';

CREATE INDEX idx_timetable_versions_status ON timetable_versions (timetable_id, status);

CREATE TABLE timetable_entries (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    version_id UUID NOT NULL REFERENCES timetable_versions(id) ON DELETE CASCADE,
    class_section_id UUID NOT NULL REFERENCES class_sections(id) ON DELETE RESTRICT,
    subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE RESTRICT,
    teacher_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    venue_id UUID REFERENCES venues(id) ON DELETE RESTRICT,
    day_of_week VARCHAR(10) NOT NULL,
    start_period_id UUID NOT NULL REFERENCES timetable_periods(id) ON DELETE RESTRICT,
    end_period_id UUID NOT NULL REFERENCES timetable_periods(id) ON DELETE RESTRICT,
    group_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_timetable_entries_day CHECK (day_of_week IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')),
    -- A class section cannot start two lessons in the same period on the same day.
    CONSTRAINT uq_timetable_entries_section_slot UNIQUE (version_id, class_section_id, day_of_week, start_period_id)
);

CREATE INDEX idx_timetable_entries_version ON timetable_entries (version_id);
CREATE INDEX idx_timetable_entries_teacher ON timetable_entries (teacher_id, day_of_week);
CREATE INDEX idx_timetable_entries_section ON timetable_entries (class_section_id, day_of_week);
CREATE INDEX idx_timetable_entries_venue ON timetable_entries (venue_id, day_of_week);
CREATE INDEX idx_timetable_entries_group ON timetable_entries (version_id, group_id);

-- ============================================================
-- 5. ASSESSMENTS: EVENT AND VERSIONS
-- ============================================================

CREATE TABLE assessments (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    academic_session_id UUID NOT NULL REFERENCES academic_sessions(id) ON DELETE RESTRICT,
    term_id UUID NOT NULL REFERENCES terms(id) ON DELETE RESTRICT,
    name VARCHAR(180) NOT NULL,
    assessment_type VARCHAR(40) NOT NULL,
    description TEXT,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_assessments_branch_term_name UNIQUE (branch_id, term_id, name),
    CONSTRAINT chk_assessments_type CHECK (assessment_type IN ('QUIZ', 'CONTINUOUS_ASSESSMENT', 'TEST', 'MID_TERM_EXAMINATION', 'FINAL_EXAMINATION', 'OTHER')),
    CONSTRAINT chk_assessments_dates CHECK (end_date >= start_date)
);

CREATE INDEX idx_assessments_branch_dates ON assessments (branch_id, start_date, end_date);
CREATE INDEX idx_assessments_branch_type ON assessments (branch_id, assessment_type);
CREATE INDEX idx_assessments_term ON assessments (term_id);

CREATE TABLE assessment_versions (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    assessment_id UUID NOT NULL REFERENCES assessments(id) ON DELETE CASCADE,
    version_number INT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    validated_at TIMESTAMPTZ,
    published_at TIMESTAMPTZ,
    published_by UUID REFERENCES users(id) ON DELETE SET NULL,
    superseded_at TIMESTAMPTZ,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    row_version BIGINT NOT NULL DEFAULT 0,

    CONSTRAINT uq_assessment_versions_number UNIQUE (assessment_id, version_number),
    CONSTRAINT chk_assessment_versions_status CHECK (status IN ('DRAFT', 'VALIDATED', 'PUBLISHED', 'SUPERSEDED', 'ARCHIVED')),
    CONSTRAINT chk_assessment_versions_number CHECK (version_number > 0)
);

-- At most one PUBLISHED version per assessment event.
CREATE UNIQUE INDEX uq_assessment_versions_one_published
    ON assessment_versions (assessment_id)
    WHERE status = 'PUBLISHED';

CREATE INDEX idx_assessment_versions_status ON assessment_versions (assessment_id, status);

-- Event-level class scope (used by the overview and to seed sessions).
CREATE TABLE assessment_class_sections (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    assessment_id UUID NOT NULL REFERENCES assessments(id) ON DELETE CASCADE,
    class_section_id UUID NOT NULL REFERENCES class_sections(id) ON DELETE RESTRICT,

    CONSTRAINT uq_assessment_class_sections UNIQUE (assessment_id, class_section_id)
);

CREATE INDEX idx_assessment_class_sections_section ON assessment_class_sections (class_section_id);

-- ============================================================
-- 6. ASSESSMENTS: DATED SESSIONS, CANDIDATES, INVIGILATORS
-- ============================================================

CREATE TABLE assessment_sessions (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    version_id UUID NOT NULL REFERENCES assessment_versions(id) ON DELETE CASCADE,
    subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE RESTRICT,
    assessment_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    venue_id UUID REFERENCES venues(id) ON DELETE RESTRICT,
    status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_assessment_sessions_time CHECK (end_time > start_time),
    CONSTRAINT chk_assessment_sessions_status CHECK (status IN ('SCHEDULED', 'CANCELLED'))
);

CREATE INDEX idx_assessment_sessions_version_date ON assessment_sessions (version_id, assessment_date);
CREATE INDEX idx_assessment_sessions_venue_slot ON assessment_sessions (venue_id, assessment_date, start_time);
CREATE INDEX idx_assessment_sessions_subject ON assessment_sessions (subject_id);

CREATE TABLE assessment_session_classes (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    session_id UUID NOT NULL REFERENCES assessment_sessions(id) ON DELETE CASCADE,
    class_section_id UUID NOT NULL REFERENCES class_sections(id) ON DELETE RESTRICT,

    CONSTRAINT uq_assessment_session_classes UNIQUE (session_id, class_section_id)
);

CREATE INDEX idx_assessment_session_classes_section ON assessment_session_classes (class_section_id);

CREATE TABLE assessment_candidates (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    session_id UUID NOT NULL REFERENCES assessment_sessions(id) ON DELETE CASCADE,
    student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
    source VARCHAR(20) NOT NULL DEFAULT 'CLASS_DERIVED',
    included BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_assessment_candidates_session_student UNIQUE (session_id, student_profile_id),
    CONSTRAINT chk_assessment_candidates_source CHECK (source IN ('CLASS_DERIVED', 'INDIVIDUAL'))
);

CREATE INDEX idx_assessment_candidates_student ON assessment_candidates (student_profile_id, included);
CREATE INDEX idx_assessment_candidates_session ON assessment_candidates (session_id, included);

CREATE TABLE assessment_invigilators (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    session_id UUID NOT NULL REFERENCES assessment_sessions(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    invigilator_role VARCHAR(20) NOT NULL DEFAULT 'INVIGILATOR',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_assessment_invigilators_session_user UNIQUE (session_id, user_id),
    CONSTRAINT chk_assessment_invigilators_role CHECK (invigilator_role IN ('CHIEF', 'INVIGILATOR'))
);

CREATE INDEX idx_assessment_invigilators_user ON assessment_invigilators (user_id);

CREATE TABLE assessment_changes (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    assessment_id UUID NOT NULL REFERENCES assessments(id) ON DELETE CASCADE,
    version_id UUID REFERENCES assessment_versions(id) ON DELETE SET NULL,
    actor_id UUID REFERENCES users(id) ON DELETE SET NULL,
    change_type VARCHAR(40) NOT NULL,
    details TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_assessment_changes_assessment ON assessment_changes (assessment_id, created_at);

COMMIT;
