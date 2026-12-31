-- V135__transportation_foundation.sql
--
-- Phase E — Transportation Foundation (T1).
-- Strictly additive. Reuses organizations, branches, users, restricted_attachments,
-- and S1 prevent_domain_history_mutation() trigger.
--
-- Scope:
--   A. Transport providers (school-owned & contracted), branch links, contracts (no billing/pricing — D9).
--   B. Fleet vehicles, effective-dated vehicle assignments, documents, inspections, maintenance.
--   C. Individual driver/attendant operational profiles linked to School OS users, credentials, access logs.
--   D. Effective-dated staff assignments with overlap protection and append-only history.
--   E. Provider-independent GPS device metadata & vehicle-device bindings ONLY (no telemetry ingestion — D10/T4).
--
-- Excluded from Phase E (deferred to later phases):
--   * Routes, stops, schedules (T2)
--   * Student transport allocations (T2)
--   * Trips, manifests, QR/manual passenger events (T3)
--   * GPS telemetry samples, live tracking, vendor adapters, reporting intervals (T4 / D10)
--   * Parent portal views, notifications, Finance pricing/billing (T6 / D9 / D12)
--   * Mobile Transportation workflows (T3/T4)

BEGIN;

CREATE EXTENSION IF NOT EXISTS btree_gist;

-- Allow isolated provider/contract documents in restricted_attachments
ALTER TABLE restricted_attachments
    DROP CONSTRAINT IF EXISTS chk_restricted_attachments_domain;

ALTER TABLE restricted_attachments
    ADD CONSTRAINT chk_restricted_attachments_domain CHECK (domain IN (
        'HOSTEL_WELFARE',
        'HOSTEL_DIETARY',
        'TRANSPORT_STAFF_CREDENTIAL',
        'TRANSPORT_VEHICLE_DOC',
        'TRANSPORT_INCIDENT',
        'TRANSPORT_PROVIDER_DOC'
    ));

-- ============================================================
-- 1. PROVIDERS, BRANCH LINKS & CONTRACTS (NO PRICING / D9)
-- ============================================================

CREATE TABLE transport_providers (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id   UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    code              VARCHAR(40)  NOT NULL,
    name              VARCHAR(180) NOT NULL,
    ownership_mode    VARCHAR(24)  NOT NULL,
    status            VARCHAR(24)  NOT NULL DEFAULT 'ACTIVE',
    contact_name      VARCHAR(150) NULL,
    contact_email     VARCHAR(180) NULL,
    contact_phone     VARCHAR(60)  NULL,
    address           VARCHAR(400) NULL,
    registration_ref  VARCHAR(100) NULL,
    notes             TEXT         NULL,
    created_by        UUID         NULL,
    updated_by        UUID         NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_transport_providers_code UNIQUE (organization_id, code),
    CONSTRAINT uq_transport_providers_org_id UNIQUE (organization_id, id),
    CONSTRAINT chk_transport_providers_code_blank CHECK (length(btrim(code)) > 0),
    CONSTRAINT chk_transport_providers_name_blank CHECK (length(btrim(name)) > 0),
    CONSTRAINT chk_transport_providers_mode CHECK (ownership_mode IN ('SCHOOL_OWNED', 'CONTRACTED')),
    CONSTRAINT chk_transport_providers_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE', 'ENDED')),
    CONSTRAINT fk_transport_providers_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_transport_providers_updated_by FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_transport_providers_org_status ON transport_providers (organization_id, status, ownership_mode);

CREATE TABLE transport_provider_branches (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID        NOT NULL,
    branch_id       UUID        NOT NULL,
    provider_id     UUID        NOT NULL,
    status          VARCHAR(24) NOT NULL DEFAULT 'ACTIVE',
    effective_from  DATE        NOT NULL DEFAULT CURRENT_DATE,
    effective_to    DATE        NULL,
    notes           VARCHAR(500) NULL,
    created_by      UUID        NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_tpb_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'ENDED')),
    CONSTRAINT chk_tpb_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT fk_tpb_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tpb_provider FOREIGN KEY (organization_id, provider_id)
        REFERENCES transport_providers (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tpb_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT ex_tpb_no_overlap EXCLUDE USING gist (
        organization_id WITH =,
        branch_id WITH =,
        provider_id WITH =,
        daterange(effective_from, COALESCE(effective_to, 'infinity'::date), '[]') WITH &&
    ) WHERE (status = 'ACTIVE')
);

CREATE INDEX idx_tpb_branch_provider ON transport_provider_branches (organization_id, branch_id, provider_id, status);

CREATE TABLE transport_provider_contracts (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id      UUID         NOT NULL,
    branch_id            UUID         NULL,
    provider_id          UUID         NOT NULL,
    contract_reference   VARCHAR(80)  NOT NULL,
    title                VARCHAR(200) NOT NULL,
    status               VARCHAR(24)  NOT NULL DEFAULT 'DRAFT',
    effective_from       DATE         NOT NULL,
    effective_to         DATE         NULL,
    renewal_date         DATE         NULL,
    renewal_notice_days  INT          NULL,
    service_scope_notes  TEXT         NULL,
    document_attachment_id UUID       NULL,
    created_by           UUID         NULL,
    updated_by           UUID         NULL,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_tpc_reference UNIQUE (organization_id, provider_id, contract_reference),
    CONSTRAINT chk_tpc_ref_blank CHECK (length(btrim(contract_reference)) > 0),
    CONSTRAINT chk_tpc_title_blank CHECK (length(btrim(title)) > 0),
    CONSTRAINT chk_tpc_status CHECK (status IN ('DRAFT', 'ACTIVE', 'SUSPENDED', 'EXPIRED', 'TERMINATED')),
    CONSTRAINT chk_tpc_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT chk_tpc_notice_days CHECK (renewal_notice_days IS NULL OR renewal_notice_days >= 0),
    CONSTRAINT fk_tpc_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tpc_provider FOREIGN KEY (organization_id, provider_id)
        REFERENCES transport_providers (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tpc_attachment FOREIGN KEY (organization_id, document_attachment_id)
        REFERENCES restricted_attachments (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tpc_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tpc_updated_by FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_tpc_provider_status ON transport_provider_contracts (organization_id, provider_id, status);

CREATE TABLE transport_provider_history (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id       UUID         NULL,
    provider_id     UUID         NOT NULL,
    contract_id     UUID         NULL,
    event_type      VARCHAR(40)  NOT NULL,
    from_status     VARCHAR(24)  NULL,
    to_status       VARCHAR(24)  NULL,
    summary         VARCHAR(500) NOT NULL,
    actor_user_id   UUID         NULL,
    recorded_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_tph_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tph_provider FOREIGN KEY (organization_id, provider_id)
        REFERENCES transport_providers (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tph_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_tph_provider_time ON transport_provider_history (organization_id, provider_id, recorded_at DESC);

CREATE TRIGGER trg_transport_provider_history_append_only
    BEFORE UPDATE OR DELETE ON transport_provider_history
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

-- ============================================================
-- 2. FLEET, VEHICLES, DOCUMENTS, INSPECTIONS & MAINTENANCE
-- ============================================================

CREATE TABLE transport_vehicles (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    home_branch_id      UUID         NOT NULL,
    ownership_type      VARCHAR(24)  NOT NULL,
    provider_id         UUID         NULL,
    registration_number VARCHAR(60)  NOT NULL,
    fleet_code          VARCHAR(40)  NULL,
    vin_or_chassis      VARCHAR(80)  NULL,
    make                VARCHAR(80)  NULL,
    model               VARCHAR(80)  NULL,
    model_year          INT          NULL,
    vehicle_type        VARCHAR(24)  NOT NULL DEFAULT 'BUS',
    seating_capacity    INT          NOT NULL,
    accessible          BOOLEAN      NOT NULL DEFAULT FALSE,
    fuel_type           VARCHAR(24)  NULL,
    status              VARCHAR(24)  NOT NULL DEFAULT 'ACTIVE',
    notes               TEXT         NULL,
    version             BIGINT       NOT NULL DEFAULT 0,
    created_by          UUID         NULL,
    updated_by          UUID         NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_transport_vehicles_reg UNIQUE (organization_id, registration_number),
    CONSTRAINT uq_transport_vehicles_org_id UNIQUE (organization_id, id),
    CONSTRAINT chk_tv_reg_blank CHECK (length(btrim(registration_number)) > 0),
    CONSTRAINT chk_tv_ownership CHECK (ownership_type IN ('SCHOOL_OWNED', 'PROVIDER_OWNED')),
    CONSTRAINT chk_tv_provider_required CHECK (
        ownership_type <> 'PROVIDER_OWNED' OR provider_id IS NOT NULL
    ),
    CONSTRAINT chk_tv_type CHECK (vehicle_type IN ('BUS', 'MINIBUS', 'COASTER', 'VAN', 'CAR', 'ACCESSIBLE_VAN', 'OTHER')),
    CONSTRAINT chk_tv_capacity CHECK (seating_capacity > 0),
    CONSTRAINT chk_tv_year CHECK (model_year IS NULL OR (model_year >= 1950 AND model_year <= 2100)),
    CONSTRAINT chk_tv_fuel CHECK (fuel_type IS NULL OR fuel_type IN ('PETROL', 'DIESEL', 'ELECTRIC', 'HYBRID', 'CNG', 'OTHER')),
    CONSTRAINT chk_tv_status CHECK (status IN ('ACTIVE', 'MAINTENANCE', 'OUT_OF_SERVICE', 'RETIRED')),
    CONSTRAINT fk_tv_branch FOREIGN KEY (organization_id, home_branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tv_provider FOREIGN KEY (organization_id, provider_id)
        REFERENCES transport_providers (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tv_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tv_updated_by FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_transport_vehicles_scope ON transport_vehicles (organization_id, home_branch_id, status);
CREATE INDEX idx_transport_vehicles_provider ON transport_vehicles (organization_id, provider_id);

CREATE TABLE transport_vehicle_assignments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL,
    branch_id       UUID         NOT NULL,
    provider_id     UUID         NULL,
    vehicle_id      UUID         NOT NULL,
    status          VARCHAR(24)  NOT NULL DEFAULT 'ACTIVE',
    effective_from  DATE         NOT NULL,
    effective_to    DATE         NULL,
    reason          VARCHAR(400) NULL,
    assigned_by     UUID         NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_tva_status CHECK (status IN ('ACTIVE', 'ENDED', 'CANCELLED')),
    CONSTRAINT chk_tva_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT fk_tva_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tva_provider FOREIGN KEY (organization_id, provider_id)
        REFERENCES transport_providers (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tva_vehicle FOREIGN KEY (organization_id, vehicle_id)
        REFERENCES transport_vehicles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tva_assigned_by FOREIGN KEY (organization_id, assigned_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT ex_tva_vehicle_no_overlap EXCLUDE USING gist (
        organization_id WITH =,
        vehicle_id WITH =,
        daterange(effective_from, COALESCE(effective_to, 'infinity'::date), '[]') WITH &&
    ) WHERE (status = 'ACTIVE')
);

CREATE INDEX idx_tva_branch_vehicle ON transport_vehicle_assignments (organization_id, branch_id, vehicle_id, status);

CREATE TABLE transport_vehicle_documents (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID         NOT NULL,
    branch_id           UUID         NOT NULL,
    vehicle_id          UUID         NOT NULL,
    doc_type            VARCHAR(40)  NOT NULL,
    document_number     VARCHAR(100) NULL,
    issuing_authority   VARCHAR(150) NULL,
    issued_date         DATE         NULL,
    expiry_date         DATE         NULL,
    verification_status VARCHAR(24)  NOT NULL DEFAULT 'PENDING',
    attachment_id       UUID         NULL,
    notes               VARCHAR(500) NULL,
    verified_by         UUID         NULL,
    verified_at         TIMESTAMPTZ  NULL,
    created_by          UUID         NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_tvd_type CHECK (doc_type IN ('INSURANCE', 'ROADWORTHINESS', 'PERMIT', 'REGISTRATION', 'EMISSIONS', 'OTHER')),
    CONSTRAINT chk_tvd_verification CHECK (verification_status IN ('PENDING', 'VERIFIED', 'EXPIRED', 'REJECTED')),
    CONSTRAINT chk_tvd_dates CHECK (issued_date IS NULL OR expiry_date IS NULL OR issued_date <= expiry_date),
    CONSTRAINT fk_tvd_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvd_vehicle FOREIGN KEY (organization_id, vehicle_id)
        REFERENCES transport_vehicles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvd_attachment FOREIGN KEY (organization_id, attachment_id)
        REFERENCES restricted_attachments (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvd_verified_by FOREIGN KEY (organization_id, verified_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvd_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_tvd_vehicle_expiry ON transport_vehicle_documents (organization_id, vehicle_id, expiry_date);

CREATE TABLE transport_vehicle_inspections (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id   UUID         NOT NULL,
    branch_id         UUID         NOT NULL,
    vehicle_id        UUID         NOT NULL,
    inspection_type   VARCHAR(32)  NOT NULL,
    result            VARCHAR(24)  NOT NULL,
    inspected_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    inspector_user_id UUID         NULL,
    odometer_km       INT          NULL,
    next_due_date     DATE         NULL,
    blocks_operation  BOOLEAN      NOT NULL DEFAULT FALSE,
    findings          TEXT         NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_tvi_type CHECK (inspection_type IN ('PRE_TRIP', 'PERIODIC', 'ROADWORTHINESS', 'SAFETY_AUDIT', 'POST_MAINTENANCE')),
    CONSTRAINT chk_tvi_result CHECK (result IN ('PASS', 'PASS_WITH_ADVISORY', 'FAIL')),
    CONSTRAINT chk_tvi_odometer CHECK (odometer_km IS NULL OR odometer_km >= 0),
    CONSTRAINT fk_tvi_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvi_vehicle FOREIGN KEY (organization_id, vehicle_id)
        REFERENCES transport_vehicles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvi_inspector FOREIGN KEY (organization_id, inspector_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_tvi_vehicle_time ON transport_vehicle_inspections (organization_id, vehicle_id, inspected_at DESC);

CREATE TABLE transport_vehicle_maintenance_records (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id  UUID         NOT NULL,
    branch_id        UUID         NOT NULL,
    vehicle_id       UUID         NOT NULL,
    maintenance_type VARCHAR(32)  NOT NULL,
    severity         VARCHAR(16)  NOT NULL DEFAULT 'MEDIUM',
    status           VARCHAR(24)  NOT NULL DEFAULT 'REPORTED',
    blocks_operation BOOLEAN      NOT NULL DEFAULT FALSE,
    cleared_for_use  BOOLEAN      NOT NULL DEFAULT FALSE,
    summary          VARCHAR(400) NOT NULL,
    details          TEXT         NULL,
    scheduled_date   DATE         NULL,
    completed_at     TIMESTAMPTZ  NULL,
    resolution_notes TEXT         NULL,
    reported_by      UUID         NULL,
    cleared_by       UUID         NULL,
    cleared_at       TIMESTAMPTZ  NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_tvm_type CHECK (maintenance_type IN ('PREVENTIVE', 'CORRECTIVE', 'BREAKDOWN_REPAIR', 'INSPECTION_FOLLOWUP', 'RECALL')),
    CONSTRAINT chk_tvm_severity CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_tvm_status CHECK (status IN ('REPORTED', 'SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT chk_tvm_summary_blank CHECK (length(btrim(summary)) > 0),
    CONSTRAINT fk_tvm_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvm_vehicle FOREIGN KEY (organization_id, vehicle_id)
        REFERENCES transport_vehicles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvm_reported_by FOREIGN KEY (organization_id, reported_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvm_cleared_by FOREIGN KEY (organization_id, cleared_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_tvm_vehicle_status ON transport_vehicle_maintenance_records (organization_id, vehicle_id, status);

CREATE TABLE transport_vehicle_history (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id       UUID         NULL,
    vehicle_id      UUID         NOT NULL,
    event_type      VARCHAR(40)  NOT NULL,
    from_status     VARCHAR(24)  NULL,
    to_status       VARCHAR(24)  NULL,
    summary         VARCHAR(500) NOT NULL,
    actor_user_id   UUID         NULL,
    recorded_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_tvh_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvh_vehicle FOREIGN KEY (organization_id, vehicle_id)
        REFERENCES transport_vehicles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvh_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_tvh_vehicle_time ON transport_vehicle_history (organization_id, vehicle_id, recorded_at DESC);

CREATE TRIGGER trg_transport_vehicle_history_append_only
    BEFORE UPDATE OR DELETE ON transport_vehicle_history
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

-- ============================================================
-- 3. INDIVIDUAL DRIVERS & ATTENDANTS (NO SHARED ACCOUNTS)
-- ============================================================

CREATE TABLE transport_staff_profiles (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id         UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    user_id                 UUID         NOT NULL,
    home_branch_id          UUID         NOT NULL,
    staff_role_type         VARCHAR(32)  NOT NULL,
    employment_type         VARCHAR(24)  NOT NULL,
    provider_id             UUID         NULL,
    status                  VARCHAR(24)  NOT NULL DEFAULT 'ACTIVE',
    employee_reference      VARCHAR(60)  NULL,
    emergency_contact_name  VARCHAR(150) NULL,
    emergency_contact_phone VARCHAR(60)  NULL,
    notes                   TEXT         NULL,
    created_by              UUID         NULL,
    updated_by              UUID         NULL,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_tsp_user UNIQUE (organization_id, user_id),
    CONSTRAINT uq_tsp_org_id UNIQUE (organization_id, id),
    CONSTRAINT chk_tsp_role_type CHECK (staff_role_type IN ('DRIVER', 'ATTENDANT', 'DUAL_DRIVER_ATTENDANT')),
    CONSTRAINT chk_tsp_employment CHECK (employment_type IN ('SCHOOL_EMPLOYED', 'CONTRACTED')),
    CONSTRAINT chk_tsp_contracted_provider CHECK (
        employment_type <> 'CONTRACTED' OR provider_id IS NOT NULL
    ),
    CONSTRAINT chk_tsp_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'INACTIVE', 'TERMINATED')),
    CONSTRAINT fk_tsp_user FOREIGN KEY (organization_id, user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsp_branch FOREIGN KEY (organization_id, home_branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsp_provider FOREIGN KEY (organization_id, provider_id)
        REFERENCES transport_providers (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsp_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsp_updated_by FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_tsp_scope ON transport_staff_profiles (organization_id, home_branch_id, status, staff_role_type);
CREATE INDEX idx_tsp_provider ON transport_staff_profiles (organization_id, provider_id);

CREATE TABLE transport_staff_credentials (
    id                       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id          UUID         NOT NULL,
    staff_profile_id         UUID         NOT NULL,
    credential_type          VARCHAR(40)  NOT NULL,
    issuing_jurisdiction     VARCHAR(120) NULL,
    credential_number_masked VARCHAR(60)  NULL,
    issued_date              DATE         NULL,
    expiry_date              DATE         NULL,
    is_mandatory             BOOLEAN      NOT NULL DEFAULT TRUE,
    verification_status      VARCHAR(24)  NOT NULL DEFAULT 'PENDING',
    attachment_id            UUID         NULL,
    verified_by              UUID         NULL,
    verified_at              TIMESTAMPTZ  NULL,
    verification_notes       VARCHAR(400) NULL,
    created_by               UUID         NULL,
    created_at               TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at               TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_tsc_type CHECK (credential_type IN (
        'DRIVERS_LICENCE', 'PSV_PERMIT', 'MEDICAL_CLEARANCE',
        'BACKGROUND_CHECK', 'FIRST_AID', 'DEFENSIVE_DRIVING', 'OTHER'
    )),
    CONSTRAINT chk_tsc_status CHECK (verification_status IN ('PENDING', 'VERIFIED', 'EXPIRED', 'REJECTED', 'REVOKED')),
    CONSTRAINT chk_tsc_dates CHECK (issued_date IS NULL OR expiry_date IS NULL OR issued_date <= expiry_date),
    CONSTRAINT fk_tsc_staff FOREIGN KEY (organization_id, staff_profile_id)
        REFERENCES transport_staff_profiles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsc_attachment FOREIGN KEY (organization_id, attachment_id)
        REFERENCES restricted_attachments (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsc_verified_by FOREIGN KEY (organization_id, verified_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsc_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_tsc_staff_expiry ON transport_staff_credentials (organization_id, staff_profile_id, expiry_date);

CREATE TABLE transport_staff_access_logs (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id  UUID        NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id        UUID        NULL,
    staff_profile_id UUID        NULL,
    actor_user_id    UUID        NULL,
    action           VARCHAR(32) NOT NULL,
    outcome          VARCHAR(20) NOT NULL,
    recorded_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_tsal_action CHECK (action IN (
        'VIEW_CREDENTIALS', 'MANAGE_CREDENTIAL', 'UPLOAD_DOC', 'LIST_DOCS', 'DOWNLOAD_DOC', 'DENIED'
    )),
    CONSTRAINT chk_tsal_outcome CHECK (outcome IN ('ALLOWED', 'DENIED')),
    CONSTRAINT fk_tsal_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsal_staff FOREIGN KEY (organization_id, staff_profile_id)
        REFERENCES transport_staff_profiles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsal_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_tsal_org_time ON transport_staff_access_logs (organization_id, recorded_at DESC);

CREATE TRIGGER trg_transport_staff_access_logs_append_only
    BEFORE UPDATE OR DELETE ON transport_staff_access_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

CREATE TABLE transport_staff_history (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id  UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id        UUID         NULL,
    staff_profile_id UUID         NOT NULL,
    event_type       VARCHAR(40)  NOT NULL,
    from_status      VARCHAR(24)  NULL,
    to_status        VARCHAR(24)  NULL,
    summary          VARCHAR(500) NOT NULL,
    actor_user_id    UUID         NULL,
    recorded_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_tsh_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsh_staff FOREIGN KEY (organization_id, staff_profile_id)
        REFERENCES transport_staff_profiles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsh_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE TRIGGER trg_transport_staff_history_append_only
    BEFORE UPDATE OR DELETE ON transport_staff_history
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

-- ============================================================
-- 4. EFFECTIVE-DATED STAFF ASSIGNMENTS (OVERLAP-PROTECTED)
-- ============================================================

CREATE TABLE transport_staff_assignments (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id  UUID         NOT NULL,
    branch_id        UUID         NOT NULL,
    provider_id      UUID         NULL,
    staff_profile_id UUID         NOT NULL,
    vehicle_id       UUID         NULL,
    assignment_role  VARCHAR(28)  NOT NULL,
    is_temporary     BOOLEAN      NOT NULL DEFAULT FALSE,
    status           VARCHAR(24)  NOT NULL DEFAULT 'ACTIVE',
    effective_from   DATE         NOT NULL,
    effective_to     DATE         NULL,
    reason           VARCHAR(400) NULL,
    assigned_by      UUID         NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_tsa_org_id UNIQUE (organization_id, id),
    CONSTRAINT chk_tsa_role CHECK (assignment_role IN ('PRIMARY_DRIVER', 'RELIEF_DRIVER', 'ATTENDANT', 'RELIEF_ATTENDANT')),
    CONSTRAINT chk_tsa_status CHECK (status IN ('ACTIVE', 'ENDED', 'CANCELLED')),
    CONSTRAINT chk_tsa_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT chk_tsa_temp_end CHECK (NOT is_temporary OR effective_to IS NOT NULL),
    CONSTRAINT fk_tsa_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsa_provider FOREIGN KEY (organization_id, provider_id)
        REFERENCES transport_providers (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsa_staff FOREIGN KEY (organization_id, staff_profile_id)
        REFERENCES transport_staff_profiles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsa_vehicle FOREIGN KEY (organization_id, vehicle_id)
        REFERENCES transport_vehicles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsa_assigned_by FOREIGN KEY (organization_id, assigned_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    -- Prevent the same staff member holding overlapping ACTIVE assignments in the same role & branch
    CONSTRAINT ex_tsa_staff_role_no_overlap EXCLUDE USING gist (
        organization_id WITH =,
        staff_profile_id WITH =,
        branch_id WITH =,
        assignment_role WITH =,
        daterange(effective_from, COALESCE(effective_to, 'infinity'::date), '[]') WITH &&
    ) WHERE (status = 'ACTIVE'),
    -- Prevent two overlapping ACTIVE PRIMARY_DRIVER assignments on the same vehicle
    CONSTRAINT ex_tsa_vehicle_primary_driver_no_overlap EXCLUDE USING gist (
        organization_id WITH =,
        vehicle_id WITH =,
        daterange(effective_from, COALESCE(effective_to, 'infinity'::date), '[]') WITH &&
    ) WHERE (status = 'ACTIVE' AND vehicle_id IS NOT NULL AND assignment_role = 'PRIMARY_DRIVER')
);

CREATE INDEX idx_tsa_scope ON transport_staff_assignments (organization_id, branch_id, status, effective_from, effective_to);
CREATE INDEX idx_tsa_vehicle ON transport_staff_assignments (organization_id, vehicle_id, status);
CREATE INDEX idx_tsa_staff ON transport_staff_assignments (organization_id, staff_profile_id, status);

CREATE TABLE transport_staff_assignment_history (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id       UUID         NULL,
    assignment_id   UUID         NOT NULL,
    event_type      VARCHAR(40)  NOT NULL,
    from_status     VARCHAR(24)  NULL,
    to_status       VARCHAR(24)  NULL,
    summary         VARCHAR(500) NOT NULL,
    actor_user_id   UUID         NULL,
    recorded_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_tsah_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsah_assignment FOREIGN KEY (organization_id, assignment_id)
        REFERENCES transport_staff_assignments (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tsah_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE TRIGGER trg_transport_staff_assignment_history_append_only
    BEFORE UPDATE OR DELETE ON transport_staff_assignment_history
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

-- ============================================================
-- 5. PROVIDER-INDEPENDENT GPS DEVICE METADATA (NO TELEMETRY / D10)
-- ============================================================
-- Telemetry ingestion, vendor adapters, reporting intervals, conflict precedence,
-- and retention policies are deferred to T4 / D10 / D11.

CREATE TABLE transport_gps_devices (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id   UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id         UUID         NULL,
    provider_id       UUID         NULL,
    device_type       VARCHAR(24)  NOT NULL,
    vendor_code       VARCHAR(60)  NULL,
    device_identifier VARCHAR(120) NOT NULL,
    label             VARCHAR(150) NOT NULL,
    credential_key_id VARCHAR(120) NULL,
    status            VARCHAR(24)  NOT NULL DEFAULT 'REGISTERED',
    metadata          JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_by        UUID         NULL,
    updated_by        UUID         NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_tgd_identifier UNIQUE (organization_id, device_type, device_identifier),
    CONSTRAINT uq_tgd_org_id UNIQUE (organization_id, id),
    CONSTRAINT chk_tgd_type CHECK (device_type IN ('DEDICATED_TRACKER', 'DRIVER_PHONE_APP')),
    CONSTRAINT chk_tgd_status CHECK (status IN ('REGISTERED', 'ACTIVE', 'INACTIVE', 'REVOKED', 'RETIRED')),
    CONSTRAINT chk_tgd_id_blank CHECK (length(btrim(device_identifier)) > 0),
    CONSTRAINT chk_tgd_label_blank CHECK (length(btrim(label)) > 0),
    CONSTRAINT fk_tgd_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tgd_provider FOREIGN KEY (organization_id, provider_id)
        REFERENCES transport_providers (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tgd_created_by FOREIGN KEY (organization_id, created_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tgd_updated_by FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_tgd_org_status ON transport_gps_devices (organization_id, device_type, status);

CREATE TABLE transport_vehicle_gps_assignments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL,
    branch_id       UUID         NOT NULL,
    vehicle_id      UUID         NOT NULL,
    gps_device_id   UUID         NOT NULL,
    is_primary      BOOLEAN      NOT NULL DEFAULT FALSE,
    status          VARCHAR(24)  NOT NULL DEFAULT 'ACTIVE',
    effective_from  DATE         NOT NULL,
    effective_to    DATE         NULL,
    notes           VARCHAR(400) NULL,
    assigned_by     UUID         NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_tvga_status CHECK (status IN ('ACTIVE', 'ENDED', 'CANCELLED')),
    CONSTRAINT chk_tvga_dates CHECK (effective_to IS NULL OR effective_from <= effective_to),
    CONSTRAINT fk_tvga_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvga_vehicle FOREIGN KEY (organization_id, vehicle_id)
        REFERENCES transport_vehicles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvga_device FOREIGN KEY (organization_id, gps_device_id)
        REFERENCES transport_gps_devices (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tvga_assigned_by FOREIGN KEY (organization_id, assigned_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    -- Prevent a single GPS device from being actively bound to multiple vehicles at once
    CONSTRAINT ex_tvga_device_no_overlap EXCLUDE USING gist (
        organization_id WITH =,
        gps_device_id WITH =,
        daterange(effective_from, COALESCE(effective_to, 'infinity'::date), '[]') WITH &&
    ) WHERE (status = 'ACTIVE')
);

CREATE INDEX idx_tvga_vehicle ON transport_vehicle_gps_assignments (organization_id, vehicle_id, status);

CREATE TABLE transport_gps_assignment_history (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id       UUID         NULL,
    vehicle_id      UUID         NOT NULL,
    gps_device_id   UUID         NOT NULL,
    event_type      VARCHAR(40)  NOT NULL,
    from_status     VARCHAR(24)  NULL,
    to_status       VARCHAR(24)  NULL,
    summary         VARCHAR(500) NOT NULL,
    actor_user_id   UUID         NULL,
    recorded_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_tgah_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tgah_vehicle FOREIGN KEY (organization_id, vehicle_id)
        REFERENCES transport_vehicles (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tgah_device FOREIGN KEY (organization_id, gps_device_id)
        REFERENCES transport_gps_devices (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_tgah_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE TRIGGER trg_transport_gps_assignment_history_append_only
    BEFORE UPDATE OR DELETE ON transport_gps_assignment_history
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

COMMIT;
