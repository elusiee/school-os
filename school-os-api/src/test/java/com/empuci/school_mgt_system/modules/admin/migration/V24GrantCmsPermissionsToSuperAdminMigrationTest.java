package com.empuci.school_mgt_system.modules.admin.migration;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Contract test for the CMS->SUPER_ADMIN grant migration.
 * This checks the migration source contains the required explicit grants and safeguards.
 * It does NOT prove database execution behavior (no DB/Flyway runtime in this unit test).
 */
class V24GrantCmsPermissionsToSuperAdminMigrationTest {

    @Test
    void migrationGrantsExactlyTheElevenCmsPermissionsToSuperAdmin() throws Exception {
        Path migration = Path.of("src/main/resources/db/migration-admin/V24__grant_cms_permissions_to_super_admin.sql");
        assertThat(migration).exists();

        String sql = Files.readString(migration);

        assertThat(sql).contains("WHERE r.code = 'SUPER_ADMIN'");
        assertThat(sql).contains("ON CONFLICT DO NOTHING");
        assertThat(sql).contains("RAISE EXCEPTION 'SUPER_ADMIN role is missing; cannot grant CMS permissions.'");
        assertThat(sql).contains("Required CMS permissions are missing");

        // Explicitly enumerated CMS permissions (all 11 from V22/controller).
        assertThat(sql).contains("'CMS_PAGE_VIEW'");
        assertThat(sql).contains("'CMS_PAGE_CREATE'");
        assertThat(sql).contains("'CMS_PAGE_EDIT'");
        assertThat(sql).contains("'CMS_PAGE_PUBLISH'");
        assertThat(sql).contains("'CMS_PAGE_DELETE'");
        assertThat(sql).contains("'CMS_MEDIA_VIEW'");
        assertThat(sql).contains("'CMS_MEDIA_UPLOAD'");
        assertThat(sql).contains("'CMS_MEDIA_DELETE'");
        assertThat(sql).contains("'CMS_NAV_EDIT'");
        assertThat(sql).contains("'CMS_SETTINGS_EDIT'");
        assertThat(sql).contains("'CMS_REVISION_RESTORE'");

        // Must not broaden by wildcard grant.
        assertThat(sql).doesNotContain("LIKE 'CMS_%'");
        // Must only target/grant to SUPER_ADMIN role (no changes to other CMS roles).
        assertThat(sql).doesNotContain("WHERE r.code = 'WEBSITE_EDITOR'");
        assertThat(sql).doesNotContain("WHERE r.code = 'WEBSITE_PUBLISHER'");
    }
}
