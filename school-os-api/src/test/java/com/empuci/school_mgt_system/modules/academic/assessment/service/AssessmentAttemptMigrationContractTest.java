package com.empuci.school_mgt_system.modules.academic.assessment.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentAttemptMigrationContractTest {

    @Test
    void attemptPersistenceDefinesServerDeadlineAnswersAndApprovedResults() throws Exception {
        try (var input = new ClassPathResource(
                "db/migration/V105__assessment_attempt_answers_and_results.sql").getInputStream()) {
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(sql).contains(
                    "CREATE TABLE assessment_attempts",
                    "deadline_at TIMESTAMPTZ",
                    "CREATE TABLE assessment_attempt_answers",
                    "CREATE TABLE assessment_attempt_events",
                    "CREATE TABLE assessment_attempt_results",
                    "CREATE TABLE assessment_attempt_result_marks",
                    "uq_assessment_active_attempt_candidate",
                    "Submitted assessment attempt answers are immutable");
        }
    }
}
