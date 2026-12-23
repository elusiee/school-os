package com.empuci.school_mgt_system.modules.academic.assessment.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentAppendOnlyHistoryMigrationContractTest {

    @Test
    void v114ProtectsMarkCorrectionAndReconciliationHistoryFromMutation() throws Exception {
        try (var input = new ClassPathResource(
                "db/migration/V114__assessment_append_only_history_protection.sql").getInputStream()) {
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(sql).contains(
                    "prevent_assessment_history_mutation",
                    "assessment_attempt_result_mark_history",
                    "assessment_attempt_result_corrections",
                    "assessment_cbt_score_reconciliations",
                    "BEFORE UPDATE OR DELETE");
            assertThat(sql).doesNotContain("AFTER UPDATE", "AFTER DELETE");
        }
    }
}
