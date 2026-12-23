package com.empuci.school_mgt_system.modules.academic.assessment.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentOperationsMigrationContractTest {

    @Test
    void notificationMigrationAddsTenantScopedIdempotencyKey() throws Exception {
        try (var input = new ClassPathResource(
                "db/migration/V113__assessment_phase8_notification_idempotency.sql").getInputStream()) {
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(sql).contains(
                    "idempotency_key",
                    "uq_internal_notifications_organization_idempotency",
                    "WHERE idempotency_key IS NOT NULL");
        }
    }

    @Test
    void operationsMigrationPreservesTransferAndIncidentContracts() throws Exception {
        try (var input = new ClassPathResource(
                "db/migration/V106__assessment_cbt_score_transfer_and_operations.sql").getInputStream()) {
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(sql).contains(
                    "cbt_attempt_id UUID",
                    "cbt_result_id UUID",
                    "cbt_transfer_key VARCHAR(64)",
                    "assessment_cbt_score_transfers",
                    "assessment_attendance",
                    "assessment_incidents",
                    "PRESENT_VERIFIED",
                    "SUSPECTED_CHEATING");
            assertThat(sql).doesNotContain("NOT NOT");
        }
    }
}
