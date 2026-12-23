package com.empuci.school_mgt_system.modules.academic.assessment.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentPhase6MigrationContractTest {

    @Test
    void v111SeedsSeparateMarkingPermissionsAndPreservesHistoryTables() throws IOException {
        try (var input = new ClassPathResource(
                "db/migration/V111__assessment_result_marking_governance.sql").getInputStream()) {
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);

            assertThat(sql).contains(
                    "ASSESSMENT_MARK_SUBMIT",
                    "ASSESSMENT_MODERATE_RESULTS",
                    "ASSESSMENT_APPROVE_RESULTS",
                    "ASSESSMENT_PUBLISH_RESULTS",
                    "ASSESSMENT_CORRECT_RESULTS",
                    "assessment_attempt_result_mark_history",
                    "assessment_attempt_result_corrections",
                    "corrected_status VARCHAR(24)",
                    "previous_status VARCHAR(24)");
        }
    }
}
