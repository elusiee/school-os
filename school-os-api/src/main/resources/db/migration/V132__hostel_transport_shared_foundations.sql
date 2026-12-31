-- V132__hostel_transport_shared_foundations.sql
--
-- Phase S1 shared platform foundations for Hostel Management and Transportation
-- Management. Strictly additive: no Hostel or Transportation domain tables are
-- created here, and both modules remain disabled by default.
--
-- Contents:
--   1. Organisation & branch operational module settings (default disabled)
--   2. Module settings, Hostel & Transportation permission catalogue entries
--      (auto-granting ONLY module-settings permissions to SCHOOL_OWNER per D3a)
--   3. Durable DB-backed idempotency ledger (domain_idempotency_operations)
--   4. Transactional domain event outbox (domain_event_outbox)
--   5. Restricted attachment storage metadata & append-only access log
--      (physically isolated from assets / GET /assets / ASSET_VIEW)
--   6. Reusable append-only protection trigger (ERRCODE '55000')

BEGIN;

-- ============================================================
-- 1. ORGANISATION & BRANCH MODULE SETTINGS
-- ============================================================

CREATE TABLE organization_module_settings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID        NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    module_code     VARCHAR(40) NOT NULL,
    enabled         BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_by      UUID        NULL,
    change_reason   VARCHAR(500) NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_org_module_settings_org_module UNIQUE (organization_id, module_code),
    CONSTRAINT chk_org_module_settings_code CHECK (module_code IN ('HOSTEL', 'TRANSPORTATION')),
    CONSTRAINT fk_org_module_settings_actor FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_org_module_settings_org ON organization_module_settings (organization_id);

CREATE TABLE branch_module_settings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID        NOT NULL,
    branch_id       UUID        NOT NULL,
    module_code     VARCHAR(40) NOT NULL,
    enabled         BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_by      UUID        NULL,
    change_reason   VARCHAR(500) NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_branch_module_settings_scope UNIQUE (organization_id, branch_id, module_code),
    CONSTRAINT chk_branch_module_settings_code CHECK (module_code IN ('HOSTEL', 'TRANSPORTATION')),
    CONSTRAINT fk_branch_module_settings_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_branch_module_settings_actor FOREIGN KEY (organization_id, updated_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_branch_module_settings_org_branch ON branch_module_settings (organization_id, branch_id);

-- ============================================================
-- 2. PERMISSION CATALOGUE (ADR-03 / D3a)
-- ============================================================
-- Only MODULE_SETTINGS_* permissions are auto-granted to SCHOOL_OWNER.
-- Hostel & Transportation domain permissions (especially welfare, dietary,
-- driver documents, overrides and emergency trip closure) must be granted
-- explicitly via RBAC.

INSERT INTO permissions (code, name, description, module) VALUES
    -- Module configuration (S1)
    ('MODULE_SETTINGS_VIEW',          'View Module Settings',          'View organisation and branch module activation settings', 'SCHOOL'),
    ('MODULE_SETTINGS_MANAGE',        'Manage Org Module Settings',    'Enable or disable optional modules at organisation level', 'SCHOOL'),
    ('BRANCH_MODULE_SETTINGS_MANAGE', 'Manage Branch Module Settings', 'Enable or disable optional modules at branch level', 'SCHOOL'),

    -- Hostel management
    ('HOSTEL_SETTINGS_VIEW',             'View Hostel Settings',             'View hostel module configuration for a branch', 'HOSTEL'),
    ('HOSTEL_SETTINGS_MANAGE',           'Manage Hostel Settings',           'Update hostel module configuration for a branch', 'HOSTEL'),
    ('HOSTEL_FACILITY_VIEW',             'View Hostel Facilities',           'View hostel buildings, blocks, floors, rooms and beds', 'HOSTEL'),
    ('HOSTEL_FACILITY_MANAGE',           'Manage Hostel Facilities',         'Create and manage hostel buildings, blocks, floors, rooms and beds', 'HOSTEL'),
    ('HOSTEL_ALLOCATION_VIEW',           'View Boarding Allocations',        'View student boarding allocations and history', 'HOSTEL'),
    ('HOSTEL_ALLOCATION_CREATE',         'Create Boarding Allocations',      'Create full-time or temporary boarding allocation requests', 'HOSTEL'),
    ('HOSTEL_ALLOCATION_APPROVE',        'Approve Boarding Allocations',     'Approve or reject boarding allocation requests', 'HOSTEL'),
    ('HOSTEL_ALLOCATION_TRANSFER',       'Transfer Boarding Allocations',    'Atomically transfer a boarder between beds/rooms', 'HOSTEL'),
    ('HOSTEL_ALLOCATION_END',            'End Boarding Allocations',         'End active boarding allocations with effective dates and reason', 'HOSTEL'),
    ('HOSTEL_ALLOCATION_CORRECT',        'Correct Boarding Allocations',     'Perform audited corrections on boarding allocation records', 'HOSTEL'),
    ('HOSTEL_ROLL_CALL_VIEW',            'View Hostel Roll Calls',           'View residential roll-call sessions and entries', 'HOSTEL'),
    ('HOSTEL_ROLL_CALL_RECORD',          'Record Hostel Roll Calls',         'Open roll-call sessions and record residential presence', 'HOSTEL'),
    ('HOSTEL_ROLL_CALL_CLOSE',           'Close Hostel Roll Calls',          'Close residential roll-call sessions and flag unresolved absences', 'HOSTEL'),
    ('HOSTEL_ROLL_CALL_CORRECT',         'Correct Hostel Roll Calls',        'Perform audited corrections to roll-call entries', 'HOSTEL'),
    ('HOSTEL_LEAVE_VIEW',                'View Hostel Leave Requests',       'View boarding leave and exeat requests', 'HOSTEL'),
    ('HOSTEL_LEAVE_CREATE',              'Create Hostel Leave Requests',     'Submit boarding leave or exeat requests', 'HOSTEL'),
    ('HOSTEL_LEAVE_REVIEW',              'Review Hostel Leave Requests',     'Review leave requests before final approval', 'HOSTEL'),
    ('HOSTEL_LEAVE_APPROVE',             'Approve Hostel Leave Requests',    'Approve or reject leave/exeat requests (does not record departure)', 'HOSTEL'),
    ('HOSTEL_LEAVE_MOVEMENT_RECORD',     'Record Hostel Leave Movement',     'Record actual leave departure or return evidence', 'HOSTEL'),
    ('HOSTEL_LEAVE_OVERRIDE',            'Override Hostel Leave Policy',     'Record audited emergency leave exceptions or overrides', 'HOSTEL'),
    ('HOSTEL_MEAL_CONFIG_MANAGE',        'Manage Hostel Meal Configuration', 'Configure meal types, schedules and plans', 'HOSTEL'),
    ('HOSTEL_MEAL_VIEW',                 'View Hostel Meals',                'View meal entitlements, schedules and attendance', 'HOSTEL'),
    ('HOSTEL_MEAL_ATTENDANCE_RECORD',    'Record Meal Attendance',           'Record actual student meal consumption', 'HOSTEL'),
    ('HOSTEL_DIETARY_VIEW',              'View Restricted Dietary Records',  'View sensitive student dietary requirements and allergies', 'HOSTEL'),
    ('HOSTEL_DIETARY_MANAGE',            'Manage Restricted Dietary Records','Create or update sensitive student dietary requirements and allergies', 'HOSTEL'),
    ('HOSTEL_WELFARE_VIEW',              'View Hostel Welfare Cases',        'View restricted safeguarding and welfare records', 'HOSTEL'),
    ('HOSTEL_WELFARE_CREATE',            'Create Hostel Welfare Cases',      'Create restricted safeguarding and welfare records', 'HOSTEL'),
    ('HOSTEL_WELFARE_UPDATE',            'Update Hostel Welfare Cases',      'Update restricted safeguarding and welfare records', 'HOSTEL'),
    ('HOSTEL_WELFARE_ATTACHMENT_VIEW',   'View Welfare Attachments',         'Download restricted welfare case attachments', 'HOSTEL'),
    ('HOSTEL_WELFARE_ATTACHMENT_MANAGE', 'Manage Welfare Attachments',       'Upload or remove restricted welfare case attachments', 'HOSTEL'),
    ('HOSTEL_WELFARE_EXPORT',            'Export Welfare Records',           'Export restricted safeguarding and welfare records', 'HOSTEL'),
    ('HOSTEL_MAINTENANCE_VIEW',          'View Hostel Maintenance',          'View hostel inspections and maintenance requests', 'HOSTEL'),
    ('HOSTEL_MAINTENANCE_MANAGE',        'Manage Hostel Maintenance',        'Create, assign and complete hostel maintenance work orders', 'HOSTEL'),
    ('HOSTEL_INSPECTION_MANAGE',         'Manage Hostel Inspections',        'Record hostel safety and readiness inspections', 'HOSTEL'),
    ('HOSTEL_REPORT_VIEW',               'View Hostel Reports',              'View hostel operational reports within granted scope', 'HOSTEL'),
    ('HOSTEL_REPORT_EXPORT',             'Export Hostel Reports',            'Export hostel operational reports within granted scope', 'HOSTEL'),

    -- Transportation management
    ('TRANSPORT_SETTINGS_VIEW',          'View Transport Settings',          'View transportation module settings for a branch', 'TRANSPORT'),
    ('TRANSPORT_SETTINGS_MANAGE',        'Manage Transport Settings',        'Update transportation module settings for a branch', 'TRANSPORT'),
    ('TRANSPORT_PROVIDER_VIEW',          'View Transport Providers',         'View contracted transport providers and contracts', 'TRANSPORT'),
    ('TRANSPORT_PROVIDER_MANAGE',        'Manage Transport Providers',       'Create and manage contracted transport providers and contracts', 'TRANSPORT'),
    ('TRANSPORT_VEHICLE_VIEW',           'View Transport Vehicles',          'View school-owned and contracted vehicles', 'TRANSPORT'),
    ('TRANSPORT_VEHICLE_MANAGE',         'Manage Transport Vehicles',        'Create and manage fleet vehicles and status', 'TRANSPORT'),
    ('TRANSPORT_VEHICLE_INSPECT',        'Inspect Transport Vehicles',       'Record pre-trip and compliance vehicle inspections', 'TRANSPORT'),
    ('TRANSPORT_MAINTENANCE_MANAGE',     'Manage Vehicle Maintenance',       'Manage vehicle maintenance records and clearances', 'TRANSPORT'),
    ('TRANSPORT_STAFF_VIEW',             'View Transport Staff',             'View driver and attendant transport profiles and status', 'TRANSPORT'),
    ('TRANSPORT_STAFF_MANAGE',           'Manage Transport Staff',           'Manage driver and attendant profiles linked to user accounts', 'TRANSPORT'),
    ('TRANSPORT_STAFF_DOC_VIEW',         'View Transport Staff Documents',   'View restricted driver/attendant identity and licence documents', 'TRANSPORT'),
    ('TRANSPORT_STAFF_DOC_MANAGE',       'Manage Transport Staff Documents', 'Upload or manage restricted driver/attendant documents', 'TRANSPORT'),
    ('TRANSPORT_ASSIGNMENT_MANAGE',      'Manage Transport Assignments',     'Assign drivers, attendants and vehicles to branches, providers or trips', 'TRANSPORT'),
    ('TRANSPORT_ROUTE_VIEW',             'View Transport Routes',            'View routes, stops, revisions and schedules', 'TRANSPORT'),
    ('TRANSPORT_ROUTE_MANAGE',           'Manage Transport Routes',          'Create and revise routes, stops and schedules', 'TRANSPORT'),
    ('TRANSPORT_ALLOCATION_VIEW',        'View Transport Allocations',       'View student transport allocations and history', 'TRANSPORT'),
    ('TRANSPORT_ALLOCATION_CREATE',      'Create Transport Allocations',     'Create student transport allocation requests', 'TRANSPORT'),
    ('TRANSPORT_ALLOCATION_APPROVE',     'Approve Transport Allocations',    'Approve or reject student transport allocations', 'TRANSPORT'),
    ('TRANSPORT_ALLOCATION_OVERRIDE',    'Override Transport Allocations',   'Create audited temporary transport allocation exceptions', 'TRANSPORT'),
    ('TRANSPORT_TRIP_VIEW',              'View Transport Trips',             'View planned, active and completed trips and manifests', 'TRANSPORT'),
    ('TRANSPORT_TRIP_MANAGE',            'Manage Transport Trips',           'Plan, dispatch and assign resources to trips', 'TRANSPORT'),
    ('TRANSPORT_TRIP_OPERATE',           'Operate Assigned Trip',            'Start, pause and close an actively assigned trip', 'TRANSPORT'),
    ('TRANSPORT_PASSENGER_SCAN',         'Scan Passenger QR',                'Record QR boarding/drop-off events on an actively assigned trip', 'TRANSPORT'),
    ('TRANSPORT_PASSENGER_OVERRIDE',     'Manual Passenger Exception',       'Record audited manual passenger boarding/drop-off exceptions', 'TRANSPORT'),
    ('TRANSPORT_TRIP_EMERGENCY_CLOSE',   'Emergency Close Trip',             'Perform privileged, audited emergency trip closure', 'TRANSPORT'),
    ('TRANSPORT_GPS_CONFIG_MANAGE',      'Manage GPS Configuration',         'Register GPS devices, bind to vehicles and set reporting intervals', 'TRANSPORT'),
    ('TRANSPORT_GPS_LIVE_VIEW',          'View Live GPS Tracking',           'View live vehicle GPS location and source health', 'TRANSPORT'),
    ('TRANSPORT_GPS_HISTORY_VIEW',       'View GPS Location History',        'View historical vehicle GPS tracks within scope', 'TRANSPORT'),
    ('TRANSPORT_GPS_HISTORY_EXPORT',     'Export GPS Location History',      'Export historical vehicle GPS tracks within scope', 'TRANSPORT'),
    ('TRANSPORT_TELEMETRY_SUBMIT',       'Submit Driver Phone Telemetry',    'Submit driver-phone GPS samples for an actively assigned trip', 'TRANSPORT'),
    ('TRANSPORT_INCIDENT_VIEW',          'View Transport Incidents',         'View transport delays, breakdowns and safety incidents', 'TRANSPORT'),
    ('TRANSPORT_INCIDENT_REPORT',        'Report Transport Incidents',       'Report delays, breakdowns or safety incidents during operations', 'TRANSPORT'),
    ('TRANSPORT_INCIDENT_MANAGE',        'Manage Transport Incidents',       'Triage, resolve and close transport safety incidents', 'TRANSPORT'),
    ('TRANSPORT_REPORT_VIEW',            'View Transport Reports',           'View transportation operational and compliance reports', 'TRANSPORT'),
    ('TRANSPORT_REPORT_EXPORT',          'Export Transport Reports',         'Export transportation operational and compliance reports', 'TRANSPORT')
ON CONFLICT (code) DO NOTHING;

-- Grant ONLY module-settings permissions to SCHOOL_OWNER (ADR-03 / D3a).
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.is_system_role = TRUE
  AND r.name = 'SCHOOL_OWNER'
  AND p.code IN (
      'MODULE_SETTINGS_VIEW',
      'MODULE_SETTINGS_MANAGE',
      'BRANCH_MODULE_SETTINGS_MANAGE'
  )
ON CONFLICT DO NOTHING;

-- ============================================================
-- 3. DURABLE IDEMPOTENCY LEDGER (ADR-06A)
-- ============================================================

CREATE TABLE domain_idempotency_operations (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id           UUID         NULL,
    domain              VARCHAR(40)  NOT NULL,
    operation_type      VARCHAR(80)  NOT NULL,
    operation_id        VARCHAR(128) NOT NULL,
    actor_user_id       UUID         NULL,
    payload_fingerprint CHAR(64)     NOT NULL,
    status              VARCHAR(20)  NOT NULL DEFAULT 'PROCESSING',
    response_status     INT          NULL,
    response_body       JSONB        NULL,
    resource_id         UUID         NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at        TIMESTAMPTZ  NULL,
    expires_at          TIMESTAMPTZ  NOT NULL,

    CONSTRAINT uq_domain_idempotency_key UNIQUE (organization_id, domain, operation_id),
    CONSTRAINT chk_domain_idempotency_status CHECK (status IN ('PROCESSING', 'COMPLETED', 'REJECTED')),
    CONSTRAINT chk_domain_idempotency_domain CHECK (domain IN ('HOSTEL', 'TRANSPORT', 'FINANCE_BRIDGE', 'MODULE_SETTINGS')),
    CONSTRAINT chk_domain_idempotency_op_id CHECK (length(btrim(operation_id)) > 0),
    CONSTRAINT fk_domain_idempotency_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_domain_idempotency_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_domain_idempotency_expires ON domain_idempotency_operations (expires_at);
CREATE INDEX idx_domain_idempotency_org_domain ON domain_idempotency_operations (organization_id, domain, created_at DESC);

-- ============================================================
-- 4. TRANSACTIONAL DOMAIN EVENT OUTBOX (ADR-06B)
-- ============================================================

CREATE TABLE domain_event_outbox (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id       UUID         NULL,
    domain          VARCHAR(40)  NOT NULL,
    event_type      VARCHAR(100) NOT NULL,
    schema_version  INT          NOT NULL DEFAULT 1,
    aggregate_type  VARCHAR(80)  NOT NULL,
    aggregate_id    UUID         NOT NULL,
    actor_user_id   UUID         NULL,
    actor_source    VARCHAR(20)  NOT NULL DEFAULT 'USER',
    idempotency_key VARCHAR(128) NOT NULL,
    correlation_id  VARCHAR(128) NULL,
    occurred_at     TIMESTAMPTZ  NOT NULL,
    recorded_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    payload         JSONB        NOT NULL DEFAULT '{}'::jsonb,
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    attempt_count   INT          NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_by       VARCHAR(120) NULL,
    locked_at       TIMESTAMPTZ  NULL,
    last_error      TEXT         NULL,
    published_at    TIMESTAMPTZ  NULL,

    CONSTRAINT uq_domain_outbox_org_idempotency UNIQUE (organization_id, idempotency_key),
    CONSTRAINT chk_domain_outbox_status CHECK (status IN ('PENDING', 'PROCESSING', 'PUBLISHED', 'FAILED', 'DEAD_LETTER')),
    CONSTRAINT chk_domain_outbox_actor_source CHECK (actor_source IN ('USER', 'DEVICE', 'SYSTEM')),
    CONSTRAINT chk_domain_outbox_schema_version CHECK (schema_version > 0),
    CONSTRAINT chk_domain_outbox_attempts CHECK (attempt_count >= 0),
    CONSTRAINT fk_domain_outbox_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_domain_outbox_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_domain_outbox_dispatch
    ON domain_event_outbox (status, next_attempt_at, recorded_at)
    WHERE status IN ('PENDING', 'FAILED');
CREATE INDEX idx_domain_outbox_org_aggregate
    ON domain_event_outbox (organization_id, aggregate_type, aggregate_id, recorded_at DESC);

-- ============================================================
-- 5. RESTRICTED ATTACHMENTS & APPEND-ONLY ACCESS LOG (ADR-05)
-- ============================================================
-- Physically separate from `assets` so general ASSET_VIEW endpoints can never
-- discover, list, download or delete restricted welfare/dietary/credential blobs.

CREATE TABLE restricted_attachments (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID         NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id           UUID         NULL,
    domain              VARCHAR(40)  NOT NULL,
    owner_entity_type   VARCHAR(80)  NOT NULL,
    owner_entity_id     UUID         NOT NULL,
    storage_key         VARCHAR(255) NOT NULL,
    original_filename   VARCHAR(255) NOT NULL,
    content_type        VARCHAR(100) NOT NULL,
    size_bytes          BIGINT       NOT NULL,
    sha256              VARCHAR(64)  NOT NULL,
    required_permission VARCHAR(100) NOT NULL,
    uploaded_by         UUID         NOT NULL,
    retention_until     TIMESTAMPTZ  NULL,
    deleted_at          TIMESTAMPTZ  NULL,
    deleted_by          UUID         NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_restricted_attachments_storage_key UNIQUE (storage_key),
    CONSTRAINT uq_restricted_attachments_org_id UNIQUE (organization_id, id),
    CONSTRAINT chk_restricted_attachments_domain CHECK (domain IN (
        'HOSTEL_WELFARE',
        'HOSTEL_DIETARY',
        'TRANSPORT_STAFF_CREDENTIAL',
        'TRANSPORT_VEHICLE_DOC',
        'TRANSPORT_INCIDENT'
    )),
    CONSTRAINT chk_restricted_attachments_size CHECK (size_bytes > 0),
    CONSTRAINT chk_restricted_attachments_perm_not_blank CHECK (length(btrim(required_permission)) > 0),
    CONSTRAINT fk_restricted_attachments_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_restricted_attachments_uploader FOREIGN KEY (organization_id, uploaded_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_restricted_attachments_deleter FOREIGN KEY (organization_id, deleted_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_restricted_attachments_owner
    ON restricted_attachments (organization_id, domain, owner_entity_type, owner_entity_id)
    WHERE deleted_at IS NULL;
CREATE INDEX idx_restricted_attachments_retention
    ON restricted_attachments (retention_until)
    WHERE retention_until IS NOT NULL AND deleted_at IS NULL;

CREATE TABLE restricted_attachment_access_logs (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID       NOT NULL REFERENCES organizations (id) ON DELETE RESTRICT,
    branch_id     UUID         NULL,
    attachment_id UUID         NOT NULL,
    actor_user_id UUID         NULL,
    action        VARCHAR(30)  NOT NULL,
    outcome       VARCHAR(20)  NOT NULL,
    request_ip    VARCHAR(100) NULL,
    user_agent    VARCHAR(512) NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_restricted_attach_log_action CHECK (action IN ('UPLOAD', 'VIEW_META', 'DOWNLOAD', 'DELETE', 'DENIED')),
    CONSTRAINT chk_restricted_attach_log_outcome CHECK (outcome IN ('ALLOWED', 'DENIED', 'FAILED')),
    CONSTRAINT fk_restricted_attach_log_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_restricted_attach_log_attachment FOREIGN KEY (organization_id, attachment_id)
        REFERENCES restricted_attachments (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_restricted_attach_log_actor FOREIGN KEY (organization_id, actor_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE INDEX idx_restricted_attach_log_attachment
    ON restricted_attachment_access_logs (organization_id, attachment_id, created_at DESC);
CREATE INDEX idx_restricted_attach_log_actor
    ON restricted_attachment_access_logs (organization_id, actor_user_id, created_at DESC);

-- ============================================================
-- 6. REUSABLE APPEND-ONLY TRIGGER (ADR-07 / V114 pattern)
-- ============================================================

CREATE OR REPLACE FUNCTION prevent_domain_history_mutation()
RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Domain history records are append-only: %', TG_TABLE_NAME
        USING ERRCODE = '55000';
END;
$$;

CREATE TRIGGER trg_restricted_attachment_access_logs_append_only
    BEFORE UPDATE OR DELETE ON restricted_attachment_access_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_domain_history_mutation();

COMMIT;
