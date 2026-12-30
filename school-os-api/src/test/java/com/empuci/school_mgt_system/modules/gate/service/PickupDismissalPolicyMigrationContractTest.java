package com.empuci.school_mgt_system.modules.gate.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class PickupDismissalPolicyMigrationContractTest {
    @Test
    void v126CreatesAdditiveHybridPolicyFoundationAndPreservesLegacyTables() throws IOException {
        String migration;
        try (var input = new ClassPathResource(
                "db/migration/V126__pickup_dismissal_policy_foundation.sql").getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(migration)
                .contains("CREATE TABLE gate_policy_rules")
                .contains("CREATE TABLE gate_policy_rule_targets")
                .contains("CREATE TABLE gate_policy_rule_students")
                .contains("CREATE TABLE gate_policy_rule_history")
                .contains("CREATE TABLE gate_parent_relationship_reconciliation")
                .contains("CREATE TABLE gate_parent_relationship_history")
                .contains("CREATE TABLE gate_policy_bulk_operations")
                .contains("expression_schema_version")
                .contains("gate_policy_expression_is_valid(expression)")
                .contains("TIME_RANGE")
                .doesNotContain("INSERT INTO gate_policy_rules")
                .doesNotContain("INSERT INTO gate_parent_relationship_reconciliation")
                .doesNotContain("pickup_verification_required")
                .doesNotContain("student_dismissal_authorizations");
    }

    @Test
    void v126UsesAppendOnlyHistoryAndExplicitRuleCompositionConstraints() throws IOException {
        String migration;
        try (var input = new ClassPathResource(
                "db/migration/V126__pickup_dismissal_policy_foundation.sql").getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(migration)
                .contains("BEFORE UPDATE OR DELETE ON gate_policy_rule_history")
                .contains("BEFORE UPDATE OR DELETE ON gate_parent_relationship_history")
                .contains("authority_source IN ('SCHOOL', 'PARENT')")
                .contains("category IN ('PICKUP_REQUIREMENT', 'DISMISSAL_RESTRICTION')")
                .contains("Parent pickup rules use child snapshots")
                .contains("Student snapshots are only valid for parent pickup rules")
                .contains("REVOKE UPDATE, DELETE, TRUNCATE ON gate_policy_rule_history FROM PUBLIC")
                .contains("REVOKE UPDATE, DELETE, TRUNCATE ON gate_parent_relationship_history FROM PUBLIC")
                .contains("FOREIGN KEY (organization_id, parent_user_id)")
                .contains("count(DISTINCT value)")
                .contains("Branch target does not belong")
                .contains("Student target does not belong")
                .contains("Guardian target does not belong")
                .contains("WHOLE_SCHOOL")
                .contains("GUARDIAN")
                .contains("AGE_RANGE");
    }

    @Test
    void v127CreatesAppendOnlyPolicyEvaluationAudit() throws IOException {
        String migration;
        try (var input = new ClassPathResource(
                "db/migration/V127__gate_policy_evaluation_audit.sql").getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(migration)
                .contains("CREATE TABLE gate_policy_evaluations")
                .contains("'ALLOW_INDEPENDENT'")
                .contains("'REQUIRE_PICKUP'")
                .contains("'BLOCK_RESTRICTION'")
                .contains("'FAIL_CLOSED'")
                .contains("BEFORE UPDATE OR DELETE ON gate_policy_evaluations")
                .contains("REVOKE UPDATE, DELETE, TRUNCATE");
    }

    @Test
    void v128AddsTenantScopedParentMappingReconciliationAndNoSilentSelection() throws IOException {
        String migration;
        try (var input = new ClassPathResource(
                "db/migration/V128__parent_relationship_reconciliation_tenant_scope.sql")
                .getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(migration)
                .contains("ALTER TABLE parent_student_maps")
                .contains("ADD COLUMN IF NOT EXISTS organization_id")
                .contains("ZERO_PARENT_LINK")
                .contains("MULTIPLE_PARENT_LINKS")
                .contains("legacyMappingsPreserved")
                .contains("prevent_parent_student_cross_tenant_mapping")
                .contains("BEFORE INSERT OR UPDATE")
                .doesNotContain("DELETE FROM parent_student_maps")
                .doesNotContain("SET resolved_parent_user_id =");
    }

    @Test
    void v129AddsRuleScopeAndSchemaV2MixedTargetConditionNodes() throws IOException {
        String migration;
        try (var input = new ClassPathResource(
                "db/migration/V129__gate_policy_expression_v2_and_scope.sql")
                .getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(migration)
                .contains("ADD COLUMN scope")
                .contains("WHOLE_SCHOOL")
                .contains("BRANCH")
                .contains("gate_policy_expression_v2_is_valid")
                .contains("'CLASS'")
                .contains("'SECTION'")
                .contains("'STUDENT'")
                .contains("'GUARDIAN'")
                .contains("'AGE_RANGE'")
                .doesNotContain("ORGANIZATION)");
    }

    @Test
    void v130AddsConcurrencyVersionGuard() throws IOException {
        String migration;
        try (var input = new ClassPathResource(
                "db/migration/V130__gate_policy_concurrency_guards.sql")
                .getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(migration)
                .contains("ALTER TABLE gate_policy_bulk_operations")
                .contains("ADD COLUMN IF NOT EXISTS version")
                .contains("uq_gate_policy_active_student_pickup");
    }

    @Test
    void v131AddsSchemaV2PersistenceAndReceiptIntegrity() throws IOException {
        String migration;
        try (var input = new ClassPathResource(
                "db/migration/V131__gate_policy_schema_v2_and_bulk_receipt_integrity.sql")
                .getInputStream()) {
            migration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(migration)
                .contains("DROP CONSTRAINT IF EXISTS chk_gate_policy_rule_expression_schema")
                .contains("expression_schema_version IN (1, 2)")
                .contains("failed_student_id IS NOT NULL")
                .contains("gate_policy_reject_duplicate_active_student_pickup")
                .contains("idx_gate_policy_bulk_operations_replay");
    }
}
