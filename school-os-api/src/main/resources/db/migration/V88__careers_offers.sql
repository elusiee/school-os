
-- V89__careers_offers.sql
-- RECONSTRUCTED MIGRATION (not the original source).
-- Based on school_db_schema_20261212.sql,
-- CareerOffer.java and CareerOfferStatusHistory.java.
-- Original Flyway checksum: 536799125.

CREATE TABLE career_offer (
    id UUID NOT NULL,
    organization_id UUID NOT NULL,
    branch_id UUID,
    application_id UUID NOT NULL,
    vacancy_id UUID NOT NULL,
    created_by_user_id UUID,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    role_title_snapshot VARCHAR(255) NOT NULL,
    employment_type VARCHAR(80) NOT NULL,
    compensation_amount NUMERIC(14,2) NOT NULL,
    currency VARCHAR(10) NOT NULL,
    payment_frequency VARCHAR(80) NOT NULL,
    proposed_start_date DATE NOT NULL,
    expiry_date DATE NOT NULL,
    candidate_terms TEXT NOT NULL,
    internal_notes TEXT,
    sent_at TIMESTAMPTZ,
    sent_by_user_id UUID,
    responded_at TIMESTAMPTZ,
    accepted_at TIMESTAMPTZ,
    declined_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    revoked_by_user_id UUID,
    expiry_processed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT career_offer_pkey PRIMARY KEY (id),

    CONSTRAINT chk_career_offer_amount_nonneg
        CHECK (compensation_amount >= 0),

    CONSTRAINT chk_career_offer_expiry_after_start
        CHECK (
            expiry_date >= proposed_start_date
            OR expiry_date IS NOT NULL
        ),

    CONSTRAINT career_offer_application_id_fkey
        FOREIGN KEY (application_id)
        REFERENCES career_application(id)
        ON DELETE CASCADE,

    CONSTRAINT career_offer_branch_id_fkey
        FOREIGN KEY (branch_id)
        REFERENCES branches(id)
        ON DELETE SET NULL,

    CONSTRAINT career_offer_created_by_user_id_fkey
        FOREIGN KEY (created_by_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT career_offer_organization_id_fkey
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE,

    CONSTRAINT career_offer_revoked_by_user_id_fkey
        FOREIGN KEY (revoked_by_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT career_offer_sent_by_user_id_fkey
        FOREIGN KEY (sent_by_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT career_offer_vacancy_id_fkey
        FOREIGN KEY (vacancy_id)
        REFERENCES career_vacancy(id)
        ON DELETE RESTRICT
);

CREATE INDEX idx_career_offer_application
    ON career_offer(application_id);

CREATE INDEX idx_career_offer_expiry_date
    ON career_offer(expiry_date);

CREATE INDEX idx_career_offer_org_branch
    ON career_offer(organization_id, branch_id);

CREATE INDEX idx_career_offer_status
    ON career_offer(status);

CREATE UNIQUE INDEX uq_career_offer_one_accepted_per_application
    ON career_offer(application_id)
    WHERE status = 'ACCEPTED';

CREATE UNIQUE INDEX uq_career_offer_one_sent_per_application
    ON career_offer(application_id)
    WHERE status = 'SENT';

CREATE TABLE career_offer_status_history (
    id UUID NOT NULL,
    offer_id UUID NOT NULL,
    organization_id UUID NOT NULL,
    from_status VARCHAR(30),
    to_status VARCHAR(30) NOT NULL,
    changed_by_user_id UUID,
    note TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT career_offer_status_history_pkey
        PRIMARY KEY (id),

    CONSTRAINT career_offer_status_history_changed_by_user_id_fkey
        FOREIGN KEY (changed_by_user_id)
        REFERENCES users(id)
        ON DELETE SET NULL,

    CONSTRAINT career_offer_status_history_offer_id_fkey
        FOREIGN KEY (offer_id)
        REFERENCES career_offer(id)
        ON DELETE CASCADE,

    CONSTRAINT career_offer_status_history_organization_id_fkey
        FOREIGN KEY (organization_id)
        REFERENCES organizations(id)
        ON DELETE CASCADE
);

CREATE INDEX idx_career_offer_history_offer
    ON career_offer_status_history(offer_id);