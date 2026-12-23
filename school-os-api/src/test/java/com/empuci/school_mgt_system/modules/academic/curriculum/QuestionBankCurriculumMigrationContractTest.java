package com.empuci.school_mgt_system.modules.academic.curriculum;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class QuestionBankCurriculumMigrationContractTest {

    @Test
    void addsOptionalTenantAndAcademicContextWithoutRewritingLegacyAssociations() throws Exception {
        String sql;
        try (var input = new ClassPathResource(
                "db/migration/V116__question_bank_curriculum_context.sql").getInputStream()) {
            sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(sql).contains(
                "ALTER TABLE question_bank_versions",
                "ADD COLUMN academic_session_id UUID",
                "ADD COLUMN term_id UUID",
                "ADD COLUMN curriculum_scheme_revision_id UUID",
                "ADD COLUMN curriculum_week_id UUID",
                "ADD COLUMN curriculum_item_id UUID",
                "chk_question_bank_version_curriculum_context",
                "organization_id, curriculum_scheme_revision_id, academic_session_id,",
                "FOREIGN KEY (organization_id, curriculum_scheme_revision_id, curriculum_week_id)",
                "ON DELETE RESTRICT",
                "idx_question_bank_versions_curriculum_context");
        assertThat(sql).doesNotContain(
                "UPDATE question_bank_versions",
                "DELETE FROM question_bank_version_topics",
                "UPDATE question_bank_version_topics",
                "DELETE FROM question_bank_topics");
    }
}
