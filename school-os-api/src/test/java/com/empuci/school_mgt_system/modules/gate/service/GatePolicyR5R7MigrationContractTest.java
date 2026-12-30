package com.empuci.school_mgt_system.modules.gate.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class GatePolicyR5R7MigrationContractTest {
    @Test
    void v130AddsBulkVersionAndConcurrencyGuard() throws IOException {
        String migration;
        try (var input = new ClassPathResource(
                "db/migration/V130__gate_policy_concurrency_guards.sql").getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertThat(migration)
                .contains("ADD COLUMN IF NOT EXISTS version")
                .contains("gate_policy_bulk_operations")
                .contains("uq_gate_policy_active_student_pickup");
    }
}
