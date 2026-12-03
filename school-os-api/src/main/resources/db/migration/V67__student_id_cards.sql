-- Revocable, privacy-safe student ID card credentials and organization card template.
-- V66 remains unchanged; this migration is strictly additive.
BEGIN;

ALTER TABLE organization_branding
    ADD COLUMN student_id_card_config JSONB NULL;

CREATE UNIQUE INDEX uq_student_profiles_org_branch_id
    ON student_profiles (organization_id, branch_id, id);

CREATE TABLE student_id_cards (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    organization_id UUID NOT NULL,
    branch_id UUID NOT NULL,
    student_profile_id UUID NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    card_version INTEGER NOT NULL,
    issued_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    issued_by UUID NOT NULL,
    revoked_at TIMESTAMPTZ NULL,
    revoked_by UUID NULL,
    CONSTRAINT chk_student_id_card_version CHECK (card_version > 0),
    CONSTRAINT fk_student_id_card_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_student_id_card_student FOREIGN KEY (organization_id, branch_id, student_profile_id)
        REFERENCES student_profiles (organization_id, branch_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_student_id_card_issuer FOREIGN KEY (organization_id, issued_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_student_id_card_revoker FOREIGN KEY (organization_id, revoked_by)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT
);

CREATE UNIQUE INDEX uq_student_id_card_active_student
    ON student_id_cards (organization_id, branch_id, student_profile_id)
    WHERE revoked_at IS NULL;
CREATE INDEX idx_student_id_cards_branch_issued
    ON student_id_cards (organization_id, branch_id, issued_at DESC);

COMMIT;
