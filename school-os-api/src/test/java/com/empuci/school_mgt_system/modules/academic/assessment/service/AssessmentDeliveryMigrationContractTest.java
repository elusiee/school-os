package com.empuci.school_mgt_system.modules.academic.assessment.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class AssessmentDeliveryMigrationContractTest {

    @Test
    void migrationDefaultsExistingComponentsAndSessionMappingsToPaper() throws IOException {
        String migration = readMigration().toLowerCase();

        assertThat(migration)
                .contains("add column delivery_mode varchar(20) not null default 'paper'")
                .contains("add column aggregation_policy varchar(20) not null default 'single'")
                .contains("add column delivery_mode_snapshot varchar(20) not null default 'paper'")
                .contains("add column aggregation_policy_snapshot varchar(20) not null default 'single'")
                .contains("assessment_config_id uuid")
                .contains("references assessment_configs(id) on delete restrict")
                .contains("on assessment_session_classes (assessment_config_id)")
                .contains("check (delivery_mode in ('paper', 'cbt'))")
                .contains("check (aggregation_policy in ('single'))")
                .contains("check (assessment_config_id is not null or delivery_mode_snapshot = 'paper')")
                .doesNotContain("drop table", "truncate", "delete from");
    }

    private String readMigration() throws IOException {
        try (InputStream stream = getClass().getResourceAsStream(
                "/db/migration/V100__assessment_delivery_component_mapping.sql")) {
            if (stream == null) {
                throw new IOException("Assessment delivery migration was not found on the test classpath.");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
