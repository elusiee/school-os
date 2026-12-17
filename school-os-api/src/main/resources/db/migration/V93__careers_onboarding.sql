
-- V94__careers_onboarding.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Based on school_db_schema_20261212.sql and onboarding JPA entities.
-- Original Flyway checksum: -1478311219.

-- ============================================================
-- 1. ONBOARDING TEMPLATES
-- ============================================================

CREATE TABLE career_onboarding_template (
    id UUID NOT NULL,
    organization_id UUID NOT NULL,
    name VARCHAR(255) NOT NULL,
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT career_onboarding_template_pkey
        PRIMARY KEY (id),

    CONSTRAINT career_onboarding_template_organization_id_fkey
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_career_onb_template_org
    ON career_onboarding_template(organization_id);

-- ============================================================
-- 2. ONBOARDING TEMPLATE VERSIONS
-- ============================================================

CREATE TABLE career_onboarding_template_version (
    id UUID NOT NULL,
    template_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    version_number INTEGER NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    published_at TIMESTAMPTZ,

    CONSTRAINT career_onboarding_template_version_pkey
        PRIMARY KEY (id),

    CONSTRAINT uq_career_onb_template_version
        UNIQUE (template_id, version_number),

    CONSTRAINT career_onboarding_template_version_organization_id_fkey
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE,

    CONSTRAINT career_onboarding_template_version_template_id_fkey
        FOREIGN KEY (template_id)
        REFERENCES career_onboarding_template(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_career_onb_template_version_org
    ON career_onboarding_template_version(organization_id);

-- ============================================================
-- 3. TEMPLATE CATEGORIES
-- ============================================================

CREATE TABLE career_onboarding_template_category (
    id UUID NOT NULL,
    template_version_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    name VARCHAR(255) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,

    CONSTRAINT career_onboarding_template_category_pkey
        PRIMARY KEY (id),

    CONSTRAINT career_onboarding_template_category_organization_id_fkey
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE,

    CONSTRAINT career_onboarding_template_category_template_version_id_fkey
        FOREIGN KEY (template_version_id)
        REFERENCES career_onboarding_template_version(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_career_onb_tmpl_cat_ver
    ON career_onboarding_template_category(template_version_id);

-- ============================================================
-- 4. TEMPLATE ITEMS
-- ============================================================

CREATE TABLE career_onboarding_template_item (
    id UUID NOT NULL,
    category_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    title VARCHAR(500) NOT NULL,
    description TEXT,
    required BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    archived BOOLEAN NOT NULL DEFAULT FALSE,

    CONSTRAINT career_onboarding_template_item_pkey
        PRIMARY KEY (id),

    CONSTRAINT career_onboarding_template_item_category_id_fkey
        FOREIGN KEY (category_id)
        REFERENCES career_onboarding_template_category(id)
        ON DELETE CASCADE,

    CONSTRAINT career_onboarding_template_item_organization_id_fkey
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_career_onb_tmpl_item_cat
    ON career_onboarding_template_item(category_id);

-- ============================================================
-- 5. ONBOARDING HANDOFF
-- ============================================================

CREATE TABLE career_onboarding_handoff (
    id UUID NOT NULL,
    organization_id UUID NOT NULL,
    branch_id UUID,
    offer_id UUID NOT NULL,
    application_id UUID NOT NULL,
    candidate_id UUID NOT NULL,
    template_id UUID NOT NULL,
    template_version_id UUID NOT NULL,
    status VARCHAR(40) NOT NULL DEFAULT 'PENDING',

    snapshot_role_title VARCHAR(255) NOT NULL,
    snapshot_employment_type VARCHAR(80) NOT NULL,
    snapshot_compensation_amount NUMERIC(14,2) NOT NULL,
    snapshot_currency VARCHAR(10) NOT NULL,
    snapshot_payment_frequency VARCHAR(80) NOT NULL,
    snapshot_proposed_start_date DATE NOT NULL,
    snapshot_candidate_terms TEXT NOT NULL,

    cancelled_reason TEXT,
    cancelled_at TIMESTAMPTZ,
    cancelled_by_user_id UUID,

    approved_at TIMESTAMPTZ,
    approved_by_user_id UUID,
    approval_notes TEXT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT career_onboarding_handoff_pkey
        PRIMARY KEY (id),

    CONSTRAINT uq_career_onb_handoff_offer
        UNIQUE (offer_id),

    CONSTRAINT career_onboarding_handoff_application_id_fkey
        FOREIGN KEY (application_id)
        REFERENCES career_application(id)
        ON DELETE RESTRICT,

    CONSTRAINT career_onboarding_handoff_approved_by_user_id_fkey
        FOREIGN KEY (approved_by_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT career_onboarding_handoff_branch_id_fkey
        FOREIGN KEY (branch_id)
        REFERENCES branches(id)
        ON DELETE SET NULL,

    CONSTRAINT career_onboarding_handoff_cancelled_by_user_id_fkey
        FOREIGN KEY (cancelled_by_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT career_onboarding_handoff_candidate_id_fkey
        FOREIGN KEY (candidate_id)
        REFERENCES career_candidate_account(id)
        ON DELETE RESTRICT,

    CONSTRAINT career_onboarding_handoff_offer_id_fkey
        FOREIGN KEY (offer_id)
        REFERENCES career_offer(id)
        ON DELETE RESTRICT,

    CONSTRAINT career_onboarding_handoff_organization_id_fkey
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE,

    CONSTRAINT career_onboarding_handoff_template_id_fkey
        FOREIGN KEY (template_id)
        REFERENCES career_onboarding_template(id)
        ON DELETE RESTRICT,

    CONSTRAINT career_onboarding_handoff_template_version_id_fkey
        FOREIGN KEY (template_version_id)
        REFERENCES career_onboarding_template_version(id)
        ON DELETE RESTRICT
);

CREATE INDEX idx_career_onb_handoff_candidate
    ON career_onboarding_handoff(candidate_id);

CREATE INDEX idx_career_onb_handoff_org_branch
    ON career_onboarding_handoff(organization_id, branch_id);

CREATE INDEX idx_career_onb_handoff_status
    ON career_onboarding_handoff(status);

-- ============================================================
-- 6. HANDOFF CATEGORIES
-- ============================================================

CREATE TABLE career_onboarding_handoff_category (
    id UUID NOT NULL,
    handoff_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    template_category_id UUID,
    name VARCHAR(255) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,

    CONSTRAINT career_onboarding_handoff_category_pkey
        PRIMARY KEY (id),

    CONSTRAINT career_onboarding_handoff_category_handoff_id_fkey
        FOREIGN KEY (handoff_id)
        REFERENCES career_onboarding_handoff(id)
        ON DELETE CASCADE,

    CONSTRAINT career_onboarding_handoff_category_organization_id_fkey
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_career_onb_hc_handoff
    ON career_onboarding_handoff_category(handoff_id);

-- ============================================================
-- 7. HANDOFF ITEMS
-- ============================================================

CREATE TABLE career_onboarding_handoff_item (
    id UUID NOT NULL,
    handoff_id UUID NOT NULL,
    category_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    template_item_id UUID,
    title VARCHAR(500) NOT NULL,
    description TEXT,
    required BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    completed_at TIMESTAMPTZ,
    completed_by_user_id UUID,
    waived_at TIMESTAMPTZ,
    waived_by_user_id UUID,
    waive_reason TEXT,

    CONSTRAINT career_onboarding_handoff_item_pkey
        PRIMARY KEY (id),

    CONSTRAINT career_onboarding_handoff_item_category_id_fkey
        FOREIGN KEY (category_id)
        REFERENCES career_onboarding_handoff_category(id)
        ON DELETE CASCADE,

    CONSTRAINT career_onboarding_handoff_item_completed_by_user_id_fkey
        FOREIGN KEY (completed_by_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT career_onboarding_handoff_item_handoff_id_fkey
        FOREIGN KEY (handoff_id)
        REFERENCES career_onboarding_handoff(id)
        ON DELETE CASCADE,

    CONSTRAINT career_onboarding_handoff_item_organization_id_fkey
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE,

    CONSTRAINT career_onboarding_handoff_item_waived_by_user_id_fkey
        FOREIGN KEY (waived_by_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL
);

CREATE INDEX idx_career_onb_hi_handoff
    ON career_onboarding_handoff_item(handoff_id);

CREATE INDEX idx_career_onb_hi_status
    ON career_onboarding_handoff_item(status);

-- ============================================================
-- 8. ONBOARDING EVIDENCE
-- Initial storage-based evidence model.
-- V94 makes the individual file-storage fields nullable.
-- ============================================================

CREATE TABLE career_onboarding_evidence (
    id UUID NOT NULL,
    organization_id UUID NOT NULL,
    handoff_id UUID NOT NULL,
    handoff_item_id UUID,
    candidate_document_id UUID,
    storage_key VARCHAR(1024) NOT NULL,
    original_file_name VARCHAR(512) NOT NULL,
    content_type VARCHAR(255) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    uploaded_by_user_id UUID,
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    verified_at TIMESTAMPTZ,
    verified_by_user_id UUID,
    verification_note TEXT,
    superseded_at TIMESTAMPTZ,
    superseded_by_user_id UUID,
    superseded_reason TEXT,

    CONSTRAINT career_onboarding_evidence_pkey
        PRIMARY KEY (id),

    CONSTRAINT career_onboarding_evidence_handoff_id_fkey
        FOREIGN KEY (handoff_id)
        REFERENCES career_onboarding_handoff(id)
        ON DELETE CASCADE,

    CONSTRAINT career_onboarding_evidence_handoff_item_id_fkey
        FOREIGN KEY (handoff_item_id)
        REFERENCES career_onboarding_handoff_item(id)
        ON DELETE SET NULL,

    CONSTRAINT career_onboarding_evidence_organization_id_fkey
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE,

    CONSTRAINT career_onboarding_evidence_superseded_by_user_id_fkey
        FOREIGN KEY (superseded_by_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT career_onboarding_evidence_uploaded_by_user_id_fkey
        FOREIGN KEY (uploaded_by_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT career_onboarding_evidence_verified_by_user_id_fkey
        FOREIGN KEY (verified_by_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL
);

CREATE INDEX idx_career_onb_evidence_handoff
    ON career_onboarding_evidence(handoff_id);

CREATE INDEX idx_career_onb_evidence_item
    ON career_onboarding_evidence(handoff_item_id);

CREATE INDEX idx_career_onb_evidence_superseded
    ON career_onboarding_evidence(
        handoff_id,
        handoff_item_id,
        superseded_at
    );