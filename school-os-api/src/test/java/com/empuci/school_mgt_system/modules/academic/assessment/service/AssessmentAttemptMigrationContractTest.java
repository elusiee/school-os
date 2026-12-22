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

    @Test
    void forwardMigrationDefaultsAttemptsToOneAndRemovesTheArbitraryTenAttemptCheck() throws Exception {
        try (var input = new ClassPathResource(
                "db/migration/V107__configurable_assessment_attempt_policy.sql").getInputStream()) {
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(sql).contains(
                    "ADD COLUMN max_attempts INTEGER NOT NULL DEFAULT 1",
                    "ALTER COLUMN attempt_number TYPE INTEGER",
                    "CHECK (attempt_number > 0)",
                    "'ASSESSMENT_ATTEMPT_RESET'");
            assertThat(sql).doesNotContain("BETWEEN 1 AND 10", "DELETE FROM assessment_attempts");
        }
    }

    @Test
    void forwardMigrationAddsResetToTheExistingAnswerImmutabilityGuard() throws Exception {
        try (var input = new ClassPathResource(
                "db/migration/V108__protect_reset_attempt_answers.sql").getInputStream()) {
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(sql).contains(
                    "CREATE OR REPLACE FUNCTION prevent_assessment_attempt_answer_mutation_after_submission()",
                    "'SUBMITTED', 'AUTO_SUBMITTED', 'ABANDONED', 'RESET'",
                    "Submitted assessment attempt answers are immutable");
            assertThat(sql).doesNotContain("DROP TRIGGER", "DROP FUNCTION");
        }
    }

    @Test
    void forwardMigrationAddsSnapshotNavigationAndAttemptTechnicalIncidentLinkage() throws Exception {
        try (var input = new ClassPathResource(
                "db/migration/V109__complete_web_cbt_attempt_lifecycle.sql").getInputStream()) {
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(sql).contains(
                    "ADD COLUMN navigation_mode VARCHAR(20) NOT NULL DEFAULT 'FREE'",
                    "CHECK (navigation_mode IN ('FREE', 'SEQUENTIAL'))",
                    "ADD COLUMN current_question_number INTEGER NOT NULL DEFAULT 1",
                    "idx_assessment_attempts_expired_deadline",
                    "reported_by_device_id UUID",
                    "source_attempt_event_id UUID",
                    "uq_assessment_incidents_source_attempt_event");
            assertThat(sql).doesNotContain("DROP TABLE", "TRUNCATE", "DELETE FROM");
        }
    }
}
