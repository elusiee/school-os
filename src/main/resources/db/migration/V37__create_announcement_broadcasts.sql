
CREATE TABLE announcement_broadcasts (
                                         id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                         organization_id UUID NOT NULL,
                                         branch_id UUID,
                                         created_by UUID NOT NULL,

                                         title VARCHAR(255),
                                         message TEXT NOT NULL,

                                         channel VARCHAR(20) NOT NULL,
                                         email_template_name VARCHAR(100),

    -- Original recipient tokens, e.g. ROLE:PARENT:EMAIL
                                         recipient_tokens JSONB NOT NULL DEFAULT '[]'::jsonb,

    -- Template variables used to render the broadcast
                                         template_variables JSONB NOT NULL DEFAULT '{}'::jsonb,

    -- Prefer object-storage references over large Base64 payloads
                                         attachments JSONB NOT NULL DEFAULT '[]'::jsonb,

    -- Delivery lifecycle, independent of publication status
                                         dispatch_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
                                         dispatch_error TEXT,

                                         created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                         updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                         dispatched_at TIMESTAMPTZ,

                                         CONSTRAINT fk_announcement_broadcasts_organization
                                             FOREIGN KEY (organization_id)
                                                 REFERENCES organizations(id) ON DELETE RESTRICT,

                                         CONSTRAINT fk_announcement_broadcasts_branch
                                             FOREIGN KEY (branch_id)
                                                 REFERENCES branches(id) ON DELETE RESTRICT,

                                         CONSTRAINT fk_announcement_broadcasts_created_by
                                             FOREIGN KEY (created_by)
                                                 REFERENCES users(id) ON DELETE RESTRICT,

                                         CONSTRAINT chk_announcement_broadcasts_channel
                                             CHECK (channel IN (
                                                                'EMAIL', 'SMS', 'WHATSAPP', 'IN_APP', 'ALL'
                                                 )),

                                         CONSTRAINT chk_announcement_broadcasts_status
                                             CHECK (dispatch_status IN (
                                                                        'PENDING', 'PROCESSING', 'COMPLETED',
                                                                        'PARTIALLY_FAILED', 'FAILED'
                                                 ))
);

CREATE INDEX idx_announcement_broadcasts_org_created
    ON announcement_broadcasts (organization_id, created_at DESC);

CREATE INDEX idx_announcement_broadcasts_branch_created
    ON announcement_broadcasts (organization_id, branch_id, created_at DESC);

CREATE INDEX idx_announcement_broadcasts_status
    ON announcement_broadcasts (dispatch_status);
