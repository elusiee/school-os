-- =====================================================================
-- Legal documents, acceptance records, settings and data-subject requests.
-- (The installer gives this file the next free Flyway version number.)
-- =====================================================================

-- 1. School permissions ------------------------------------------------
INSERT INTO permissions (code, name, description, module)
VALUES
    ('LEGAL_VIEW',   'View Legal Acceptances', 'View which legal documents the school has accepted.', 'LEGAL'),
    ('LEGAL_ACCEPT', 'Accept Legal Agreements', 'Accept agreements (Master Service Agreement, Data Processing Agreement) on behalf of the school.', 'LEGAL')
ON CONFLICT (code) DO NOTHING;

-- Owner, administrator and principal system roles only (accepting on behalf of the school is a school-owner act).
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         JOIN permissions p ON p.code IN ('LEGAL_VIEW', 'LEGAL_ACCEPT')
WHERE r.is_system_role = TRUE
  AND r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 2. Documents -------------------------------------------------------------
CREATE TABLE legal_documents (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    doc_key             VARCHAR(60)  NOT NULL,
    title               VARCHAR(200) NOT NULL,
    description         TEXT         NULL,
    category            VARCHAR(30)  NOT NULL,
    acceptance_scope    VARCHAR(15)  NOT NULL DEFAULT 'NONE',
    requires_acceptance BOOLEAN      NOT NULL DEFAULT FALSE,
    is_public           BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by          UUID         NULL,            -- platform admin id (admin DB, no FK)
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_legal_documents_key UNIQUE (doc_key),
    CONSTRAINT chk_legal_documents_key CHECK (doc_key ~ '^[A-Z][A-Z0-9_]{2,59}$'),
    CONSTRAINT chk_legal_documents_scope CHECK (acceptance_scope IN ('USER', 'ORGANIZATION', 'NONE')),
    CONSTRAINT chk_legal_documents_accept CHECK (requires_acceptance = FALSE OR acceptance_scope <> 'NONE')
);

-- 3. Versions (immutable once published) -----------------------------------------
CREATE TABLE legal_document_versions (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id      UUID         NOT NULL,
    version_label    VARCHAR(30)  NOT NULL,
    status           VARCHAR(12)  NOT NULL DEFAULT 'DRAFT',
    content          TEXT         NOT NULL,           -- markdown with {{placeholders}}
    rendered_content TEXT         NULL,               -- final text, fixed at publish time
    content_hash     VARCHAR(64)  NULL,               -- SHA-256 of rendered_content
    change_summary   VARCHAR(1000) NULL,
    effective_date   DATE         NULL,
    published_at     TIMESTAMPTZ  NULL,
    published_by     UUID         NULL,
    created_by       UUID         NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_legal_versions_document FOREIGN KEY (document_id) REFERENCES legal_documents (id) ON DELETE CASCADE,
    CONSTRAINT uq_legal_versions_label UNIQUE (document_id, version_label),
    CONSTRAINT chk_legal_versions_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'RETIRED')),
    CONSTRAINT chk_legal_versions_published CHECK (
        status = 'DRAFT'
        OR (rendered_content IS NOT NULL AND content_hash IS NOT NULL AND published_at IS NOT NULL AND effective_date IS NOT NULL)),
    CONSTRAINT chk_legal_versions_content_not_blank CHECK (length(btrim(content)) > 0)
);

-- At most ONE published version per document.
CREATE UNIQUE INDEX uq_legal_one_published ON legal_document_versions (document_id) WHERE status = 'PUBLISHED';
CREATE INDEX idx_legal_versions_document ON legal_document_versions (document_id, created_at DESC);

-- A published or retired version can never be edited or deleted: only PUBLISHED -> RETIRED is allowed.
CREATE FUNCTION legal_versions_immutable() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF OLD.status <> 'DRAFT' AND pg_trigger_depth() <= 1 THEN
            RAISE EXCEPTION 'A % legal document version cannot be deleted', OLD.status;
        END IF;
        RETURN OLD;
    END IF;
    IF OLD.status <> 'DRAFT' THEN
        IF NEW.content IS DISTINCT FROM OLD.content
           OR NEW.rendered_content IS DISTINCT FROM OLD.rendered_content
           OR NEW.content_hash IS DISTINCT FROM OLD.content_hash
           OR NEW.version_label IS DISTINCT FROM OLD.version_label
           OR NEW.effective_date IS DISTINCT FROM OLD.effective_date
           OR NEW.published_at IS DISTINCT FROM OLD.published_at
           OR NEW.document_id IS DISTINCT FROM OLD.document_id THEN
            RAISE EXCEPTION 'A published legal document version is immutable; publish a new version instead';
        END IF;
        IF OLD.status = 'RETIRED' AND NEW.status <> 'RETIRED' THEN
            RAISE EXCEPTION 'A retired legal document version cannot be published again';
        END IF;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_legal_versions_immutable
    BEFORE UPDATE OR DELETE ON legal_document_versions
    FOR EACH ROW EXECUTE FUNCTION legal_versions_immutable();

-- 4. Acceptances (append-only evidence) ------------------------------------------
CREATE TABLE legal_acceptances (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    version_id      UUID         NOT NULL,
    organization_id UUID         NOT NULL,
    user_id         UUID         NOT NULL,
    scope           VARCHAR(15)  NOT NULL,
    content_hash    VARCHAR(64)  NOT NULL,
    ip_address      VARCHAR(64)  NULL,
    user_agent      VARCHAR(300) NULL,
    accepted_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_legal_acceptances_version FOREIGN KEY (version_id) REFERENCES legal_document_versions (id),
    CONSTRAINT fk_legal_acceptances_org     FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE CASCADE,
    CONSTRAINT fk_legal_acceptances_user    FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_legal_acceptances_scope  CHECK (scope IN ('USER', 'ORGANIZATION'))
);

-- A user accepts a version once; a school accepts a version once (by whoever accepted for it).
CREATE UNIQUE INDEX uq_legal_acceptance_user ON legal_acceptances (version_id, user_id) WHERE scope = 'USER';
CREATE UNIQUE INDEX uq_legal_acceptance_org  ON legal_acceptances (version_id, organization_id) WHERE scope = 'ORGANIZATION';
CREATE INDEX idx_legal_acceptances_org ON legal_acceptances (organization_id, accepted_at DESC);

CREATE FUNCTION legal_acceptances_append_only() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'DELETE' AND pg_trigger_depth() > 1 THEN
        RETURN OLD;                                   -- cascade of deleting a school or user
    END IF;
    RAISE EXCEPTION 'legal_acceptances is append-only (% rejected)', TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_legal_acceptances_append_only
    BEFORE UPDATE OR DELETE ON legal_acceptances
    FOR EACH ROW EXECUTE FUNCTION legal_acceptances_append_only();

-- 5. Settings: the values that fill the {{placeholders}} ----------------------------
CREATE TABLE legal_settings (
    setting_key   VARCHAR(60)  PRIMARY KEY,
    setting_value TEXT         NULL,                  -- NULL = not set yet (blocks publishing); '' = deliberately empty
    description   VARCHAR(400) NULL,
    updated_by    UUID         NULL,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_legal_settings_key CHECK (setting_key ~ '^[a-z][a-z0-9_]{1,59}$')
);

-- 6. Data-subject requests (access / correction / deletion ...) --------------------
CREATE SEQUENCE data_subject_request_seq START WITH 1000 INCREMENT BY 1;

CREATE TABLE data_subject_requests (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reference         VARCHAR(20)  NOT NULL,
    organization_id   UUID         NULL,
    user_id           UUID         NULL,
    requester_name    VARCHAR(120) NOT NULL,
    requester_email   VARCHAR(254) NOT NULL,
    requester_phone   VARCHAR(40)  NULL,
    relationship      VARCHAR(12)  NOT NULL,
    school_name       VARCHAR(200) NULL,
    request_type      VARCHAR(15)  NOT NULL,
    details           TEXT         NULL,
    status            VARCHAR(20)  NOT NULL DEFAULT 'RECEIVED',
    identity_verified BOOLEAN      NOT NULL DEFAULT FALSE,
    assigned_to       UUID         NULL,              -- platform admin id (admin DB, no FK)
    resolution_note   TEXT         NULL,
    due_at            TIMESTAMPTZ  NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at      TIMESTAMPTZ  NULL,

    CONSTRAINT uq_dsr_reference UNIQUE (reference),
    CONSTRAINT fk_dsr_org  FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE SET NULL,
    CONSTRAINT fk_dsr_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_dsr_relationship CHECK (relationship IN ('PARENT', 'STUDENT', 'STAFF', 'OTHER')),
    CONSTRAINT chk_dsr_type CHECK (request_type IN ('ACCESS', 'CORRECTION', 'DELETION', 'RESTRICTION', 'PORTABILITY', 'OBJECTION', 'OTHER')),
    CONSTRAINT chk_dsr_status CHECK (status IN ('RECEIVED', 'IN_REVIEW', 'FORWARDED_TO_SCHOOL', 'COMPLETED', 'REJECTED')),
    CONSTRAINT chk_dsr_closed CHECK (status NOT IN ('COMPLETED', 'REJECTED') OR (completed_at IS NOT NULL AND resolution_note IS NOT NULL))
);

CREATE INDEX idx_dsr_status_due ON data_subject_requests (status, due_at);
CREATE INDEX idx_dsr_email      ON data_subject_requests (lower(requester_email), created_at DESC);
CREATE INDEX idx_dsr_org        ON data_subject_requests (organization_id) WHERE organization_id IS NOT NULL;
