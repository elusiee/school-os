-- V65__gate_safety.sql
--
-- Gate & Student Safety foundation:
--   * student profile photo reference (existing student record -> media asset)
--   * gate domain tables (movements, configuration, pickup/release)
--   * gate permission catalogue entries + SCHOOL_OWNER grants
--
-- Non-destructive: additive only. No existing rows are modified or dropped.

BEGIN;

-- ============================================================
-- 1. STUDENT PROFILE PHOTO (nullable media reference)
-- ============================================================

ALTER TABLE student_profiles
    ADD COLUMN profile_photo_asset_id UUID NULL;

ALTER TABLE student_profiles
    ADD CONSTRAINT fk_student_profiles_photo
        FOREIGN KEY (organization_id, profile_photo_asset_id)
        REFERENCES assets (organization_id, id)
        ON DELETE SET NULL;

CREATE INDEX idx_student_profiles_org_photo
    ON student_profiles (organization_id)
    WHERE profile_photo_asset_id IS NOT NULL;

-- ============================================================
-- 2. GATE PERMISSIONS
-- ============================================================

INSERT INTO permissions (code, name, description, module) VALUES
    ('GATE_DASHBOARD_VIEW', 'Gate Dashboard View', 'View the gate dashboard and gate statistics', 'GATE'),
    ('GATE_ARRIVAL_RECORD', 'Gate Arrival Record', 'Record student arrivals at the gate', 'GATE'),
    ('GATE_DEPARTURE_RECORD', 'Gate Departure Record', 'Record student departures at the gate', 'GATE'),
    ('GATE_CAMPUS_VIEW', 'Gate Campus View', 'View students currently on campus', 'GATE'),
    ('GATE_HISTORY_VIEW', 'Gate History View', 'View gate movement history', 'GATE'),
    ('GATE_REPORT_VIEW', 'Gate Report View', 'View gate reports', 'GATE'),
    ('GATE_SETTINGS_MANAGE', 'Gate Settings Manage', 'Manage gate configuration and locations', 'GATE'),
    ('PICKUP_VERIFY', 'Pickup Verify', 'Verify pickup credentials and collectors at release', 'GATE'),
    ('PICKUP_RELEASE', 'Pickup Release', 'Complete a verified child pickup release', 'GATE'),
    ('PICKUP_EXCEPTIONAL_RELEASE', 'Pickup Exceptional Release', 'Record exceptional authorized releases', 'GATE')
ON CONFLICT (code) DO NOTHING;

-- The school owner (tenant root administrator) receives the gate permission set.
-- Other roles can be granted gate capabilities later through the RBAC administration interface.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.name = 'SCHOOL_OWNER'
  AND p.code = ANY (ARRAY[
      'GATE_DASHBOARD_VIEW',
      'GATE_ARRIVAL_RECORD',
      'GATE_DEPARTURE_RECORD',
      'GATE_CAMPUS_VIEW',
      'GATE_HISTORY_VIEW',
      'GATE_REPORT_VIEW',
      'GATE_SETTINGS_MANAGE',
      'PICKUP_VERIFY',
      'PICKUP_RELEASE',
      'PICKUP_EXCEPTIONAL_RELEASE'
  ])
ON CONFLICT DO NOTHING;

-- ============================================================
-- 3. GATE: LOCATIONS
-- ============================================================

CREATE TABLE gate_locations (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    name VARCHAR(150) NOT NULL,
    code VARCHAR(50) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_gate_locations_branch_code UNIQUE (branch_id, code),
    CONSTRAINT chk_gate_locations_code_not_blank CHECK (length(btrim(code)) > 0)
);

CREATE INDEX idx_gate_locations_branch_active ON gate_locations (branch_id, is_active, sort_order);
CREATE INDEX idx_gate_locations_org ON gate_locations (organization_id);

-- ============================================================
-- 4. GATE: MOVEMENT EVENTS
-- ============================================================

CREATE TABLE gate_events (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
    event_type VARCHAR(20) NOT NULL,
    event_time TIMESTAMPTZ NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    gate_location_id UUID REFERENCES gate_locations(id) ON DELETE SET NULL,
    recorded_by UUID REFERENCES users(id) ON DELETE SET NULL,
    method VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    classification VARCHAR(30),
    notes TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_gate_events_type CHECK (event_type IN ('ARRIVAL', 'DEPARTURE', 'EXCEPTIONAL_RELEASE')),
    CONSTRAINT chk_gate_events_method CHECK (method IN ('MANUAL', 'QR', 'CARD', 'OTHER')),
    CONSTRAINT chk_gate_events_classification CHECK (classification IS NULL OR classification IN ('ON_TIME', 'LATE', 'EARLY_DEPARTURE'))
);

CREATE INDEX idx_gate_events_student ON gate_events (student_profile_id, event_time DESC);
CREATE INDEX idx_gate_events_org_time ON gate_events (organization_id, event_time DESC);
CREATE INDEX idx_gate_events_branch_time ON gate_events (branch_id, event_time DESC);
CREATE INDEX idx_gate_events_location ON gate_events (gate_location_id);

-- ============================================================
-- 5. GATE: CONFIGURATION (school / branch)
-- ============================================================

CREATE TABLE gate_configurations (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    arrival_start_time TIME NOT NULL,
    expected_arrival_time TIME NOT NULL,
    grace_period_minutes INT NOT NULL DEFAULT 15,
    dismissal_time TIME NOT NULL,
    early_departure_minutes INT NOT NULL DEFAULT 60,
    pickup_verification_required BOOLEAN NOT NULL DEFAULT TRUE,
    pickup_credential_ttl_minutes INT NOT NULL DEFAULT 30,
    collector_verification_required BOOLEAN NOT NULL DEFAULT TRUE,
    parent_notifications_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    exceptional_release_policy VARCHAR(20) NOT NULL DEFAULT 'STAFF_ONLY',
    school_day_start_time TIME NOT NULL DEFAULT '07:00:00',
    school_day_end_time TIME NOT NULL DEFAULT '15:00:00',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_gate_configurations_branch UNIQUE (organization_id, branch_id)
);

CREATE INDEX idx_gate_configurations_org ON gate_configurations (organization_id);

-- ============================================================
-- 6. GATE: PICKUP / RELEASE
-- ============================================================

CREATE TABLE pickup_authorizations (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
    parent_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    authorization_type VARCHAR(20) NOT NULL,
    collector_name VARCHAR(150) NOT NULL,
    collector_relationship VARCHAR(80),
    collector_phone VARCHAR(40),
    authorization_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    valid_from TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cancelled_at TIMESTAMPTZ,
    cancelled_reason VARCHAR(300),
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT chk_pickup_authorizations_type CHECK (authorization_type IN ('SELF', 'DELEGATED')),
    CONSTRAINT chk_pickup_authorizations_status CHECK (authorization_status IN ('ACTIVE', 'COMPLETED', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT chk_pickup_authorizations_expires CHECK (expires_at IS NOT NULL AND expires_at > valid_from)
);

CREATE INDEX idx_pickup_auth_student ON pickup_authorizations (student_profile_id, created_at DESC);
CREATE INDEX idx_pickup_auth_parent ON pickup_authorizations (parent_user_id, created_at DESC);
CREATE INDEX idx_pickup_auth_status ON pickup_authorizations (authorization_status, expires_at);

CREATE TABLE pickup_credentials (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    credential_type VARCHAR(20) NOT NULL,
    -- Server-secret keyed digest for low-entropy codes; plain SHA-256 for high-entropy tokens.
    token_hash VARCHAR(128) NOT NULL,
    token_algorithm VARCHAR(20) NOT NULL,
    credential_id VARCHAR(80) NOT NULL,
    authorization_id UUID NOT NULL REFERENCES pickup_authorizations(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    attempts INT NOT NULL DEFAULT 0,
    last_attempt_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_pickup_credentials_type CHECK (credential_type IN ('PICKUP_CODE', 'PICKUP_QR')),
    CONSTRAINT chk_pickup_credentials_status CHECK (status IN ('ACTIVE', 'REVOKED', 'CONSUMED', 'EXPIRED')),
    CONSTRAINT uq_pickup_credentials_credential_id UNIQUE (credential_id)
);

CREATE INDEX idx_pickup_credentials_authz ON pickup_credentials (authorization_id, status);
CREATE INDEX idx_pickup_credentials_expires ON pickup_credentials (expires_at);

CREATE TABLE authorized_collectors (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    parent_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    student_profile_id UUID NOT NULL REFERENCES student_profiles(id) ON DELETE RESTRICT,
    collector_name VARCHAR(150) NOT NULL,
    collector_relationship VARCHAR(80) NOT NULL,
    collector_phone VARCHAR(40),
    authorization_id UUID NOT NULL REFERENCES pickup_authorizations(id) ON DELETE CASCADE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    valid_from TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    created_by UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_authorized_collectors_relationship_not_blank CHECK (length(btrim(collector_relationship)) > 0),
    CONSTRAINT chk_authorized_collectors_expires CHECK (expires_at IS NOT NULL AND expires_at > valid_from)
);

CREATE INDEX idx_authorized_collectors_parent_student ON authorized_collectors (parent_user_id, student_profile_id, is_active);

CREATE TABLE pickup_release_records (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    branch_id UUID NOT NULL REFERENCES branches(id) ON DELETE RESTRICT,
    gate_event_id UUID NOT NULL REFERENCES gate_events(id) ON DELETE RESTRICT,
    authorization_id UUID NOT NULL REFERENCES pickup_authorizations(id) ON DELETE RESTRICT,
    collector_id UUID NOT NULL,
    collector_name VARCHAR(150) NOT NULL,
    collector_verification_method VARCHAR(30) NOT NULL,
    release_method VARCHAR(20) NOT NULL DEFAULT 'PICKUP_CODE',
    release_time TIMESTAMPTZ NOT NULL,
    recording_staff_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    notes TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_pickup_release_records_method CHECK (release_method IN ('PICKUP_CODE', 'PICKUP_QR', 'STAFF_OVERRIDE')),
    CONSTRAINT chk_pickup_release_records_verification CHECK (collector_verification_method IS NOT NULL AND length(btrim(collector_verification_method)) > 0),
    CONSTRAINT chk_pickup_release_records_status CHECK (status IN ('COMPLETED', 'EXCEPTIONAL'))
);

CREATE INDEX idx_pickup_release_gate ON pickup_release_records (gate_event_id);
CREATE INDEX idx_pickup_release_authz ON pickup_release_records (authorization_id);

COMMIT;
