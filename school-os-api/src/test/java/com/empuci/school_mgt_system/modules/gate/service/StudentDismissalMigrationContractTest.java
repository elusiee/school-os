package com.empuci.school_mgt_system.modules.gate.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class StudentDismissalMigrationContractTest {
    @Test
    void workflowMigrationAddsScopedManagementPermissionAndDepartureDecisionSnapshot() throws IOException {
        String migration;
        try (var input = new ClassPathResource(
                "db/migration/V123__gate_student_dismissal_workflows.sql").getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(migration)
                .contains("'GATE_STUDENT_DISMISSAL_MANAGE'")
                .contains("r.name IN ('SCHOOL_OWNER', 'SCHOOL_ADMINISTRATOR', 'PRINCIPAL')")
                .contains("uq_student_dismissal_authorization_branch_id")
                .contains("FOREIGN KEY (organization_id, branch_id, dismissal_authorization_id)")
                .contains("REFERENCES student_dismissal_authorizations (organization_id, branch_id, id)")
                .contains("dismissal_decision_snapshot JSONB")
                .contains("dismissal_decision_code = 'ALLOWED_TO_LEAVE'")
                .contains("event_type = 'DEPARTURE'");
    }

    @Test
    void migrationDefaultsExistingStudentsToPickupAndAddsScopedAuditableState() throws IOException {
        String migration;
        try (var input = new ClassPathResource("db/migration/V122__student_level_dismissal_policy.sql").getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(migration)
                .contains("self_dismissal_enabled BOOLEAN NOT NULL DEFAULT FALSE")
                .contains("parent_self_dismissal_management_enabled BOOLEAN NOT NULL DEFAULT FALSE")
                .contains("school_self_dismissal_management_enabled BOOLEAN NOT NULL DEFAULT FALSE")
                .contains("FOREIGN KEY (organization_id, branch_id, student_profile_id)")
                .contains("REFERENCES student_profiles (organization_id, branch_id, id)")
                .contains("UNIQUE (authorization_id, decision_source)")
                .contains("EXCLUDE USING gist")
                .contains("CREATE TRIGGER trg_student_dismissal_history_append_only")
                .contains("ON student_dismissal_decision_history")
                .contains("BEFORE UPDATE OR DELETE");
        assertThat(migration).doesNotContain("INSERT INTO student_dismissal_authorizations");
    }

    @Test
    void forwardMigrationAllowsStandardDeparturesAndScopesAuthorizationToTheEventStudent() throws IOException {
        String migration;
        try (var input = new ClassPathResource(
                "db/migration/V124__scope_gate_dismissal_event_authorization.sql").getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("\r\n", "\n");
        }

        assertThat(migration)
                .contains("DROP CONSTRAINT chk_gate_events_dismissal_authorization")
                .contains("UNIQUE (organization_id, branch_id, student_profile_id, id)")
                .contains("FOREIGN KEY (organization_id, branch_id, student_profile_id, dismissal_authorization_id)")
                .contains("REFERENCES student_dismissal_authorizations")
                .contains("(organization_id, branch_id, student_profile_id, id) ON DELETE RESTRICT")
                .contains("dismissal_authorization_id IS NULL")
                .contains("dismissal_decision_code IS NULL")
                .contains("dismissal_decision_snapshot IS NULL")
                .contains("event_type = 'DEPARTURE'")
                .contains("dismissal_decision_code IS NOT NULL")
                .contains("dismissal_decision_code = 'ALLOWED_TO_LEAVE'")
                .contains("jsonb_typeof(dismissal_decision_snapshot) = 'object'")
                .contains("student_profile_id,\n        dismissal_authorization_id");
    }

    @Test
    void forwardMigrationAlignsDismissalWeekdayColumnsWithIntegerEntityFields() throws IOException {
        String migration;
        try (var input = new ClassPathResource(
                "db/migration/V125__align_dismissal_weekday_column_types.sql").getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(migration)
                .contains("ALTER TABLE gate_dismissal_policy_windows")
                .contains("ALTER TABLE student_dismissal_decision_windows")
                .contains("ALTER COLUMN day_of_week TYPE INTEGER USING day_of_week::INTEGER");
    }
}
