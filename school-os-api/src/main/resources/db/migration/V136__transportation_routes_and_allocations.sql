-- V136__transportation_routes_and_allocations.sql
--
-- Phase F — Transportation T2: Service Calendars, Routes, Immutable Route Revisions,
-- Ordered Route Stops, Schedules, and Effective-Dated Student Transport Allocations.
--
-- Strictly additive. Preserves all Phase E (V135) and Hostel (V133-V134) tables.
-- Reuses organizations, branches, users, student_profiles, transport_providers,
-- and S1 prevent_domain_history_mutation().
--
-- Explicitly excluded (deferred to T3-T6):
--   * Daily trips, dispatch, execution, and passenger manifests (T3)
--   * QR boarding/drop-off scans and manual exceptions (T3)
--   * GPS telemetry, live tracking, geofencing (T4 / D10)
--   * Safety incidents (T5)
--   * Finance billing/pricing (D9) and outbound notifications (D12)

BEGIN;

CREATE EXTENSION IF NOT EXISTS btree_gist;

-- ============================================================
-- 1. TRANSPORT SERVICE CALENDARS (configurable, no hardcoded defaults)
-- ============================================================

CREATE TABLE transport_service_calendars (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id       UUID         NOT NULL,
    code            VARCHAR(40)  NOT NULL,
    name            VARCHAR(150) NOT NULL,
    -- ISO weekday numbers: 1=Mon .. 7=Sun (explicitly configured per calendar)
    operating_days  SMALLINT[]   NOT NULL,
    effective_from  DATE         NOT NULL,
    effective_to    DATE         NULL,
    excluded_dates  JSONB        NOT NULL DEFAULT '[]'::jsonb,
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    notes           VARCHAR(500) NULL,
    created_by      UUID         NULL,
    updated_by      UUID         NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_tsc_code UNIQUE (organization_id, branch_id, code),
    CONSTRAINT uq_tsc_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_tscal_code_blank CHECK (length(btrim(code)) > 0),
    CONSTRAINT chk_tscal_name_blank CHECK (length(btrim(name)) > 0),
    CONSTRAINT chk_tscal_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_tscal_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT chk_tscal_operating_days CHECK (
        array_length(operating_days, 1) >= 1
        AND operating_days <@ ARRAY[1,2,3,4,5,6,7]::SMALLINT[]
    ),
    CONSTRAINT fk_tscal_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tscal_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tscal_updated_by FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_tscal_org_branch ON transport_service_calendars (organization_id, branch_id, status);

-- ============================================================
-- 2. ROUTES & IMMUTABLE REVISIONS (prepared for T3 trip references)
-- ============================================================

CREATE TABLE transport_routes (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id           UUID         NOT NULL,
    provider_id         UUID         NULL,
    code                VARCHAR(40)  NOT NULL,
    name                VARCHAR(160) NOT NULL,
    description         TEXT         NULL,
    direction_mode      VARCHAR(20)  NOT NULL DEFAULT 'ROUND_TRIP',
    seat_capacity       INT          NOT NULL,
    status              VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    current_revision_id UUID         NULL,
    version             BIGINT       NOT NULL DEFAULT 0,
    created_by          UUID         NULL,
    updated_by          UUID         NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_troute_code UNIQUE (organization_id, branch_id, code),
    CONSTRAINT uq_troute_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_troute_code_blank CHECK (length(btrim(code)) > 0),
    CONSTRAINT chk_troute_name_blank CHECK (length(btrim(name)) > 0),
    CONSTRAINT chk_troute_dir_mode CHECK (direction_mode IN ('ROUND_TRIP', 'AM_ONLY', 'PM_ONLY')),
    CONSTRAINT chk_troute_capacity CHECK (seat_capacity > 0),
    CONSTRAINT chk_troute_status CHECK (status IN ('DRAFT', 'ACTIVE', 'SUSPENDED', 'RETIRED')),
    CONSTRAINT fk_troute_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_troute_provider FOREIGN KEY (organization_id, provider_id)
        REFERENCES transport_providers (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_troute_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_troute_updated_by FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_troute_org_branch ON transport_routes (organization_id, branch_id, status);

CREATE TABLE transport_route_revisions (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id      UUID         NOT NULL,
    branch_id            UUID         NOT NULL,
    route_id             UUID         NOT NULL,
    revision_number      INT          NOT NULL,
    label                VARCHAR(120) NULL,
    summary_notes        VARCHAR(500) NULL,
    seat_capacity        INT          NOT NULL,
    effective_from       DATE         NOT NULL,
    effective_to         DATE         NULL,
    status               VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    -- T3 trip-reference lock hook (no trip table created in Phase F)
    is_locked_by_trip    BOOLEAN      NOT NULL DEFAULT FALSE,
    trip_reference_count INT          NOT NULL DEFAULT 0,
    published_by         UUID         NULL,
    published_at         TIMESTAMPTZ  NULL,
    created_by           UUID         NULL,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_trr_number UNIQUE (organization_id, branch_id, route_id, revision_number),
    CONSTRAINT uq_trr_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_trr_number CHECK (revision_number > 0),
    CONSTRAINT chk_trr_capacity CHECK (seat_capacity > 0),
    CONSTRAINT chk_trr_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT chk_trr_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'SUPERSEDED', 'ARCHIVED')),
    CONSTRAINT chk_trr_trip_ref_count CHECK (trip_reference_count >= 0),
    CONSTRAINT chk_trr_lock_consistent CHECK (trip_reference_count = 0 OR is_locked_by_trip = TRUE),
    CONSTRAINT fk_trr_route FOREIGN KEY (organization_id, branch_id, route_id)
        REFERENCES transport_routes (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_trr_published_by FOREIGN KEY (organization_id, published_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_trr_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_trr_route ON transport_route_revisions (organization_id, branch_id, route_id, revision_number DESC);

-- Prevent mutating structural fields or deleting a revision once referenced by a trip.
-- Only status transition PUBLISHED -> SUPERSEDED/ARCHIVED, effective_to closing, or
-- incrementing trip_reference_count is allowed after locking.
CREATE OR REPLACE FUNCTION prevent_locked_route_revision_mutation()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF OLD.is_locked_by_trip OR OLD.trip_reference_count > 0 OR OLD.status <> 'DRAFT' THEN
            RAISE EXCEPTION 'Route revision % is immutable and cannot be deleted', OLD.id
                USING ERRCODE = '55000';
        END IF;
        RETURN OLD;
    END IF;

    IF OLD.is_locked_by_trip OR OLD.trip_reference_count > 0 THEN
        IF NEW.route_id IS DISTINCT FROM OLD.route_id
           OR NEW.revision_number IS DISTINCT FROM OLD.revision_number
           OR NEW.seat_capacity IS DISTINCT FROM OLD.seat_capacity
           OR NEW.effective_from IS DISTINCT FROM OLD.effective_from
           OR NEW.label IS DISTINCT FROM OLD.label
           OR NEW.is_locked_by_trip = FALSE
           OR NEW.trip_reference_count < OLD.trip_reference_count THEN
            RAISE EXCEPTION 'Route revision % is referenced by trips and its definition cannot be mutated', OLD.id
                USING ERRCODE = '55000';
        END IF;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_route_revision_immutable
    BEFORE UPDATE OR DELETE ON transport_route_revisions
    FOR EACH ROW EXECUTE FUNCTION prevent_locked_route_revision_mutation();

-- ============================================================
-- 3. ORDERED ROUTE STOPS (immutable once parent revision is locked)
-- ============================================================

CREATE TABLE transport_route_stops (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id   UUID           NOT NULL,
    branch_id         UUID           NOT NULL,
    route_revision_id UUID           NOT NULL,
    stop_sequence     INT            NOT NULL,
    stop_code         VARCHAR(40)    NOT NULL,
    stop_name         VARCHAR(160)   NOT NULL,
    location_label    VARCHAR(250)   NULL,
    address           VARCHAR(400)   NULL,
    latitude          NUMERIC(9, 6)  NULL,
    longitude         NUMERIC(9, 6)  NULL,
    pickup_eligible   BOOLEAN        NOT NULL DEFAULT TRUE,
    dropoff_eligible  BOOLEAN        NOT NULL DEFAULT TRUE,
    planned_am_time   TIME           NULL,
    planned_pm_time   TIME           NULL,
    is_active         BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_trs_sequence UNIQUE (organization_id, branch_id, route_revision_id, stop_sequence),
    CONSTRAINT uq_trs_code UNIQUE (organization_id, branch_id, route_revision_id, stop_code),
    CONSTRAINT uq_trs_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_trs_seq CHECK (stop_sequence > 0),
    CONSTRAINT chk_trs_code_blank CHECK (length(btrim(stop_code)) > 0),
    CONSTRAINT chk_trs_name_blank CHECK (length(btrim(stop_name)) > 0),
    CONSTRAINT chk_trs_eligibility CHECK (pickup_eligible OR dropoff_eligible),
    CONSTRAINT chk_trs_lat CHECK (latitude IS NULL OR (latitude >= -90 AND latitude <= 90)),
    CONSTRAINT chk_trs_lon CHECK (longitude IS NULL OR (longitude >= -180 AND longitude <= 180)),
    CONSTRAINT fk_trs_revision FOREIGN KEY (organization_id, branch_id, route_revision_id)
        REFERENCES transport_route_revisions (organization_id, branch_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_trs_revision_seq ON transport_route_stops (organization_id, branch_id, route_revision_id, stop_sequence);

CREATE OR REPLACE FUNCTION prevent_locked_route_stop_mutation()
RETURNS TRIGGER AS $$
DECLARE
    v_locked BOOLEAN;
    v_rev_id UUID;
BEGIN
    v_rev_id := CASE WHEN TG_OP = 'DELETE' THEN OLD.route_revision_id ELSE NEW.route_revision_id END;
    SELECT is_locked_by_trip OR trip_reference_count > 0
      INTO v_locked
      FROM transport_route_revisions
     WHERE id = v_rev_id;

    IF COALESCE(v_locked, FALSE) THEN
        RAISE EXCEPTION 'Stops on trip-referenced route revision % cannot be modified or deleted', v_rev_id
            USING ERRCODE = '55000';
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_route_stop_immutable
    BEFORE INSERT OR UPDATE OR DELETE ON transport_route_stops
    FOR EACH ROW EXECUTE FUNCTION prevent_locked_route_stop_mutation();

-- ============================================================
-- 4. ROUTE SCHEDULES (linked to service calendar & revision)
-- ============================================================

CREATE TABLE transport_route_schedules (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID        NOT NULL,
    branch_id           UUID        NOT NULL,
    route_id            UUID        NOT NULL,
    route_revision_id   UUID        NOT NULL,
    service_calendar_id UUID        NOT NULL,
    direction           VARCHAR(8)  NOT NULL,
    planned_start_time  TIME        NOT NULL,
    planned_end_time    TIME        NOT NULL,
    effective_from      DATE        NOT NULL,
    effective_to        DATE        NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    notes               VARCHAR(400) NULL,
    created_by          UUID        NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_trsched_dir CHECK (direction IN ('AM', 'PM')),
    CONSTRAINT chk_trsched_times CHECK (planned_start_time < planned_end_time),
    CONSTRAINT chk_trsched_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT chk_trsched_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'ENDED')),
    CONSTRAINT fk_trsched_route FOREIGN KEY (organization_id, branch_id, route_id)
        REFERENCES transport_routes (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_trsched_rev FOREIGN KEY (organization_id, branch_id, route_revision_id)
        REFERENCES transport_route_revisions (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_trsched_cal FOREIGN KEY (organization_id, branch_id, service_calendar_id)
        REFERENCES transport_service_calendars (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_trsched_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    -- Prevent overlapping active schedules for the same route & direction
    CONSTRAINT ex_trsched_route_dir_no_overlap EXCLUDE USING gist (
        organization_id WITH =,
        branch_id WITH =,
        route_id WITH =,
        direction WITH =,
        daterange(effective_from, COALESCE(effective_to, 'infinity'::date), '[]') WITH &&
    ) WHERE (status = 'ACTIVE')
);

CREATE INDEX idx_trsched_route ON transport_route_schedules (organization_id, branch_id, route_id, direction, status);

CREATE TABLE transport_route_history (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id   UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id         UUID         NOT NULL,
    route_id          UUID         NOT NULL,
    route_revision_id UUID         NULL,
    event_type        VARCHAR(40)  NOT NULL,
    from_status       VARCHAR(24)  NULL,
    to_status         VARCHAR(24)  NULL,
    summary           VARCHAR(500) NOT NULL,
    actor_user_id     UUID         NULL,
    recorded_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_trh_route FOREIGN KEY (organization_id, branch_id, route_id)
        REFERENCES transport_routes (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_trh_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE TRIGGER trg_transport_route_history_append_only
    BEFORE UPDATE OR DELETE ON transport_route_history
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

-- ============================================================
-- 5. STUDENT TRANSPORTATION ALLOCATIONS (AM/PM independent legs)
-- ============================================================

CREATE TABLE transport_student_allocations (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id           UUID         NOT NULL,
    provider_id         UUID         NULL,
    -- Groups AM + PM legs of a round-trip arrangement (may use different routes/stops/days)
    allocation_group_id UUID         NOT NULL,
    student_profile_id  UUID         NOT NULL,
    route_id            UUID         NOT NULL,
    route_revision_id   UUID         NOT NULL,
    direction           VARCHAR(8)   NOT NULL,
    service_pattern     VARCHAR(16)  NOT NULL,
    pickup_stop_id      UUID         NULL,
    dropoff_stop_id     UUID         NULL,
    service_days        SMALLINT[]   NOT NULL,
    effective_from      DATE         NOT NULL,
    effective_to        DATE         NULL,
    is_temporary        BOOLEAN      NOT NULL DEFAULT FALSE,
    override_reason     VARCHAR(400) NULL,
    status              VARCHAR(24)  NOT NULL DEFAULT 'PENDING_APPROVAL',
    requested_by_source VARCHAR(20)  NOT NULL DEFAULT 'STAFF',
    requested_by        UUID         NULL,
    approved_by         UUID         NULL,
    approved_at         TIMESTAMPTZ  NULL,
    decision_notes      VARCHAR(400) NULL,
    idempotency_key     VARCHAR(128) NULL,
    version             BIGINT       NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_tsalloc_scope UNIQUE (organization_id, branch_id, id),
    CONSTRAINT chk_tsalloc_dir CHECK (direction IN ('AM', 'PM')),
    CONSTRAINT chk_tsalloc_pattern CHECK (service_pattern IN ('ROUND_TRIP', 'AM_ONLY', 'PM_ONLY', 'ONE_WAY')),
    CONSTRAINT chk_tsalloc_stop_present CHECK (pickup_stop_id IS NOT NULL OR dropoff_stop_id IS NOT NULL),
    CONSTRAINT chk_tsalloc_days CHECK (
        array_length(service_days, 1) >= 1
        AND service_days <@ ARRAY[1,2,3,4,5,6,7]::SMALLINT[]
    ),
    CONSTRAINT chk_tsalloc_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT chk_tsalloc_temp_end CHECK (NOT is_temporary OR (effective_to IS NOT NULL AND override_reason IS NOT NULL)),
    CONSTRAINT chk_tsalloc_status CHECK (status IN (
        'PENDING_APPROVAL', 'APPROVED', 'ACTIVE', 'REJECTED', 'CANCELLED', 'EXPIRED', 'ENDED'
    )),
    CONSTRAINT chk_tsalloc_req_source CHECK (requested_by_source IN ('STAFF', 'PARENT_REQUEST')),
    CONSTRAINT fk_tsalloc_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsalloc_provider FOREIGN KEY (organization_id, provider_id)
        REFERENCES transport_providers (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsalloc_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsalloc_route FOREIGN KEY (organization_id, branch_id, route_id)
        REFERENCES transport_routes (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsalloc_rev FOREIGN KEY (organization_id, branch_id, route_revision_id)
        REFERENCES transport_route_revisions (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsalloc_pickup_stop FOREIGN KEY (organization_id, branch_id, pickup_stop_id)
        REFERENCES transport_route_stops (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsalloc_dropoff_stop FOREIGN KEY (organization_id, branch_id, dropoff_stop_id)
        REFERENCES transport_route_stops (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsalloc_req_by FOREIGN KEY (organization_id, requested_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsalloc_app_by FOREIGN KEY (organization_id, approved_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    -- Prevent overlapping non-temporary APPROVED/ACTIVE legs for the same student & direction
    CONSTRAINT ex_tsalloc_student_dir_no_overlap EXCLUDE USING gist (
        organization_id WITH =,
        student_profile_id WITH =,
        direction WITH =,
        daterange(effective_from, COALESCE(effective_to, 'infinity'::date), '[]') WITH &&
    ) WHERE (status IN ('APPROVED', 'ACTIVE') AND is_temporary = FALSE)
);

CREATE INDEX idx_tsalloc_route_cap
    ON transport_student_allocations (organization_id, branch_id, route_id, direction, status, effective_from, effective_to);
CREATE INDEX idx_tsalloc_student
    ON transport_student_allocations (organization_id, student_profile_id, status);
CREATE INDEX idx_tsalloc_group
    ON transport_student_allocations (organization_id, allocation_group_id);

CREATE TABLE transport_allocation_history (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id       UUID         NOT NULL,
    allocation_id   UUID         NOT NULL,
    event_type      VARCHAR(40)  NOT NULL,
    from_status     VARCHAR(24)  NULL,
    to_status       VARCHAR(24)  NULL,
    summary         VARCHAR(500) NOT NULL,
    actor_user_id   UUID         NULL,
    recorded_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_tah_alloc FOREIGN KEY (organization_id, branch_id, allocation_id)
        REFERENCES transport_student_allocations (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tah_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE TRIGGER trg_transport_allocation_history_append_only
    BEFORE UPDATE OR DELETE ON transport_allocation_history
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

COMMIT;
