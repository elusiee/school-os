package com.empuci.school_mgt_system.modules.grading.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class CbtScoreTransferMigrationContractTest {

    @Test
    void v112AddsReconciliationPermissionAndAppendOnlyHistory() throws IOException {
        try (var input = new ClassPathResource(
                "db/migration/V112__assessment_cbt_transfer_reconciliation.sql").getInputStream()) {
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            assertThat(sql).contains(
                    "ASSESSMENT_CBT_RECONCILE",
                    "assessment_cbt_score_reconciliations",
                    "previous_score",
                    "reconciled_score",
                    "reconciled_by",
                    "reconciled_at");
        }
    }
}
