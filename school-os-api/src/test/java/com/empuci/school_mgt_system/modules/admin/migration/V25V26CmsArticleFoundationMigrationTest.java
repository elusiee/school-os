package com.empuci.school_mgt_system.modules.admin.migration;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class V25V26CmsArticleFoundationMigrationTest {

    @Test
    void v25CreatesRequiredArticleTablesAndConstraints() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration-admin/V25__cms_articles_foundation.sql"));

        // Core tables
        assertThat(sql).contains("CREATE TABLE cms_articles");
        assertThat(sql).contains("CREATE TABLE cms_article_versions");
        assertThat(sql).contains("CREATE TABLE cms_article_categories");
        assertThat(sql).contains("CREATE TABLE cms_article_tags");
        assertThat(sql).contains("CREATE TABLE cms_article_category_map");
        assertThat(sql).contains("CREATE TABLE cms_article_tag_map");
        assertThat(sql).contains("CREATE TABLE cms_article_version_categories");
        assertThat(sql).contains("CREATE TABLE cms_article_version_tags");
        assertThat(sql).contains("CREATE TABLE cms_article_version_media_refs");
        assertThat(sql).contains("CREATE TABLE cms_article_slug_registry");
        assertThat(sql).contains("CREATE TABLE cms_article_schedule_attempts");

        // Article workflow statuses (all approved)
        for (String status : new String[]{"DRAFT", "PUBLISHED", "PUBLISHED_SCHEDULED", "SCHEDULED", "SCHEDULE_FAILED", "ARCHIVED"}) {
            assertThat(sql).contains("'" + status + "'");
        }

        // Retry config / locking
        assertThat(sql).contains("schedule_retry_generation");
        assertThat(sql).contains("schedule_max_attempts        INTEGER NOT NULL DEFAULT 5");
        assertThat(sql).contains("chk_cms_articles_schedule_max_attempts");
        assertThat(sql).contains("BETWEEN 1 AND 10");
        assertThat(sql).contains("row_version");

        // Version immutability model (DB trigger blocks content mutation; lifecycle metadata allowed)
        assertThat(sql).contains("blocks_json");
        assertThat(sql).contains("JSONB NOT NULL DEFAULT '[]'::jsonb");
        assertThat(sql).contains("CREATE OR REPLACE FUNCTION cms_article_versions_immutable_guard()");
        assertThat(sql).contains("CREATE TRIGGER trg_cms_article_versions_immutable");
        assertThat(sql).contains("BEFORE UPDATE ON cms_article_versions");
        assertThat(sql).contains("cms_article_versions content snapshot is immutable");
        assertThat(sql).doesNotContain("NEW.status IS DISTINCT FROM OLD.status");
        assertThat(sql).doesNotContain("NEW.promoted_at IS DISTINCT FROM OLD.promoted_at");
        assertThat(sql).doesNotContain("NEW.published_at IS DISTINCT FROM OLD.published_at");
        assertThat(sql).doesNotContain("NEW.scheduled_at IS DISTINCT FROM OLD.scheduled_at");


        // cover/featured snapshot fields
        assertThat(sql).contains("cover_media_key     VARCHAR(255) NULL");
        assertThat(sql).contains("featured            BOOLEAN NOT NULL DEFAULT FALSE");
        assertThat(sql).contains("fk_cms_article_versions_cover_media");
        assertThat(sql).contains("FOREIGN KEY (cover_media_key) REFERENCES cms_media (storage_key) ON DELETE RESTRICT");
        // media refs usage
        assertThat(sql).contains("usage              VARCHAR(10) NOT NULL DEFAULT 'BODY'");
        assertThat(sql).contains("PRIMARY KEY (article_version_id, media_storage_key, usage)");
        assertThat(sql).contains("chk_cms_article_version_media_refs_usage");

        // FK/integrity
        assertThat(sql).contains("uq_cms_article_versions_article_no");
        assertThat(sql).contains("REFERENCES cms_article_versions");
        assertThat(sql).contains("REFERENCES cms_media (storage_key) ON DELETE RESTRICT");
        assertThat(sql).contains("ON DELETE RESTRICT"); // category/tag map protection
        assertThat(sql).contains("ON DELETE SET NULL"); // taxonomy snapshot historical preservation
    }

    @Test
    void v25SlugRegistryUsesApprovedSlugPkModel() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration-admin/V25__cms_articles_foundation.sql"));

        assertThat(sql).contains("slug                  VARCHAR(200) PRIMARY KEY");
        assertThat(sql).contains("published_version_id  UUID NULL");
        assertThat(sql).contains("scheduled_version_id  UUID NULL");
        assertThat(sql).contains("chk_cms_article_slug_registry_has_version");
        // One owner per slug is enforced by PK on slug.
        assertThat(sql).contains("CREATE TABLE cms_article_slug_registry");
        // Same-slug replacement: single row can hold both published and scheduled version ids.
        // Different-slug replacement: separate row per slug (PK) preserves old published slug row.
        assertThat(sql).doesNotContain("claim_type");
    }

    @Test
    void v25ScheduleAttemptsIncludeRequiredHistoryFields() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration-admin/V25__cms_articles_foundation.sql"));

        for (String field : new String[]{
                "scheduled_version_id", "retry_generation", "attempt_no", "status",
                "claimed_by", "claimed_at", "lease_expires_at", "started_at",
                "completed_at", "outcome", "error_message", "scheduled_at_snapshot", "created_at"
        }) {
            assertThat(sql).contains(field);
        }
        for (String status : new String[]{"CLAIMED", "SUCCEEDED", "FAILED", "EXPIRED"}) {
            assertThat(sql).contains("'" + status + "'");
        }
        assertThat(sql).contains("uq_cms_article_schedule_attempts_article_gen_attempt");
        assertThat(sql).contains("UNIQUE (article_id, retry_generation, attempt_no)");
        assertThat(sql).contains("ux_cms_article_schedule_attempts_active_claim");
        // history preserved across generations (unique is per generation+attempt, not global)
        assertThat(sql).contains("idx_cms_article_schedule_attempts_article");
    }

    @Test
    void v25ImmutabilityTriggerGuardsContentColumns() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration-admin/V25__cms_articles_foundation.sql"));
        // immutable content/snapshot columns guarded
        for (String col : new String[]{"article_id","version_no","title","slug","excerpt","blocks_json","cover_media_key","featured","seo_title","seo_meta_description","og_title","og_description","og_image","canonical_url","is_indexable","author_name","author_admin_id","created_at","created_by"}) {
            assertThat(sql).contains("NEW." + col + " IS DISTINCT FROM OLD." + col);
        }
        // lifecycle metadata explicitly not guarded
        for (String col : new String[]{"status","promoted_at","published_at","scheduled_at"}) {
            assertThat(sql).doesNotContain("NEW." + col + " IS DISTINCT FROM OLD." + col);
        }
    }

    @Test
    void v25TaxonomyDeletionRulesAreSchemaSafe() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration-admin/V25__cms_articles_foundation.sql"));
        // active draft maps block deletion while referenced
        assertThat(sql).contains("fk_cms_article_category_map_category");
        assertThat(sql).contains("FOREIGN KEY (category_id) REFERENCES cms_article_categories (id) ON DELETE RESTRICT");
        assertThat(sql).contains("fk_cms_article_tag_map_tag");
        assertThat(sql).contains("FOREIGN KEY (tag_id) REFERENCES cms_article_tags (id) ON DELETE RESTRICT");
        // historical snapshots retain copied names/slugs and only null FK on master delete
        assertThat(sql).contains("category_name      VARCHAR(150) NOT NULL");
        assertThat(sql).contains("category_slug      VARCHAR(150) NOT NULL");
        assertThat(sql).contains("tag_name           VARCHAR(100) NOT NULL");
        assertThat(sql).contains("tag_slug           VARCHAR(100) NOT NULL");
        assertThat(sql).contains("FOREIGN KEY (category_id) REFERENCES cms_article_categories (id) ON DELETE SET NULL");
        assertThat(sql).contains("FOREIGN KEY (tag_id) REFERENCES cms_article_tags (id) ON DELETE SET NULL");
        // draft map tables are separate from version snapshots (deleting map row removes restriction)
        assertThat(sql).contains("CREATE TABLE cms_article_category_map");
        assertThat(sql).contains("CREATE TABLE cms_article_version_categories");
    }
    @Test
    void v26SeedsArticlePermissionsAndRoleGrants() throws Exception {
        String sql = Files.readString(Path.of("src/main/resources/db/migration-admin/V26__cms_article_permissions.sql"));

        for (String code : new String[]{
                "CMS_ARTICLE_VIEW","CMS_ARTICLE_CREATE","CMS_ARTICLE_EDIT","CMS_ARTICLE_PUBLISH",
                "CMS_ARTICLE_ARCHIVE","CMS_ARTICLE_HARD_DELETE","CMS_ARTICLE_REVISION_RESTORE",
                "CMS_ARTICLE_CATEGORY_MANAGE","CMS_ARTICLE_TAG_MANAGE"
        }) {
            assertThat(sql).contains("'" + code + "'");
        }

        assertThat(sql).contains("WHERE r.code = 'SUPER_ADMIN'");
        assertThat(sql).contains("WHERE r.code = 'WEBSITE_PUBLISHER'");
        assertThat(sql).contains("WHERE r.code = 'WEBSITE_EDITOR'");
        assertThat(sql).contains("Required CMS article permissions are missing");
        assertThat(sql).doesNotContain("LIKE 'CMS_ARTICLE_%'");
    }
}
