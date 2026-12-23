package com.empuci.school_mgt_system.modules.academic.curriculum;

import org.junit.jupiter.api.Test;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class CurriculumFoundationMigrationContractTest {

    @Test
    void createsTenantScopedVersionedCurriculumAndAppendOnlyProgressHistory() throws Exception {
        String sql = migrationSql();

        assertThat(sql).contains(
                "CREATE TABLE curriculum_schemes",
                "CREATE TABLE curriculum_scheme_revisions",
                "CREATE TABLE curriculum_scheme_weeks",
                "CREATE TABLE curriculum_scheme_items",
                "CREATE TABLE curriculum_progress",
                "CREATE TABLE curriculum_progress_history",
                "FOREIGN KEY (organization_id, academic_session_id)",
                "FOREIGN KEY (organization_id, revision_id, academic_session_id, term_id, class_id, subject_id)",
                "CREATE TRIGGER trg_curriculum_progress_history_append_only",
                "BEFORE UPDATE OR DELETE ON curriculum_progress_history",
                "CREATE TRIGGER trg_curriculum_scheme_revision_history_protection",
                "OLD.status = 'PUBLISHED'",
                "NEW.status = 'SUPERSEDED'");
        assertThat(sql).doesNotContain(
                "BEFORE INSERT ON curriculum_progress_history",
                "INSERT INTO question_bank_topics",
                "DELETE FROM question_bank_topics",
                "UPDATE question_bank_version_topics");
    }

    @Test
    void seedsNarrowTeacherDefaultsAndDoesNotAssumeAWeekCount() throws Exception {
        String sql = migrationSql();

        assertThat(sql).contains(
                "'SCHEME_OF_WORK_VIEW'",
                "'CURRICULUM_PROGRESS_UPDATE'",
                "'CURRICULUM_PROGRESS_HISTORY_VIEW'",
                "r.name IN ('TEACHER', 'CLASS_TEACHER')",
                "r.name = 'PRINCIPAL'",
                "INSERT INTO role_permissions");
        assertThat(sql).doesNotContain("generate_series", "INSERT INTO curriculum_scheme_weeks");
    }

    @Test
    void registersCurriculumEntitiesAndRepositoriesWithTheSchoolPersistenceUnit() {
        EntityScan entityScan = com.empuci.school_mgt_system.config.SchoolDataSourceConfig.class
                .getAnnotation(EntityScan.class);
        EnableJpaRepositories repositories = com.empuci.school_mgt_system.config.SchoolDataSourceConfig.class
                .getAnnotation(EnableJpaRepositories.class);

        assertThat(entityScan.basePackages())
                .contains("com.empuci.school_mgt_system.modules.academic.curriculum.entity");
        assertThat(repositories.basePackages())
                .contains("com.empuci.school_mgt_system.modules.academic.curriculum.repository");
    }

    private String migrationSql() throws Exception {
        try (var input = new ClassPathResource(
                "db/migration/V115__scheme_of_work_foundation.sql").getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
