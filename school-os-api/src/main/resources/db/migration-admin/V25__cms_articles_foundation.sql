-- =====================================================================
-- Stage 3: Blog/News (CMS Articles) database foundation.
-- Additive only. No existing CMS tables modified.
--
-- Design decisions (per approved spec):
-- - cms_articles holds mutable workflow state and version pointers.
-- - cms_article_versions holds immutable content snapshots.
-- - Version taxonomy/media refs are snapshot-specific.
-- - Slug ownership enforced via cms_article_slug_registry (slug PK).
-- - Schedule attempts are durable (claim/lease/outcome/retry generation).
-- =====================================================================

-- 1. Articles (mutable workflow state) -----------------------------------
CREATE TABLE cms_articles (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug                        VARCHAR(200) NOT NULL,
    status                      VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    current_published_version_id UUID NULL,
    current_draft_version_id     UUID NULL,
    scheduled_version_id         UUID NULL,
    author_name                  VARCHAR(200),
    author_admin_id              UUID NULL,
    published_at                 TIMESTAMPTZ NULL,
    scheduled_at                 TIMESTAMPTZ NULL,
    archived_at                  TIMESTAMPTZ NULL,
    schedule_retry_generation    INTEGER NOT NULL DEFAULT 0,
    schedule_max_attempts        INTEGER NOT NULL DEFAULT 5,
    row_version                  BIGINT NOT NULL DEFAULT 0,
    created_at                   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by                   UUID NULL,
    updated_at                   TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by                   UUID NULL,

    CONSTRAINT chk_cms_articles_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'PUBLISHED_SCHEDULED', 'SCHEDULED', 'SCHEDULE_FAILED', 'ARCHIVED')),
    CONSTRAINT chk_cms_articles_retry_generation
        CHECK (schedule_retry_generation >= 0),
    CONSTRAINT chk_cms_articles_schedule_max_attempts
        CHECK (schedule_max_attempts BETWEEN 1 AND 10),
    CONSTRAINT chk_cms_articles_row_version
        CHECK (row_version >= 0),
    CONSTRAINT chk_cms_articles_slug_format
        CHECK (slug ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$')
);

CREATE INDEX idx_cms_articles_status ON cms_articles (status);
CREATE INDEX idx_cms_articles_published_at ON cms_articles (published_at DESC);
CREATE INDEX idx_cms_articles_scheduled_at ON cms_articles (scheduled_at) WHERE scheduled_at IS NOT NULL;
CREATE INDEX idx_cms_articles_updated_at ON cms_articles (updated_at DESC);

-- 2. Article versions (immutable content snapshots) ----------------------
CREATE TABLE cms_article_versions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    article_id          UUID NOT NULL,
    version_no          INTEGER NOT NULL,
    status              VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    title               VARCHAR(300) NOT NULL,
    slug                VARCHAR(200) NOT NULL,
    excerpt             TEXT,
    blocks_json         JSONB NOT NULL DEFAULT '[]'::jsonb,
    cover_media_key     VARCHAR(255) NULL,
    featured            BOOLEAN NOT NULL DEFAULT FALSE,
    seo_title           VARCHAR(300),
    seo_meta_description TEXT,
    og_title            VARCHAR(300),
    og_description      TEXT,
    og_image            VARCHAR(500),
    canonical_url       VARCHAR(500),
    is_indexable        BOOLEAN NOT NULL DEFAULT TRUE,
    author_name         VARCHAR(200),
    author_admin_id     UUID NULL,
    published_at        TIMESTAMPTZ NULL,
    scheduled_at        TIMESTAMPTZ NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by          UUID NULL,
    promoted_at         TIMESTAMPTZ NULL,

    CONSTRAINT fk_cms_article_versions_article
        FOREIGN KEY (article_id) REFERENCES cms_articles (id) ON DELETE CASCADE,
    CONSTRAINT uq_cms_article_versions_article_no
        UNIQUE (article_id, version_no),
    CONSTRAINT chk_cms_article_versions_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT chk_cms_article_versions_version_no
        CHECK (version_no > 0),
    CONSTRAINT chk_cms_article_versions_slug_format
        CHECK (slug ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$'),
    CONSTRAINT fk_cms_article_versions_cover_media
        FOREIGN KEY (cover_media_key) REFERENCES cms_media (storage_key) ON DELETE RESTRICT
);

CREATE INDEX idx_cms_article_versions_article ON cms_article_versions (article_id, version_no DESC);
CREATE INDEX idx_cms_article_versions_status ON cms_article_versions (status);

-- Article version pointers (added after versions table exists)
ALTER TABLE cms_articles
    ADD CONSTRAINT fk_cms_articles_published_version
        FOREIGN KEY (current_published_version_id) REFERENCES cms_article_versions (id) ON DELETE SET NULL,
    ADD CONSTRAINT fk_cms_articles_draft_version
        FOREIGN KEY (current_draft_version_id) REFERENCES cms_article_versions (id) ON DELETE SET NULL,
    ADD CONSTRAINT fk_cms_articles_scheduled_version
        FOREIGN KEY (scheduled_version_id) REFERENCES cms_article_versions (id) ON DELETE SET NULL;

CREATE INDEX idx_cms_articles_published_version ON cms_articles (current_published_version_id);
CREATE INDEX idx_cms_articles_draft_version ON cms_articles (current_draft_version_id);
CREATE INDEX idx_cms_articles_scheduled_version ON cms_articles (scheduled_version_id);

-- 3. Categories (managed master records) ---------------------------------
CREATE TABLE cms_article_categories (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(150) NOT NULL,
    slug        VARCHAR(150) NOT NULL,
    description TEXT,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  UUID NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by  UUID NULL,

    CONSTRAINT uq_cms_article_categories_slug UNIQUE (slug),
    CONSTRAINT chk_cms_article_categories_slug_format
        CHECK (slug ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$')
);

CREATE INDEX idx_cms_article_categories_active ON cms_article_categories (is_active, name);

-- 4. Tags (managed master records) ---------------------------------------
CREATE TABLE cms_article_tags (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(100) NOT NULL,
    slug        VARCHAR(100) NOT NULL,
    is_active   BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  UUID NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by  UUID NULL,

    CONSTRAINT uq_cms_article_tags_slug UNIQUE (slug),
    CONSTRAINT chk_cms_article_tags_slug_format
        CHECK (slug ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$')
);

CREATE INDEX idx_cms_article_tags_active ON cms_article_tags (is_active, name);

-- 5. Current draft/article category map (active draft selection) ----------
CREATE TABLE cms_article_category_map (
    article_id  UUID NOT NULL,
    category_id UUID NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (article_id, category_id),
    CONSTRAINT fk_cms_article_category_map_article
        FOREIGN KEY (article_id) REFERENCES cms_articles (id) ON DELETE CASCADE,
    CONSTRAINT fk_cms_article_category_map_category
        FOREIGN KEY (category_id) REFERENCES cms_article_categories (id) ON DELETE RESTRICT
);

CREATE INDEX idx_cms_article_category_map_category ON cms_article_category_map (category_id);

-- 6. Current draft/article tag map ---------------------------------------
CREATE TABLE cms_article_tag_map (
    article_id UUID NOT NULL,
    tag_id     UUID NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (article_id, tag_id),
    CONSTRAINT fk_cms_article_tag_map_article
        FOREIGN KEY (article_id) REFERENCES cms_articles (id) ON DELETE CASCADE,
    CONSTRAINT fk_cms_article_tag_map_tag
        FOREIGN KEY (tag_id) REFERENCES cms_article_tags (id) ON DELETE RESTRICT
);

CREATE INDEX idx_cms_article_tag_map_tag ON cms_article_tag_map (tag_id);

-- 7. Version category snapshots (immutable taxonomy snapshot per revision) -
CREATE TABLE cms_article_version_categories (
    article_version_id UUID NOT NULL,
    category_id        UUID NULL,
    category_name      VARCHAR(150) NOT NULL,
    category_slug      VARCHAR(150) NOT NULL,
    sort_order         INTEGER NOT NULL DEFAULT 0,

    PRIMARY KEY (article_version_id, category_slug),
    CONSTRAINT fk_cms_article_version_categories_version
        FOREIGN KEY (article_version_id) REFERENCES cms_article_versions (id) ON DELETE CASCADE,
    CONSTRAINT fk_cms_article_version_categories_category
        FOREIGN KEY (category_id) REFERENCES cms_article_categories (id) ON DELETE SET NULL,
    CONSTRAINT chk_cms_article_version_categories_sort
        CHECK (sort_order >= 0)
);

CREATE INDEX idx_cms_article_version_categories_category ON cms_article_version_categories (category_id);

-- 8. Version tag snapshots ------------------------------------------------
CREATE TABLE cms_article_version_tags (
    article_version_id UUID NOT NULL,
    tag_id             UUID NULL,
    tag_name           VARCHAR(100) NOT NULL,
    tag_slug           VARCHAR(100) NOT NULL,
    sort_order         INTEGER NOT NULL DEFAULT 0,

    PRIMARY KEY (article_version_id, tag_slug),
    CONSTRAINT fk_cms_article_version_tags_version
        FOREIGN KEY (article_version_id) REFERENCES cms_article_versions (id) ON DELETE CASCADE,
    CONSTRAINT fk_cms_article_version_tags_tag
        FOREIGN KEY (tag_id) REFERENCES cms_article_tags (id) ON DELETE SET NULL,
    CONSTRAINT chk_cms_article_version_tags_sort
        CHECK (sort_order >= 0)
);

CREATE INDEX idx_cms_article_version_tags_tag ON cms_article_version_tags (tag_id);

-- 9. Version-specific media refs (protects media used by any revision) ----
CREATE TABLE cms_article_version_media_refs (
    article_version_id UUID NOT NULL,
    media_storage_key  VARCHAR(255) NOT NULL,
    usage              VARCHAR(10) NOT NULL DEFAULT 'BODY',
    created_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    PRIMARY KEY (article_version_id, media_storage_key, usage),
    CONSTRAINT fk_cms_article_version_media_refs_version
        FOREIGN KEY (article_version_id) REFERENCES cms_article_versions (id) ON DELETE CASCADE,
    CONSTRAINT fk_cms_article_version_media_refs_media
        FOREIGN KEY (media_storage_key) REFERENCES cms_media (storage_key) ON DELETE RESTRICT,
    CONSTRAINT chk_cms_article_version_media_refs_usage
        CHECK (usage IN ('COVER', 'BODY'))
);

CREATE INDEX idx_cms_article_version_media_refs_media ON cms_article_version_media_refs (media_storage_key);

-- 10. Slug registry (one owner per slug; PK enforces invariant) -----------
-- A row represents slug ownership for one article.
-- published_version_id/scheduled_version_id allow same-slug replacement state.
-- Different-slug replacement reserves the new slug row while preserving the old
-- published slug row until successful promotion.
CREATE TABLE cms_article_slug_registry (
    slug                  VARCHAR(200) PRIMARY KEY,
    article_id            UUID NOT NULL,
    published_version_id  UUID NULL,
    scheduled_version_id  UUID NULL,
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_cms_article_slug_registry_article
        FOREIGN KEY (article_id) REFERENCES cms_articles (id) ON DELETE CASCADE,
    CONSTRAINT fk_cms_article_slug_registry_published_version
        FOREIGN KEY (published_version_id) REFERENCES cms_article_versions (id) ON DELETE SET NULL,
    CONSTRAINT fk_cms_article_slug_registry_scheduled_version
        FOREIGN KEY (scheduled_version_id) REFERENCES cms_article_versions (id) ON DELETE SET NULL,
    CONSTRAINT chk_cms_article_slug_registry_slug_format
        CHECK (slug ~ '^[a-z0-9]+(?:-[a-z0-9]+)*$'),
    CONSTRAINT chk_cms_article_slug_registry_has_version
        CHECK (published_version_id IS NOT NULL OR scheduled_version_id IS NOT NULL)
);

CREATE INDEX idx_cms_article_slug_registry_article ON cms_article_slug_registry (article_id);
CREATE INDEX idx_cms_article_slug_registry_published_version ON cms_article_slug_registry (published_version_id);
CREATE INDEX idx_cms_article_slug_registry_scheduled_version ON cms_article_slug_registry (scheduled_version_id);

-- 11. Schedule attempts (durable claim/lease/outcome history) -------------
CREATE TABLE cms_article_schedule_attempts (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    article_id            UUID NOT NULL,
    scheduled_version_id  UUID NOT NULL,
    retry_generation      INTEGER NOT NULL DEFAULT 0,
    attempt_no            INTEGER NOT NULL,
    status                VARCHAR(20) NOT NULL,
    claimed_by            VARCHAR(100),
    claimed_at            TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    lease_expires_at      TIMESTAMPTZ NULL,
    started_at            TIMESTAMPTZ NULL,
    completed_at          TIMESTAMPTZ NULL,
    outcome               VARCHAR(30),
    error_message         TEXT,
    scheduled_at_snapshot TIMESTAMPTZ NULL,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_cms_article_schedule_attempts_article
        FOREIGN KEY (article_id) REFERENCES cms_articles (id) ON DELETE CASCADE,
    CONSTRAINT fk_cms_article_schedule_attempts_version
        FOREIGN KEY (scheduled_version_id) REFERENCES cms_article_versions (id) ON DELETE CASCADE,
    CONSTRAINT chk_cms_article_schedule_attempts_status
        CHECK (status IN ('CLAIMED', 'SUCCEEDED', 'FAILED', 'EXPIRED')),
    CONSTRAINT chk_cms_article_schedule_attempts_retry_generation
        CHECK (retry_generation >= 0),
    CONSTRAINT chk_cms_article_schedule_attempts_attempt_no
        CHECK (attempt_no > 0),
    CONSTRAINT uq_cms_article_schedule_attempts_article_gen_attempt
        UNIQUE (article_id, retry_generation, attempt_no)
);

CREATE INDEX idx_cms_article_schedule_attempts_article ON cms_article_schedule_attempts (article_id, retry_generation, attempt_no DESC);
CREATE INDEX idx_cms_article_schedule_attempts_status ON cms_article_schedule_attempts (status, lease_expires_at);
-- At most one active CLAIMED attempt per article.
CREATE UNIQUE INDEX ux_cms_article_schedule_attempts_active_claim
    ON cms_article_schedule_attempts (article_id)
    WHERE status = 'CLAIMED';

-- 12. Immutability guard for version content snapshots -------------------
-- Content snapshots are immutable after insert. Only lifecycle metadata
-- (status, published_at, scheduled_at, promoted_at) may change.
CREATE OR REPLACE FUNCTION cms_article_versions_immutable_guard()
RETURNS trigger AS $$
BEGIN
    IF NEW.article_id IS DISTINCT FROM OLD.article_id
        OR NEW.version_no IS DISTINCT FROM OLD.version_no
        OR NEW.title IS DISTINCT FROM OLD.title
        OR NEW.slug IS DISTINCT FROM OLD.slug
        OR NEW.excerpt IS DISTINCT FROM OLD.excerpt
        OR NEW.blocks_json IS DISTINCT FROM OLD.blocks_json
        OR NEW.seo_title IS DISTINCT FROM OLD.seo_title
        OR NEW.seo_meta_description IS DISTINCT FROM OLD.seo_meta_description
        OR NEW.og_title IS DISTINCT FROM OLD.og_title
        OR NEW.og_description IS DISTINCT FROM OLD.og_description
        OR NEW.og_image IS DISTINCT FROM OLD.og_image
        OR NEW.canonical_url IS DISTINCT FROM OLD.canonical_url
        OR NEW.is_indexable IS DISTINCT FROM OLD.is_indexable
        OR NEW.cover_media_key IS DISTINCT FROM OLD.cover_media_key
        OR NEW.featured IS DISTINCT FROM OLD.featured
        OR NEW.author_name IS DISTINCT FROM OLD.author_name
        OR NEW.author_admin_id IS DISTINCT FROM OLD.author_admin_id
        OR NEW.created_at IS DISTINCT FROM OLD.created_at
        OR NEW.created_by IS DISTINCT FROM OLD.created_by
    THEN
        RAISE EXCEPTION 'cms_article_versions content snapshot is immutable; only lifecycle metadata may change';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_cms_article_versions_immutable
BEFORE UPDATE ON cms_article_versions
FOR EACH ROW
EXECUTE FUNCTION cms_article_versions_immutable_guard();
