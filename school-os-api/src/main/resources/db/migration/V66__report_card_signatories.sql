BEGIN;

CREATE UNIQUE INDEX uq_branches_organization_id ON branches (organization_id, id);
CREATE UNIQUE INDEX uq_users_organization_id ON users (organization_id, id);

ALTER TABLE organization_branding
    ADD COLUMN stamp_asset_id UUID NULL;

ALTER TABLE organization_branding
    ADD CONSTRAINT fk_branding_stamp_same_org
        FOREIGN KEY (organization_id, stamp_asset_id)
        REFERENCES assets (organization_id, id);

CREATE TABLE report_card_branch_signatories (
    branch_id UUID PRIMARY KEY,
    organization_id UUID NOT NULL,
    head_teacher_user_id UUID NULL,
    title VARCHAR(80) NOT NULL DEFAULT 'Principal',
    signature_mode VARCHAR(12) NOT NULL DEFAULT 'DEFAULT',
    signature_asset_id UUID NULL,
    configuration_version BIGINT NOT NULL DEFAULT 1,
    is_locked BOOLEAN NOT NULL DEFAULT FALSE,
    updated_by UUID NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_rc_signatory_branch FOREIGN KEY (organization_id, branch_id)
        REFERENCES branches (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_rc_signatory_user FOREIGN KEY (organization_id, head_teacher_user_id)
        REFERENCES users (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_rc_signatory_asset FOREIGN KEY (organization_id, signature_asset_id)
        REFERENCES assets (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_rc_signatory_updater FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_rc_signatory_mode CHECK (signature_mode IN ('DEFAULT', 'CUSTOM')),
    CONSTRAINT chk_rc_signatory_custom_asset CHECK (signature_mode <> 'CUSTOM' OR signature_asset_id IS NOT NULL)
);

CREATE TABLE report_card_user_signatures (
    user_id UUID PRIMARY KEY,
    organization_id UUID NOT NULL,
    signature_mode VARCHAR(12) NOT NULL DEFAULT 'DEFAULT',
    signature_asset_id UUID NULL,
    configuration_version BIGINT NOT NULL DEFAULT 1,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_rc_user_signature_user FOREIGN KEY (organization_id, user_id)
        REFERENCES users (organization_id, id) ON DELETE CASCADE,
    CONSTRAINT fk_rc_user_signature_asset FOREIGN KEY (organization_id, signature_asset_id)
        REFERENCES assets (organization_id, id) ON DELETE RESTRICT,
    CONSTRAINT chk_rc_user_signature_mode CHECK (signature_mode IN ('DEFAULT', 'CUSTOM')),
    CONSTRAINT chk_rc_user_signature_custom_asset CHECK (signature_mode <> 'CUSTOM' OR signature_asset_id IS NOT NULL)
);

ALTER TABLE term_results
    ADD COLUMN signatory_snapshot JSONB NULL,
    ADD COLUMN teacher_signature_asset_id UUID NULL REFERENCES assets (id) ON DELETE RESTRICT,
    ADD COLUMN head_teacher_signature_asset_id UUID NULL REFERENCES assets (id) ON DELETE RESTRICT,
    ADD COLUMN school_stamp_asset_id UUID NULL REFERENCES assets (id) ON DELETE RESTRICT;

COMMIT;
