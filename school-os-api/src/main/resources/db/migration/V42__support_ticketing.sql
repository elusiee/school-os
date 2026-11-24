-- =====================================================================
-- V42: Support ticketing
--
-- Platform admins live in a SEPARATE database (admin datasource), so
-- assigned_to / sender_id / uploaded_by / actor_id deliberately carry no
-- foreign key. The *_type columns say which identity domain an id belongs to.
-- =====================================================================

-- 1. School permissions ------------------------------------------------
INSERT INTO permissions (code, name, description, module)
VALUES
    ('SUPPORT_TICKET_CREATE',   'Create Support Tickets',
     'Open support tickets with the platform support team.', 'SUPPORT'),
    ('SUPPORT_TICKET_VIEW_OWN', 'View Own Support Tickets',
     'View support tickets that the user opened.', 'SUPPORT'),
    ('SUPPORT_TICKET_VIEW',     'View Support Tickets',
     'View all support tickets of the organization (or the active branch).', 'SUPPORT'),
    ('SUPPORT_TICKET_REPLY',    'Reply To Support Tickets',
     'Reply to and attach files on support tickets the user can access.', 'SUPPORT'),
    ('SUPPORT_TICKET_REOPEN',   'Reopen Support Tickets',
     'Reopen resolved or closed support tickets the user can access.', 'SUPPORT')
ON CONFLICT (code) DO NOTHING;

-- Default assignment: owner, administrator and principal system roles only.
-- Every other role (and every role of an organization registered later,
-- except SCHOOL_OWNER which always receives all permissions) gets nothing
-- until a school administrator grants the codes through role management.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p
              ON p.code IN ('SUPPORT_TICKET_CREATE', 'SUPPORT_TICKET_VIEW_OWN',
                            'SUPPORT_TICKET_VIEW', 'SUPPORT_TICKET_REPLY',
                            'SUPPORT_TICKET_REOPEN')
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 2. Ticket numbers: concurrency-safe, never derived from COUNT(*) -------
CREATE SEQUENCE support_ticket_number_seq START WITH 1000 INCREMENT BY 1;

-- 3. Tickets -------------------------------------------------------------
CREATE TABLE support_tickets (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_number   VARCHAR(30)  NOT NULL,
    organization_id UUID         NOT NULL,
    branch_id       UUID         NULL,
    created_by      UUID         NOT NULL,
    assigned_to     UUID         NULL,           -- platform admin id (admin DB, no FK)
    subject         VARCHAR(200) NOT NULL,
    description     TEXT         NOT NULL,
    category        VARCHAR(30)  NOT NULL,
    priority        VARCHAR(10)  NOT NULL DEFAULT 'NORMAL',
    status          VARCHAR(25)  NOT NULL DEFAULT 'OPEN',
    version         BIGINT       NOT NULL DEFAULT 0,   -- optimistic locking
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at     TIMESTAMPTZ  NULL,
    closed_at       TIMESTAMPTZ  NULL,

    CONSTRAINT uq_support_tickets_number UNIQUE (ticket_number),
    CONSTRAINT fk_support_tickets_org
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE CASCADE,
    CONSTRAINT fk_support_tickets_branch
        FOREIGN KEY (branch_id) REFERENCES branches (id) ON DELETE SET NULL,
    CONSTRAINT fk_support_tickets_creator
        FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT chk_support_tickets_category CHECK (category IN (
        'TECHNICAL_ISSUE', 'ACCOUNT_ACCESS', 'BILLING', 'STUDENT_RECORDS',
        'RESULTS_AND_GRADING', 'ATTENDANCE', 'FEATURE_REQUEST', 'OTHER')),
    CONSTRAINT chk_support_tickets_priority CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    CONSTRAINT chk_support_tickets_status CHECK (status IN (
        'OPEN', 'IN_PROGRESS', 'WAITING_FOR_CUSTOMER', 'WAITING_FOR_SUPPORT', 'RESOLVED', 'CLOSED')),
    CONSTRAINT chk_support_tickets_subject_not_blank CHECK (length(btrim(subject)) > 0),
    CONSTRAINT chk_support_tickets_description_not_blank CHECK (length(btrim(description)) > 0),
    CONSTRAINT chk_support_tickets_closed_at CHECK (status <> 'CLOSED' OR closed_at IS NOT NULL),
    CONSTRAINT chk_support_tickets_resolved_at CHECK (status <> 'RESOLVED' OR resolved_at IS NOT NULL),
    CONSTRAINT chk_support_tickets_open_has_no_closure CHECK (
        status NOT IN ('OPEN', 'IN_PROGRESS', 'WAITING_FOR_CUSTOMER', 'WAITING_FOR_SUPPORT')
        OR closed_at IS NULL)
);

CREATE INDEX idx_support_tickets_org_created    ON support_tickets (organization_id, created_at DESC);
CREATE INDEX idx_support_tickets_branch_created ON support_tickets (branch_id, created_at DESC)
    WHERE branch_id IS NOT NULL;
CREATE INDEX idx_support_tickets_creator        ON support_tickets (organization_id, created_by, created_at DESC);
CREATE INDEX idx_support_tickets_status_priority ON support_tickets (status, priority);
CREATE INDEX idx_support_tickets_assigned       ON support_tickets (assigned_to) WHERE assigned_to IS NOT NULL;
CREATE INDEX idx_support_tickets_created        ON support_tickets (created_at DESC);

-- 4. Messages ------------------------------------------------------------
CREATE TABLE support_ticket_messages (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id   UUID        NOT NULL,
    sender_type VARCHAR(20) NOT NULL,            -- SCHOOL_USER | PLATFORM_ADMIN
    sender_id   UUID        NOT NULL,
    message     TEXT        NOT NULL,
    is_internal BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_support_messages_ticket
        FOREIGN KEY (ticket_id) REFERENCES support_tickets (id) ON DELETE CASCADE,
    CONSTRAINT chk_support_messages_sender_type CHECK (sender_type IN ('SCHOOL_USER', 'PLATFORM_ADMIN')),
    CONSTRAINT chk_support_messages_not_blank CHECK (length(btrim(message)) > 0),
    -- only platform staff can write internal notes
    CONSTRAINT chk_support_messages_internal_staff_only CHECK (is_internal = FALSE OR sender_type = 'PLATFORM_ADMIN')
);

CREATE INDEX idx_support_messages_ticket_created ON support_ticket_messages (ticket_id, created_at, id);

-- 5. Attachments (metadata; bytes live in private storage) -----------------
CREATE TABLE support_ticket_attachments (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id         UUID         NOT NULL,
    message_id        UUID         NULL,
    uploaded_by_type  VARCHAR(20)  NOT NULL,
    uploaded_by       UUID         NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    storage_key       VARCHAR(255) NOT NULL,
    content_type      VARCHAR(100) NOT NULL,
    file_size         BIGINT       NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_support_attachments_ticket
        FOREIGN KEY (ticket_id) REFERENCES support_tickets (id) ON DELETE CASCADE,
    CONSTRAINT fk_support_attachments_message
        FOREIGN KEY (message_id) REFERENCES support_ticket_messages (id) ON DELETE SET NULL,
    CONSTRAINT uq_support_attachments_storage_key UNIQUE (storage_key),
    CONSTRAINT chk_support_attachments_size CHECK (file_size > 0),
    CONSTRAINT chk_support_attachments_uploader_type CHECK (uploaded_by_type IN ('SCHOOL_USER', 'PLATFORM_ADMIN'))
);

CREATE INDEX idx_support_attachments_ticket  ON support_ticket_attachments (ticket_id, created_at);
CREATE INDEX idx_support_attachments_message ON support_ticket_attachments (message_id) WHERE message_id IS NOT NULL;

-- 6. History (append-only) ---------------------------------------------------
CREATE TABLE support_ticket_history (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id  UUID        NOT NULL,
    actor_type VARCHAR(20) NOT NULL,
    actor_id   UUID        NOT NULL,
    action     VARCHAR(30) NOT NULL,
    old_value  VARCHAR(100) NULL,
    new_value  VARCHAR(100) NULL,
    note       VARCHAR(1000) NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_support_history_ticket
        FOREIGN KEY (ticket_id) REFERENCES support_tickets (id) ON DELETE CASCADE,
    CONSTRAINT chk_support_history_actor_type CHECK (actor_type IN ('SCHOOL_USER', 'PLATFORM_ADMIN')),
    CONSTRAINT chk_support_history_action CHECK (action IN (
        'CREATED', 'STATUS_CHANGED', 'PRIORITY_CHANGED', 'ASSIGNED', 'UNASSIGNED',
        'RESOLVED', 'CLOSED', 'REOPENED'))
);

CREATE INDEX idx_support_history_ticket_created ON support_ticket_history (ticket_id, created_at, id);

-- History rows can only be inserted. UPDATE is always rejected; DELETE is
-- rejected too, except when it is the cascade of deleting the whole ticket
-- (or organization), which runs at trigger depth > 1.
CREATE FUNCTION support_ticket_history_append_only() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' AND pg_trigger_depth() > 1 THEN
        RETURN OLD;
    END IF;
    RAISE EXCEPTION 'support_ticket_history is append-only (% rejected)', TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_support_history_append_only
    BEFORE UPDATE OR DELETE ON support_ticket_history
    FOR EACH ROW EXECUTE FUNCTION support_ticket_history_append_only();
