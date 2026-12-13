package com.empuci.school_mgt_system.modules.careers.migration;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Source contract tests for the immutable careers permission migrations V76-V78.
 * These verify the SQL and permission-code parity; they do not apply migrations.
 */
class CareersPermissionMigrationContractTest {

    private static final String[] CAREER_CODES = {
            "CAREER_VACANCY_VIEW",
            "CAREER_VACANCY_MANAGE",
            "CAREER_APPLICATION_VIEW",
            "CAREER_APPLICATION_MANAGE",
            "CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES"
    };

    private String migration(String name) throws Exception {
        Path path = Path.of("src/main/resources/db/migration/" + name);
        assertThat(path).exists();
        return Files.readString(path);
    }

    @Test
    void v76DefinesTheFourBaseRecruitmentPermissions() throws Exception {
        String sql = migration("V76__careers_recruitment_management.sql");
        for (String code : CAREER_CODES) {
            if (code.equals("CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES")) continue;
            assertThat(sql).contains("'" + code + "'");
        }
        assertThat(sql).contains("ON CONFLICT (code) DO NOTHING");
    }

    @Test
    void v77DefinesTheSchoolWidePermission() throws Exception {
        String sql = migration("V77__careers_recruitment_schoolwide_permission.sql");
        assertThat(sql).contains("'CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES'");
        assertThat(sql).contains("ON CONFLICT (code) DO NOTHING");
    }

    @Test
    void v78GrantsExactlyFiveCareerPermissionsToSchoolOwner() throws Exception {
        String sql = migration("V78__grant_careers_permissions_to_school_owner.sql");
        assertThat(sql).contains("WHERE r.name = 'SCHOOL_OWNER'");
        assertThat(sql).contains("ON CONFLICT DO NOTHING");
        assertThat(sql).doesNotContain("LIKE 'CAREER_%'");

        long grants = sql.lines()
                .map(String::trim)
                .filter(line -> line.startsWith("'CAREER_"))
                .count();
        assertThat(grants).isEqualTo(5);
        for (String code : CAREER_CODES) {
            assertThat(sql).contains("'" + code + "'");
        }
        assertThat(sql).doesNotContain("'SCHOOL_ADMIN'");
        assertThat(sql).doesNotContain("'TEACHER'");
    }

    @Test
    void permissionCodesMatchBackendConstantsAndFrontendCatalog() throws Exception {
        String vacancyService = Files.readString(Path.of(
                "src/main/java/com/empuci/school_mgt_system/modules/careers/vacancy/service/SchoolCareerVacancyService.java"));
        String applicationService = Files.readString(Path.of(
                "src/main/java/com/empuci/school_mgt_system/modules/careers/recruitment/service/SchoolRecruitmentApplicationService.java"));
        String frontendCodes = Files.readString(Path.of(
                "../school-os-frontend/src/lib/permissions/codes.ts"));

        assertThat(vacancyService).contains("CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES");
        assertThat(applicationService).contains("CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES");
        for (String code : CAREER_CODES) {
            assertThat(frontendCodes).contains("'" + code + "'");
        }
    }
}
