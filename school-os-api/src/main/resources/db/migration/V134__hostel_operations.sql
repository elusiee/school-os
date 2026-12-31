-- V134__hostel_operations.sql
--
-- Phase D — Hostel Operations:
--   H3: Residential roll-call sessions, entries, append-only correction history,
--       and leave/exeat request/review/approval lifecycle.
--       NOTE (D8 Gate Linkage Contract NOT yet approved): leave status is strictly
--       capped at APPROVED/REJECTED/CANCELLED at DB level. Actual departure/return
--       and Gate event linkage are deferred until D8 is signed off.
--   H4: Meal types, schedules, plans, student meal entitlements (separate from
--       consumption), meal attendance events, and restricted dietary requirements
--       with append-only access logs. Kitchen inventory/procurement excluded.
--   H5: Restricted welfare/safeguarding cases with append-only history & access
--       logs (attachments use S1 restricted_attachments table), plus facility
--       inspections and maintenance work-order lifecycle.
--
-- Strictly additive. Reuses Phase C Hostel foundation tables and S1 trigger
-- prevent_domain_history_mutation().

BEGIN;

CREATE EXTENSION IF NOT EXISTS btree_gist;

-- ============================================================
-- 1. H3 — RESIDENTIAL ROLL CALL (separate from academic attendance)
-- ============================================================

CREATE TABLE hostel_roll_call_sessions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID        NOT NULL,
    branch_id       UUID        NOT NULL,
    building_id     UUID        NOT NULL,
    session_type    VARCHAR(24) NOT NULL,
    session_date    DATE        NOT NULL,
    scheduled_start TIME        NULL,
    scheduled_end   TIME        NULL,
    status          VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    opened_by       UUID        NOT NULL,
    opened_at       TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    closed_by       UUID        NULL,
    closed_at       TIMESTAMPTZ NULL,
    notes           VARCHAR(500) NULL,
    version         BIGINT      NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_roll_call_sessions_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_rc_session_type CHECK (session_type IN ('MORNING', 'AFTERNOON', 'EVENING', 'NIGHT', 'WEEKEND', 'CUSTOM')),
    CONSTRAINT chk_hostel_rc_session_status CHECK (status IN ('OPEN', 'CLOSED')),
    CONSTRAINT chk_hostel_rc_session_times CHECK (scheduled_start IS NULL OR scheduled_end IS NULL OR scheduled_start < scheduled_end),
    CONSTRAINT fk_hostel_rc_session_building FOREIGN KEY (organization_id, branch_id, building_id)
        REFERENCES hostel_buildings (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_rc_session_opened_by FOREIGN KEY (organization_id, opened_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_rc_session_closed_by FOREIGN KEY (organization_id, closed_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE UNIQUE INDEX uq_hostel_rc_session_slot
    ON hostel_roll_call_sessions (organization_id, branch_id, building_id, session_type, session_date, COALESCE(scheduled_start, '00:00:00'::time));
CREATE INDEX idx_hostel_rc_sessions_lookup
    ON hostel_roll_call_sessions (organization_id, branch_id, session_date DESC, status);

CREATE TABLE hostel_roll_call_entries (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id    UUID        NOT NULL,
    branch_id          UUID        NOT NULL,
    session_id         UUID        NOT NULL,
    student_profile_id UUID        NOT NULL,
    allocation_id      UUID        NULL,
    status             VARCHAR(28) NOT NULL DEFAULT 'EXPECTED',
    recorded_by        UUID        NULL,
    recorded_at        TIMESTAMPTZ NULL,
    notes              VARCHAR(500) NULL,
    version            BIGINT      NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_rc_entry_student UNIQUE (session_id, student_profile_id),
    CONSTRAINT uq_hostel_rc_entry_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_rc_entry_status CHECK (status IN (
        'EXPECTED',
        'PRESENT',
        'ABSENT',
        'APPROVED_LEAVE',
        'EXCUSED',
        'PENDING_VERIFICATION'
    )),
    CONSTRAINT fk_hostel_rc_entry_session FOREIGN KEY (organization_id, branch_id, session_id)
        REFERENCES hostel_roll_call_sessions (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_rc_entry_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_rc_entry_allocation FOREIGN KEY (organization_id, branch_id, allocation_id)
        REFERENCES boarding_allocations (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_rc_entry_actor FOREIGN KEY (organization_id, recorded_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_hostel_rc_entries_session ON hostel_roll_call_entries (organization_id, branch_id, session_id, status);

CREATE TABLE hostel_roll_call_entry_history (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id    UUID        NOT NULL,
    branch_id          UUID        NOT NULL,
    entry_id           UUID        NOT NULL,
    session_id         UUID        NOT NULL,
    student_profile_id UUID        NOT NULL,
    action             VARCHAR(24) NOT NULL,
    from_status        VARCHAR(28) NULL,
    to_status          VARCHAR(28) NOT NULL,
    reason             VARCHAR(500) NULL,
    actor_user_id      UUID        NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_hostel_rc_hist_action CHECK (action IN ('INITIALISED', 'RECORDED', 'CORRECTED')),
    CONSTRAINT fk_hostel_rc_hist_entry FOREIGN KEY (organization_id, branch_id, entry_id)
        REFERENCES hostel_roll_call_entries (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_rc_hist_session FOREIGN KEY (organization_id, branch_id, session_id)
        REFERENCES hostel_roll_call_sessions (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_rc_hist_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_rc_hist_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_hostel_rc_hist_entry ON hostel_roll_call_entry_history (organization_id, entry_id, created_at DESC);

CREATE TRIGGER trg_hostel_roll_call_entry_history_append_only
    BEFORE UPDATE OR DELETE ON hostel_roll_call_entry_history
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

-- ============================================================
-- 2. H3 — LEAVE / EXEAT (approval NEVER implies Gate departure; D8 blocked)
-- ============================================================

CREATE TABLE hostel_leave_requests (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id             UUID         NOT NULL,
    branch_id                   UUID         NOT NULL,
    student_profile_id          UUID         NOT NULL,
    allocation_id               UUID         NOT NULL,
    leave_type                  VARCHAR(28)  NOT NULL,
    reason                      TEXT         NOT NULL,
    destination                 VARCHAR(250) NULL,
    contact_phone               VARCHAR(50)  NULL,
    expected_departure_at       TIMESTAMPTZ  NOT NULL,
    expected_return_at          TIMESTAMPTZ  NOT NULL,
    status                      VARCHAR(28)  NOT NULL DEFAULT 'DRAFT',
    guardian_auth_required      BOOLEAN      NOT NULL DEFAULT TRUE,
    guardian_authorised_by_name VARCHAR(150) NULL,
    guardian_authorised_at      TIMESTAMPTZ  NULL,
    guardian_auth_note          VARCHAR(500) NULL,
    requested_by                UUID         NOT NULL,
    reviewed_by                 UUID         NULL,
    reviewed_at                 TIMESTAMPTZ  NULL,
    approved_by                 UUID         NULL,
    approved_at                 TIMESTAMPTZ  NULL,
    decision_note               VARCHAR(500) NULL,
    version                     BIGINT       NOT NULL DEFAULT 0,
    created_at                  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_leave_requests_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_leave_type CHECK (leave_type IN ('DAY_EXEAT', 'WEEKEND', 'MEDICAL', 'FAMILY', 'EMERGENCY', 'OTHER')),
    -- Intentionally excludes DEPARTED/RETURNED pending D8 Gate linkage contract approval.
    CONSTRAINT chk_hostel_leave_status CHECK (status IN (
        'DRAFT',
        'PENDING_GUARDIAN_AUTH',
        'PENDING_REVIEW',
        'PENDING_APPROVAL',
        'APPROVED',
        'REJECTED',
        'CANCELLED'
    )),
    CONSTRAINT chk_hostel_leave_dates CHECK (expected_departure_at < expected_return_at),
    CONSTRAINT chk_hostel_leave_reason_not_blank CHECK (length(btrim(reason)) > 0),
    CONSTRAINT fk_hostel_leave_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_leave_allocation FOREIGN KEY (organization_id, branch_id, allocation_id)
        REFERENCES boarding_allocations (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_leave_requester FOREIGN KEY (organization_id, requested_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_leave_reviewer FOREIGN KEY (organization_id, reviewed_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_leave_approver FOREIGN KEY (organization_id, approved_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_hostel_leave_branch_status ON hostel_leave_requests (organization_id, branch_id, status, expected_departure_at);
CREATE INDEX idx_hostel_leave_student ON hostel_leave_requests (organization_id, student_profile_id, expected_departure_at DESC);

CREATE TABLE hostel_leave_history (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id    UUID        NOT NULL,
    branch_id          UUID        NOT NULL,
    leave_request_id   UUID        NOT NULL,
    student_profile_id UUID        NOT NULL,
    action             VARCHAR(32) NOT NULL,
    from_status        VARCHAR(28) NULL,
    to_status          VARCHAR(28) NOT NULL,
    reason             VARCHAR(500) NULL,
    actor_user_id      UUID        NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_hostel_leave_hist_req FOREIGN KEY (organization_id, branch_id, leave_request_id)
        REFERENCES hostel_leave_requests (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_leave_hist_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_leave_hist_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE TRIGGER trg_hostel_leave_history_append_only
    BEFORE UPDATE OR DELETE ON hostel_leave_history
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

-- ============================================================
-- 3. H4 — MEALS, ENTITLEMENTS, CONSUMPTION & RESTRICTED DIETARY
-- ============================================================

CREATE TABLE hostel_meal_types (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL,
    branch_id       UUID         NOT NULL,
    code            VARCHAR(40)  NOT NULL,
    name            VARCHAR(100) NOT NULL,
    description     VARCHAR(300) NULL,
    sort_order      INT          NOT NULL DEFAULT 0,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_meal_types_code UNIQUE (organization_id, branch_id, code),
    CONSTRAINT uq_hostel_meal_types_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT fk_hostel_meal_types_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT
);

CREATE TABLE hostel_meal_schedules (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id  UUID         NOT NULL,
    branch_id        UUID         NOT NULL,
    meal_type_id     UUID         NOT NULL,
    name             VARCHAR(120) NOT NULL,
    start_time       TIME         NOT NULL,
    end_time         TIME         NOT NULL,
    service_location VARCHAR(150) NULL,
    days_of_week     VARCHAR(32)  NOT NULL DEFAULT '1,2,3,4,5,6,7',
    is_active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_meal_schedules_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_meal_schedule_times CHECK (start_time < end_time),
    CONSTRAINT fk_hostel_meal_schedule_type FOREIGN KEY (organization_id, branch_id, meal_type_id)
        REFERENCES hostel_meal_types (organization_id, branch_id, id) ON DELETE RESTRICT
);

CREATE TABLE hostel_meal_plans (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id      UUID         NOT NULL,
    branch_id            UUID         NOT NULL,
    code                 VARCHAR(40)  NOT NULL,
    name                 VARCHAR(120) NOT NULL,
    boarding_category_id UUID         NULL,
    description          VARCHAR(500) NULL,
    effective_from       DATE         NOT NULL DEFAULT CURRENT_DATE,
    effective_to         DATE         NULL,
    is_active            BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_meal_plans_code UNIQUE (organization_id, branch_id, code),
    CONSTRAINT uq_hostel_meal_plans_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_meal_plan_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT fk_hostel_meal_plan_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_meal_plan_category FOREIGN KEY (organization_id, boarding_category_id)
        REFERENCES boarding_categories (organization_id, id) ON DELETE RESTRICT
);

CREATE TABLE hostel_meal_plan_items (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL,
    branch_id       UUID NOT NULL,
    meal_plan_id    UUID NOT NULL,
    meal_type_id    UUID NOT NULL,

    CONSTRAINT uq_hostel_meal_plan_item UNIQUE (meal_plan_id, meal_type_id),
    CONSTRAINT fk_hostel_meal_plan_item_plan FOREIGN KEY (organization_id, branch_id, meal_plan_id)
        REFERENCES hostel_meal_plans (organization_id, branch_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_hostel_meal_plan_item_type FOREIGN KEY (organization_id, branch_id, meal_type_id)
        REFERENCES hostel_meal_types (organization_id, branch_id, id) ON DELETE RESTRICT
);

CREATE TABLE hostel_student_meal_entitlements (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id    UUID         NOT NULL,
    branch_id          UUID         NOT NULL,
    student_profile_id UUID         NOT NULL,
    meal_plan_id       UUID         NOT NULL,
    effective_from     DATE         NOT NULL,
    effective_to       DATE         NULL,
    is_active          BOOLEAN      NOT NULL DEFAULT TRUE,
    notes              VARCHAR(500) NULL,
    granted_by         UUID         NOT NULL,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_hostel_meal_entitlement_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT fk_hostel_meal_ent_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_meal_ent_plan FOREIGN KEY (organization_id, branch_id, meal_plan_id)
        REFERENCES hostel_meal_plans (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_meal_ent_actor FOREIGN KEY (organization_id, granted_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT ex_hostel_meal_ent_no_overlap EXCLUDE USING gist (
        organization_id WITH =,
        student_profile_id WITH =,
        meal_plan_id WITH =,
        daterange(effective_from, COALESCE(effective_to, '9999-12-31'::date), '[]') WITH &&
    ) WHERE (is_active = TRUE)
);

CREATE TABLE hostel_meal_attendance_events (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id      UUID         NOT NULL,
    branch_id            UUID         NOT NULL,
    student_profile_id   UUID         NOT NULL,
    meal_schedule_id     UUID         NOT NULL,
    meal_type_id         UUID         NOT NULL,
    service_date         DATE         NOT NULL,
    status               VARCHAR(20)  NOT NULL,
    entitlement_verified BOOLEAN      NOT NULL DEFAULT FALSE,
    recorded_by          UUID         NOT NULL,
    recorded_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    operation_id         VARCHAR(128) NULL,
    notes                VARCHAR(500) NULL,

    CONSTRAINT uq_hostel_meal_attendance_daily UNIQUE (organization_id, branch_id, student_profile_id, meal_schedule_id, service_date),
    CONSTRAINT chk_hostel_meal_attendance_status CHECK (status IN ('CONSUMED', 'DECLINED', 'ABSENT', 'EXCUSED')),
    CONSTRAINT fk_hostel_meal_att_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_meal_att_schedule FOREIGN KEY (organization_id, branch_id, meal_schedule_id)
        REFERENCES hostel_meal_schedules (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_meal_att_type FOREIGN KEY (organization_id, branch_id, meal_type_id)
        REFERENCES hostel_meal_types (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_meal_att_actor FOREIGN KEY (organization_id, recorded_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_hostel_meal_att_date ON hostel_meal_attendance_events (organization_id, branch_id, service_date DESC, meal_type_id);

-- Restricted dietary & allergy records (explicit HOSTEL_DIETARY_* permissions only).
CREATE TABLE hostel_dietary_requirements (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id    UUID         NOT NULL,
    branch_id          UUID         NOT NULL,
    student_profile_id UUID         NOT NULL,
    requirement_type   VARCHAR(24)  NOT NULL,
    severity           VARCHAR(16)  NOT NULL DEFAULT 'MODERATE',
    summary            VARCHAR(150) NOT NULL,
    details            TEXT         NULL,
    effective_from     DATE         NOT NULL DEFAULT CURRENT_DATE,
    effective_to       DATE         NULL,
    is_active          BOOLEAN      NOT NULL DEFAULT TRUE,
    recorded_by        UUID         NOT NULL,
    updated_by         UUID         NULL,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_dietary_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_dietary_type CHECK (requirement_type IN ('ALLERGY', 'MEDICAL', 'RELIGIOUS', 'ETHICAL', 'PREFERENCE', 'OTHER')),
    CONSTRAINT chk_hostel_dietary_severity CHECK (severity IN ('LOW', 'MODERATE', 'SEVERE', 'CRITICAL')),
    CONSTRAINT chk_hostel_dietary_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT fk_hostel_dietary_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_dietary_recorded_by FOREIGN KEY (organization_id, recorded_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_dietary_updated_by FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE TABLE hostel_dietary_access_logs (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id        UUID        NOT NULL,
    branch_id              UUID        NOT NULL,
    dietary_requirement_id UUID        NULL,
    student_profile_id     UUID        NOT NULL,
    actor_user_id          UUID        NOT NULL,
    action                 VARCHAR(24) NOT NULL,
    outcome                VARCHAR(16) NOT NULL,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_hostel_dietary_log_action CHECK (action IN ('VIEW', 'CREATE', 'UPDATE', 'DENIED')),
    CONSTRAINT chk_hostel_dietary_log_outcome CHECK (outcome IN ('ALLOWED', 'DENIED')),
    CONSTRAINT fk_hostel_dietary_log_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_dietary_log_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE TRIGGER trg_hostel_dietary_access_logs_append_only
    BEFORE UPDATE OR DELETE ON hostel_dietary_access_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

-- ============================================================
-- 4. H5 — RESTRICTED WELFARE / SAFEGUARDING & MAINTENANCE
-- ============================================================

CREATE TABLE hostel_welfare_cases (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id    UUID         NOT NULL,
    branch_id          UUID         NOT NULL,
    case_reference     VARCHAR(40)  NOT NULL,
    student_profile_id UUID         NULL,
    building_id        UUID         NULL,
    room_id            UUID         NULL,
    case_type          VARCHAR(40)  NOT NULL,
    severity           VARCHAR(16)  NOT NULL DEFAULT 'MEDIUM',
    status             VARCHAR(24)  NOT NULL DEFAULT 'OPEN',
    occurred_at        TIMESTAMPTZ  NOT NULL,
    location_detail    VARCHAR(200) NULL,
    summary            VARCHAR(200) NOT NULL,
    narrative          TEXT         NOT NULL,
    actions_taken      TEXT         NULL,
    follow_up_plan     TEXT         NULL,
    assigned_to        UUID         NULL,
    created_by         UUID         NOT NULL,
    updated_by         UUID         NULL,
    closed_by          UUID         NULL,
    closed_at          TIMESTAMPTZ  NULL,
    retention_until    TIMESTAMPTZ  NULL,
    version            BIGINT       NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_welfare_case_ref UNIQUE (organization_id, case_reference),
    CONSTRAINT uq_hostel_welfare_cases_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_welfare_severity CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_hostel_welfare_status CHECK (status IN ('OPEN', 'UNDER_REVIEW', 'ACTION_TAKEN', 'CLOSED')),
    CONSTRAINT fk_hostel_welfare_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_welfare_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_welfare_building FOREIGN KEY (organization_id, branch_id, building_id)
        REFERENCES hostel_buildings (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_welfare_room FOREIGN KEY (organization_id, branch_id, room_id)
        REFERENCES hostel_rooms (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_welfare_assigned_to FOREIGN KEY (organization_id, assigned_to)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_welfare_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_welfare_updated_by FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_welfare_closed_by FOREIGN KEY (organization_id, closed_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_hostel_welfare_branch_status ON hostel_welfare_cases (organization_id, branch_id, status, severity);

CREATE TABLE hostel_welfare_case_history (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID        NOT NULL,
    branch_id       UUID        NOT NULL,
    case_id         UUID        NOT NULL,
    action          VARCHAR(32) NOT NULL,
    from_status     VARCHAR(24) NULL,
    to_status       VARCHAR(24) NOT NULL,
    note            VARCHAR(500) NULL,
    actor_user_id   UUID        NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_hostel_welfare_hist_case FOREIGN KEY (organization_id, branch_id, case_id)
        REFERENCES hostel_welfare_cases (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_welfare_hist_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE TRIGGER trg_hostel_welfare_case_history_append_only
    BEFORE UPDATE OR DELETE ON hostel_welfare_case_history
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

CREATE TABLE hostel_welfare_access_logs (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID        NOT NULL,
    branch_id       UUID        NOT NULL,
    case_id         UUID        NULL,
    actor_user_id   UUID        NOT NULL,
    action          VARCHAR(32) NOT NULL,
    outcome         VARCHAR(16) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_hostel_welfare_log_action CHECK (action IN ('VIEW_LIST', 'VIEW_DETAIL', 'CREATE', 'UPDATE', 'EXPORT', 'ATTACHMENT_ACCESS', 'DENIED')),
    CONSTRAINT chk_hostel_welfare_log_outcome CHECK (outcome IN ('ALLOWED', 'DENIED')),
    CONSTRAINT fk_hostel_welfare_log_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_welfare_log_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE TRIGGER trg_hostel_welfare_access_logs_append_only
    BEFORE UPDATE OR DELETE ON hostel_welfare_access_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

CREATE TABLE hostel_inspections (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL,
    branch_id       UUID         NOT NULL,
    building_id     UUID         NOT NULL,
    room_id         UUID         NULL,
    bed_id          UUID         NULL,
    inspection_type VARCHAR(40)  NOT NULL,
    outcome         VARCHAR(24)  NOT NULL,
    findings        TEXT         NULL,
    inspected_by    UUID         NOT NULL,
    inspected_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_hostel_inspection_outcome CHECK (outcome IN ('PASS', 'FAIL', 'NEEDS_ATTENTION')),
    CONSTRAINT fk_hostel_inspection_building FOREIGN KEY (organization_id, branch_id, building_id)
        REFERENCES hostel_buildings (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_inspection_room FOREIGN KEY (organization_id, branch_id, room_id)
        REFERENCES hostel_rooms (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_inspection_bed FOREIGN KEY (organization_id, branch_id, bed_id)
        REFERENCES hostel_beds (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_inspection_actor FOREIGN KEY (organization_id, inspected_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE TABLE hostel_maintenance_requests (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id  UUID           NOT NULL,
    branch_id        UUID           NOT NULL,
    building_id      UUID           NOT NULL,
    room_id          UUID           NULL,
    bed_id           UUID           NULL,
    title            VARCHAR(150)   NOT NULL,
    description      TEXT           NOT NULL,
    priority         VARCHAR(16)    NOT NULL DEFAULT 'MEDIUM',
    status           VARCHAR(24)    NOT NULL DEFAULT 'OPEN',
    blocks_capacity  BOOLEAN        NOT NULL DEFAULT FALSE,
    reported_by      UUID           NOT NULL,
    assigned_to      UUID           NULL,
    estimated_cost   NUMERIC(12, 2) NULL,
    actual_cost      NUMERIC(12, 2) NULL,
    resolution_notes TEXT           NULL,
    completed_by     UUID           NULL,
    completed_at     TIMESTAMPTZ    NULL,
    cleared_for_use  BOOLEAN        NOT NULL DEFAULT FALSE,
    cleared_by       UUID           NULL,
    cleared_at       TIMESTAMPTZ    NULL,
    version          BIGINT         NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_hostel_maint_priority CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')),
    CONSTRAINT chk_hostel_maint_status CHECK (status IN ('OPEN', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT fk_hostel_maint_building FOREIGN KEY (organization_id, branch_id, building_id)
        REFERENCES hostel_buildings (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_maint_room FOREIGN KEY (organization_id, branch_id, room_id)
        REFERENCES hostel_rooms (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_maint_bed FOREIGN KEY (organization_id, branch_id, bed_id)
        REFERENCES hostel_beds (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_maint_reporter FOREIGN KEY (organization_id, reported_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_maint_assignee FOREIGN KEY (organization_id, assigned_to)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_maint_completer FOREIGN KEY (organization_id, completed_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_maint_clearer FOREIGN KEY (organization_id, cleared_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_hostel_maint_branch_status ON hostel_maintenance_requests (organization_id, branch_id, status, priority);

COMMIT;
