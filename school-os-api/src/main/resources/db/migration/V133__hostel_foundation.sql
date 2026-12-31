-- V133__hostel_foundation.sql
--
-- Phase C — Hostel Foundation (H1 Facility Hierarchy + H2 Boarding Lifecycle & Allocations).
-- Strictly additive. Reuses existing organizations, branches, users, student_profiles,
-- academic_sessions, terms, and S1 prevent_domain_history_mutation() trigger.
--
-- Excluded from Phase C (deferred to later phases):
--   * Roll calls / residential attendance
--   * Leave / exeat & Gate movement references
--   * Feeding / meals / dietary records
--   * Welfare / safeguarding / incidents
--   * Parent-facing Hostel tables/APIs
--   * Finance billing links & Transportation

BEGIN;

CREATE EXTENSION IF NOT EXISTS btree_gist;

-- ============================================================
-- 1. H1 — FACILITY HIERARCHY (Buildings -> Blocks -> Floors -> Rooms -> Beds)
-- ============================================================

CREATE TABLE hostel_buildings (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id           UUID         NOT NULL,
    name                VARCHAR(150) NOT NULL,
    code                VARCHAR(40)  NOT NULL,
    gender_policy       VARCHAR(16)  NOT NULL DEFAULT 'MIXED',
    category_label      VARCHAR(60)  NULL,
    description         TEXT         NULL,
    accessibility_notes VARCHAR(500) NULL,
    is_active           BOOLEAN      NOT NULL DEFAULT TRUE,
    effective_from      DATE         NOT NULL DEFAULT CURRENT_DATE,
    effective_to        DATE         NULL,
    created_by          UUID         NULL,
    updated_by          UUID         NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_buildings_code UNIQUE (organization_id, branch_id, code),
    CONSTRAINT uq_hostel_buildings_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_buildings_code_not_blank CHECK (length(btrim(code)) > 0),
    CONSTRAINT chk_hostel_buildings_name_not_blank CHECK (length(btrim(name)) > 0),
    CONSTRAINT chk_hostel_buildings_gender CHECK (gender_policy IN ('BOYS', 'GIRLS', 'MIXED')),
    CONSTRAINT chk_hostel_buildings_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT fk_hostel_buildings_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_buildings_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_buildings_updated_by FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_hostel_buildings_org_branch ON hostel_buildings (organization_id, branch_id, is_active);

CREATE TABLE hostel_blocks (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL,
    branch_id       UUID         NOT NULL,
    building_id     UUID         NOT NULL,
    name            VARCHAR(150) NOT NULL,
    code            VARCHAR(40)  NOT NULL,
    description     VARCHAR(500) NULL,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_blocks_code UNIQUE (organization_id, branch_id, building_id, code),
    CONSTRAINT uq_hostel_blocks_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_blocks_code_not_blank CHECK (length(btrim(code)) > 0),
    CONSTRAINT chk_hostel_blocks_name_not_blank CHECK (length(btrim(name)) > 0),
    CONSTRAINT fk_hostel_blocks_building FOREIGN KEY (organization_id, branch_id, building_id)
        REFERENCES hostel_buildings (organization_id, branch_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_hostel_blocks_building ON hostel_blocks (organization_id, branch_id, building_id, is_active);

CREATE TABLE hostel_floors (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL,
    branch_id       UUID         NOT NULL,
    block_id        UUID         NOT NULL,
    name            VARCHAR(100) NOT NULL,
    floor_number    INT          NOT NULL,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_floors_number UNIQUE (organization_id, branch_id, block_id, floor_number),
    CONSTRAINT uq_hostel_floors_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_floors_name_not_blank CHECK (length(btrim(name)) > 0),
    CONSTRAINT fk_hostel_floors_block FOREIGN KEY (organization_id, branch_id, block_id)
        REFERENCES hostel_blocks (organization_id, branch_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_hostel_floors_block ON hostel_floors (organization_id, branch_id, block_id, floor_number);

CREATE TABLE hostel_rooms (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id    UUID         NOT NULL,
    branch_id          UUID         NOT NULL,
    building_id        UUID         NOT NULL,
    block_id           UUID         NOT NULL,
    floor_id           UUID         NOT NULL,
    room_number        VARCHAR(40)  NOT NULL,
    room_type          VARCHAR(40)  NOT NULL DEFAULT 'DORMITORY',
    gender_policy      VARCHAR(16)  NULL,
    declared_capacity  INT          NOT NULL DEFAULT 0,
    accessible         BOOLEAN      NOT NULL DEFAULT FALSE,
    operational_status VARCHAR(24)  NOT NULL DEFAULT 'ACTIVE',
    notes              VARCHAR(500) NULL,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_rooms_number UNIQUE (organization_id, branch_id, floor_id, room_number),
    CONSTRAINT uq_hostel_rooms_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_rooms_number_not_blank CHECK (length(btrim(room_number)) > 0),
    CONSTRAINT chk_hostel_rooms_gender CHECK (gender_policy IS NULL OR gender_policy IN ('BOYS', 'GIRLS', 'MIXED')),
    CONSTRAINT chk_hostel_rooms_capacity CHECK (declared_capacity >= 0),
    CONSTRAINT chk_hostel_rooms_status CHECK (operational_status IN ('ACTIVE', 'MAINTENANCE', 'OUT_OF_SERVICE', 'INACTIVE')),
    CONSTRAINT fk_hostel_rooms_building FOREIGN KEY (organization_id, branch_id, building_id)
        REFERENCES hostel_buildings (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_rooms_block FOREIGN KEY (organization_id, branch_id, block_id)
        REFERENCES hostel_blocks (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_rooms_floor FOREIGN KEY (organization_id, branch_id, floor_id)
        REFERENCES hostel_floors (organization_id, branch_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_hostel_rooms_hierarchy ON hostel_rooms (organization_id, branch_id, building_id, block_id, floor_id);
CREATE INDEX idx_hostel_rooms_status ON hostel_rooms (organization_id, branch_id, operational_status);

CREATE TABLE hostel_beds (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL,
    branch_id       UUID         NOT NULL,
    room_id         UUID         NOT NULL,
    bed_code        VARCHAR(40)  NOT NULL,
    bed_label       VARCHAR(100) NULL,
    status          VARCHAR(24)  NOT NULL DEFAULT 'AVAILABLE',
    accessible      BOOLEAN      NOT NULL DEFAULT FALSE,
    notes           VARCHAR(500) NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_hostel_beds_code UNIQUE (organization_id, branch_id, room_id, bed_code),
    CONSTRAINT uq_hostel_beds_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_hostel_beds_code_not_blank CHECK (length(btrim(bed_code)) > 0),
    CONSTRAINT chk_hostel_beds_status CHECK (status IN ('AVAILABLE', 'OCCUPIED', 'RESERVED', 'MAINTENANCE', 'OUT_OF_SERVICE')),
    CONSTRAINT fk_hostel_beds_room FOREIGN KEY (organization_id, branch_id, room_id)
        REFERENCES hostel_rooms (organization_id, branch_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_hostel_beds_room_status ON hostel_beds (organization_id, branch_id, room_id, status);

-- ============================================================
-- 2. H1 — SUPERVISOR ASSIGNMENTS
-- ============================================================

CREATE TABLE hostel_staff_assignments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL,
    branch_id       UUID         NOT NULL,
    user_id         UUID         NOT NULL,
    building_id     UUID         NOT NULL,
    block_id        UUID         NULL,
    role_label      VARCHAR(40)  NOT NULL DEFAULT 'WARDEN',
    effective_from  DATE         NOT NULL,
    effective_to    DATE         NULL,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    assigned_by     UUID         NULL,
    notes           VARCHAR(500) NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_hostel_staff_assign_role CHECK (role_label IN ('WARDEN', 'HOUSE_PARENT', 'DEPUTY_WARDEN', 'SUPERVISOR')),
    CONSTRAINT chk_hostel_staff_assign_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT fk_hostel_staff_assign_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_staff_assign_user FOREIGN KEY (organization_id, user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_staff_assign_assigned_by FOREIGN KEY (organization_id, assigned_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_staff_assign_building FOREIGN KEY (organization_id, branch_id, building_id)
        REFERENCES hostel_buildings (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_hostel_staff_assign_block FOREIGN KEY (organization_id, branch_id, block_id)
        REFERENCES hostel_blocks (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT ex_hostel_staff_assign_no_overlap EXCLUDE USING gist (
        organization_id WITH =,
        user_id WITH =,
        building_id WITH =,
        COALESCE(block_id, '00000000-0000-0000-0000-000000000000'::uuid) WITH =,
        role_label WITH =,
        daterange(effective_from, COALESCE(effective_to, '9999-12-31'::date), '[]') WITH &&
    ) WHERE (is_active = TRUE)
);

CREATE INDEX idx_hostel_staff_assign_lookup ON hostel_staff_assignments (organization_id, branch_id, building_id, is_active);
CREATE INDEX idx_hostel_staff_assign_user ON hostel_staff_assignments (organization_id, user_id, is_active);

-- ============================================================
-- 3. H2 — BOARDING CATEGORIES & EFFECTIVE-DATED ALLOCATIONS
-- ============================================================

CREATE TABLE boarding_categories (
    id                              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id                 UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id                       UUID         NULL,
    code                            VARCHAR(40)  NOT NULL,
    name                            VARCHAR(120) NOT NULL,
    category_type                   VARCHAR(24)  NOT NULL,
    description                     VARCHAR(500) NULL,
    requires_guardian_authorisation BOOLEAN      NOT NULL DEFAULT TRUE,
    requires_planned_end_date       BOOLEAN      NOT NULL DEFAULT FALSE,
    max_duration_days               INT          NULL,
    is_active                       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at                      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_boarding_categories_org_id UNIQUE (organization_id, id),
    CONSTRAINT chk_boarding_categories_code_not_blank CHECK (length(btrim(code)) > 0),
    CONSTRAINT chk_boarding_categories_name_not_blank CHECK (length(btrim(name)) > 0),
    CONSTRAINT chk_boarding_categories_type CHECK (category_type IN ('FULL_TIME', 'TEMPORARY', 'EXTENDED_TEMPORARY', 'EMERGENCY')),
    CONSTRAINT chk_boarding_categories_max_days CHECK (max_duration_days IS NULL OR max_duration_days > 0),
    CONSTRAINT fk_boarding_categories_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT
);

CREATE UNIQUE INDEX uq_boarding_categories_org_code
    ON boarding_categories (organization_id, code)
    WHERE branch_id IS NULL;

CREATE UNIQUE INDEX uq_boarding_categories_branch_code
    ON boarding_categories (organization_id, branch_id, code)
    WHERE branch_id IS NOT NULL;

CREATE INDEX idx_boarding_categories_org ON boarding_categories (organization_id, branch_id, is_active);

CREATE TABLE boarding_allocations (
    id                            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id               UUID         NOT NULL,
    branch_id                     UUID         NOT NULL,
    student_profile_id            UUID         NOT NULL,
    boarding_category_id          UUID         NOT NULL,
    building_id                   UUID         NOT NULL,
    room_id                       UUID         NOT NULL,
    bed_id                        UUID         NOT NULL,
    academic_session_id           UUID         NULL REFERENCES academic_sessions (id) ON DELETE RESTRICT,
    term_id                       UUID         NULL REFERENCES terms (id) ON DELETE RESTRICT,
    effective_start_date          DATE         NOT NULL,
    planned_end_date              DATE         NULL,
    actual_end_date               DATE         NULL,
    status                        VARCHAR(28)  NOT NULL DEFAULT 'DRAFT',
    guardian_auth_required        BOOLEAN      NOT NULL DEFAULT TRUE,
    guardian_authorised_by_name   VARCHAR(150) NULL,
    guardian_authorised_at        TIMESTAMPTZ  NULL,
    guardian_auth_note            VARCHAR(500) NULL,
    requested_by                  UUID         NULL,
    approved_by                   UUID         NULL,
    approved_at                   TIMESTAMPTZ  NULL,
    ended_by                      UUID         NULL,
    ended_at                      TIMESTAMPTZ  NULL,
    reason                        TEXT         NULL,
    end_reason                    TEXT         NULL,
    version                       BIGINT       NOT NULL DEFAULT 0,
    created_at                    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_boarding_allocations_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_boarding_allocations_status CHECK (status IN (
        'DRAFT',
        'PENDING_GUARDIAN_AUTH',
        'PENDING_APPROVAL',
        'APPROVED',
        'SCHEDULED',
        'ACTIVE',
        'TRANSFERRED',
        'ENDED',
        'REJECTED',
        'CANCELLED'
    )),
    CONSTRAINT chk_boarding_allocations_planned_dates
        CHECK (planned_end_date IS NULL OR effective_start_date <= planned_end_date),
    CONSTRAINT chk_boarding_allocations_actual_dates
        CHECK (actual_end_date IS NULL OR effective_start_date <= actual_end_date),
    CONSTRAINT fk_boarding_allocations_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_allocations_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_allocations_category FOREIGN KEY (organization_id, boarding_category_id)
        REFERENCES boarding_categories (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_allocations_building FOREIGN KEY (organization_id, branch_id, building_id)
        REFERENCES hostel_buildings (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_allocations_room FOREIGN KEY (organization_id, branch_id, room_id)
        REFERENCES hostel_rooms (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_allocations_bed FOREIGN KEY (organization_id, branch_id, bed_id)
        REFERENCES hostel_beds (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_allocations_requested_by FOREIGN KEY (organization_id, requested_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_allocations_approved_by FOREIGN KEY (organization_id, approved_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_allocations_ended_by FOREIGN KEY (organization_id, ended_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,

    -- Concurrency guard 1: a bed can never have overlapping APPROVED/SCHEDULED/ACTIVE allocations.
    CONSTRAINT ex_boarding_allocations_no_bed_overlap EXCLUDE USING gist (
        bed_id WITH =,
        daterange(
            effective_start_date,
            COALESCE(actual_end_date, planned_end_date, '9999-12-31'::date),
            '[)'
        ) WITH &&
    ) WHERE (status IN ('APPROVED', 'SCHEDULED', 'ACTIVE')),

    -- Concurrency guard 2: a student can never have overlapping APPROVED/SCHEDULED/ACTIVE allocations
    -- across any bed or branch within the organisation.
    CONSTRAINT ex_boarding_allocations_no_student_overlap EXCLUDE USING gist (
        organization_id WITH =,
        student_profile_id WITH =,
        daterange(
            effective_start_date,
            COALESCE(actual_end_date, planned_end_date, '9999-12-31'::date),
            '[)'
        ) WITH &&
    ) WHERE (status IN ('APPROVED', 'SCHEDULED', 'ACTIVE'))
);

CREATE INDEX idx_boarding_allocations_branch_status ON boarding_allocations (organization_id, branch_id, status);
CREATE INDEX idx_boarding_allocations_student ON boarding_allocations (organization_id, student_profile_id, effective_start_date DESC);
CREATE INDEX idx_boarding_allocations_bed ON boarding_allocations (organization_id, branch_id, bed_id, status);

-- ============================================================
-- 4. H2 — APPEND-ONLY ALLOCATION HISTORY & ATOMIC TRANSFERS
-- ============================================================

CREATE TABLE boarding_allocation_history (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id    UUID         NOT NULL,
    branch_id          UUID         NOT NULL,
    allocation_id      UUID         NOT NULL,
    student_profile_id UUID         NOT NULL,
    action             VARCHAR(32)  NOT NULL,
    from_status        VARCHAR(28)  NULL,
    to_status          VARCHAR(28)  NOT NULL,
    from_bed_id        UUID         NULL,
    to_bed_id          UUID         NULL,
    effective_date     DATE         NULL,
    reason             TEXT         NULL,
    actor_user_id      UUID         NULL,
    details            TEXT         NULL,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_boarding_alloc_hist_action CHECK (action IN (
        'CREATED',
        'SUBMITTED',
        'GUARDIAN_AUTHORISED',
        'APPROVED',
        'SCHEDULED',
        'ACTIVATED',
        'EXTENDED',
        'TRANSFERRED_OUT',
        'TRANSFERRED_IN',
        'ENDED',
        'REJECTED',
        'CANCELLED',
        'CORRECTED'
    )),
    CONSTRAINT fk_boarding_alloc_hist_alloc FOREIGN KEY (organization_id, branch_id, allocation_id)
        REFERENCES boarding_allocations (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_alloc_hist_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_alloc_hist_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_boarding_alloc_hist_alloc ON boarding_allocation_history (organization_id, allocation_id, created_at DESC);
CREATE INDEX idx_boarding_alloc_hist_student ON boarding_allocation_history (organization_id, student_profile_id, created_at DESC);

CREATE TRIGGER trg_boarding_allocation_history_append_only
    BEFORE UPDATE OR DELETE ON boarding_allocation_history
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

CREATE TABLE boarding_transfers (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id    UUID        NOT NULL,
    branch_id          UUID        NOT NULL,
    student_profile_id UUID        NOT NULL,
    from_allocation_id UUID        NOT NULL,
    to_allocation_id   UUID        NOT NULL,
    from_bed_id        UUID        NOT NULL,
    to_bed_id          UUID        NOT NULL,
    transfer_date      DATE        NOT NULL,
    reason             TEXT        NOT NULL,
    transferred_by     UUID        NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_boarding_transfers_diff_bed CHECK (from_bed_id <> to_bed_id),
    CONSTRAINT chk_boarding_transfers_diff_alloc CHECK (from_allocation_id <> to_allocation_id),
    CONSTRAINT chk_boarding_transfers_reason_not_blank CHECK (length(btrim(reason)) > 0),
    CONSTRAINT fk_boarding_transfers_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_transfers_from_alloc FOREIGN KEY (organization_id, branch_id, from_allocation_id)
        REFERENCES boarding_allocations (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_transfers_to_alloc FOREIGN KEY (organization_id, branch_id, to_allocation_id)
        REFERENCES boarding_allocations (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_transfers_from_bed FOREIGN KEY (organization_id, branch_id, from_bed_id)
        REFERENCES hostel_beds (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_transfers_to_bed FOREIGN KEY (organization_id, branch_id, to_bed_id)
        REFERENCES hostel_beds (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_boarding_transfers_actor FOREIGN KEY (organization_id, transferred_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_boarding_transfers_student ON boarding_transfers (organization_id, branch_id, student_profile_id, transfer_date DESC);

CREATE TRIGGER trg_boarding_transfers_append_only
    BEFORE UPDATE OR DELETE ON boarding_transfers
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

COMMIT;
