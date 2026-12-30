package com.empuci.school_mgt_system.modules.gate.service;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

@EnabledIfEnvironmentVariable(
        named = "SCHOOL_OS_PHASE1_IT_DB_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:5432/school_os_phase1_it_[0-9]{8}")
class V126PostgresIntegrationTest {
    private static final String TEST_ROLE = "school_os_phase1_test";

    @Test
    void migratesV126AndEnforcesTenantJsonbAndAppendOnlyRules() throws Exception {
        String url = required("SCHOOL_OS_PHASE1_IT_DB_URL");
        String username = required("SCHOOL_OS_PHASE1_IT_DB_USERNAME");
        String password = required("SCHOOL_OS_PHASE1_IT_DB_PASSWORD");

        int migrated = Flyway.configure()
                .dataSource(url, username, password)
                .locations("classpath:db/migration")
                .cleanDisabled(true)
                .load()
                .migrate()
                .migrationsExecuted;
        assertThat(migrated).isGreaterThanOrEqualTo(0);

        String adminUrl = required("SCHOOL_OS_PHASE1_ADMIN_DB_URL");
        String adminUsername = required("SCHOOL_OS_PHASE1_ADMIN_DB_USERNAME");
        String adminPassword = required("SCHOOL_OS_PHASE1_ADMIN_DB_PASSWORD");
        Flyway.configure()
                .dataSource(adminUrl, adminUsername, adminPassword)
                .locations("classpath:db/migration-admin")
                .cleanDisabled(true)
                .load()
                .migrate();

        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            verifyDatabaseAndRole(connection);
            assertThat(maxFlywayVersion(connection)).isGreaterThanOrEqualTo(130);
            assertThat(tableExists(connection, "gate_policy_rules")).isTrue();
            assertThat(tableExists(connection, "gate_policy_rule_targets")).isTrue();
            assertThat(tableExists(connection, "gate_policy_rule_students")).isTrue();
            assertThat(tableExists(connection, "gate_policy_rule_history")).isTrue();
            assertThat(tableExists(connection, "gate_parent_relationship_reconciliation")).isTrue();
            assertThat(tableExists(connection, "gate_parent_relationship_history")).isTrue();
            assertThat(tableExists(connection, "gate_policy_bulk_operations")).isTrue();
            assertThat(tableExists(connection, "gate_policy_evaluations")).isTrue();
            assertThat(tableExists(connection, "gate_policy_bulk_operations")).isTrue();

            UUID org1 = UUID.randomUUID();
            UUID org2 = UUID.randomUUID();
            UUID branch1 = UUID.randomUUID();
            UUID branch2 = UUID.randomUUID();
            UUID parent1 = UUID.randomUUID();
            UUID parent2 = UUID.randomUUID();
            UUID student1 = UUID.randomUUID();
            UUID student2 = UUID.randomUUID();
            UUID rule1 = UUID.randomUUID();

            insertFixtureOrganizations(connection, org1, org2);
            insertFixtureBranch(connection, org1, branch1);
            insertFixtureBranch(connection, org2, branch2);
            insertFixtureUser(connection, org1, parent1, "parent1@example.test");
            insertFixtureUser(connection, org2, parent2, "parent2@example.test");
            insertFixtureStudent(connection, org1, branch1, student1);
            insertFixtureStudent(connection, org2, branch2, student2);

            UUID ruleSchool = insertRule(
                    connection, org1, branch1, "PICKUP_REQUIREMENT", "SCHOOL",
                    null, validExpression());
            insertTarget(connection, org1, ruleSchool, "BRANCH", branch1, null, null);
            expectSQLException(connection, () ->
                    insertTarget(connection, org1, ruleSchool, "BRANCH", branch2, null, null),
                    "Branch target");

            UUID ruleParent = insertRule(
                    connection, org1, branch1, "PICKUP_REQUIREMENT", "PARENT",
                    parent1, validExpression());
            expectSQLException(connection, () ->
                    insertRule(connection, org1, branch1, "PICKUP_REQUIREMENT", "PARENT",
                            parent2, validExpression()),
                    "Parent account");

            insertParentMapping(connection, org1, parent1, student1);
            insertSnapshot(connection, org1, ruleParent, student1);
            expectSQLException(connection, () ->
                    insertSnapshot(connection, org1, ruleParent, student2),
                    "Student snapshot");

            expectSQLException(connection, () ->
                    insertRule(connection, org1, branch1, "PICKUP_REQUIREMENT", "PARENT",
                            parent1, expressionWithDuplicateWeekdays()),
                    "duplicate weekday");
            expectSQLException(connection, () ->
                    insertRule(connection, org1, branch1, "PICKUP_REQUIREMENT", "PARENT",
                            parent1, expressionWithUnknownField()),
                    "unknown field");
            expectSQLException(connection, () ->
                    insertRule(connection, org1, branch1, "PICKUP_REQUIREMENT", "PARENT",
                            parent1, expressionWithNonIntegerSchema()),
                    "schema");

            UUID historyId = insertRuleHistory(connection, org1, rule1, ruleSchool);
            expectSQLException(connection, () ->
                    updateRuleHistory(connection, historyId),
                    "append-only");
            expectSQLException(connection, () ->
                    deleteRuleHistory(connection, historyId),
                    "append-only");
        }
    }

    private static void verifyDatabaseAndRole(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                     SELECT current_database(), current_user,
                            (SELECT rolsuper FROM pg_roles WHERE rolname=current_user)
                     """)) {
            if (!result.next()
                    || !result.getString(1).matches("school_os_phase1_it_[0-9]{8}")
                    || !TEST_ROLE.equals(result.getString(2))
                    || result.getBoolean(3)) {
                throw new IllegalStateException("Refusing test outside disposable non-superuser database.");
            }
        }
    }

    private static int maxFlywayVersion(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT max(version::integer) FROM flyway_schema_history WHERE success")) {
            result.next();
            return result.getInt(1);
        }
    }

    private static boolean tableExists(Connection connection, String tableName) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT to_regclass(?) IS NOT NULL")) {
            statement.setString(1, "public." + tableName);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getBoolean(1);
            }
        }
    }

    private static void insertFixtureOrganizations(Connection connection, UUID org1, UUID org2)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO organizations(id, name, slug)
                VALUES (?, ?, ?)
                """)) {
            statement.setObject(1, org1);
            statement.setString(2, "Org " + org1);
            statement.setString(3, "org-" + org1);
            statement.executeUpdate();
            statement.setObject(1, org2);
            statement.setString(2, "Org " + org2);
            statement.setString(3, "org-" + org2);
            statement.executeUpdate();
        }
    }

    private static void insertFixtureBranch(Connection connection, UUID orgId, UUID branchId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO branches(id, organization_id, name, timezone)
                VALUES (?, ?, ?, 'Africa/Lagos')
                """)) {
            statement.setObject(1, branchId);
            statement.setObject(2, orgId);
            statement.setString(3, "Branch " + branchId);
            statement.executeUpdate();
        }
    }

    private static void insertFixtureUser(Connection connection, UUID orgId, UUID userId, String email)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO users(id, organization_id, email, password_hash, first_name, last_name)
                VALUES (?, ?, ?, 'test', 'Test', 'User')
                """)) {
            statement.setObject(1, userId);
            statement.setObject(2, orgId);
            statement.setString(3, email);
            statement.executeUpdate();
        }
    }

    private static void insertFixtureStudent(Connection connection, UUID orgId, UUID branchId, UUID studentId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO student_profiles(
                    id, organization_id, branch_id, admission_number, first_name, last_name,
                    date_of_birth, gender, enrollment_status, admission_date, is_archived
                ) VALUES (?, ?, ?, ?, 'Test', 'Student', DATE '2015-01-01', 'MALE',
                          'ACTIVE', DATE '2026-01-01', FALSE)
                """)) {
            statement.setObject(1, studentId);
            statement.setObject(2, orgId);
            statement.setObject(3, branchId);
            statement.setString(4, "ADM-" + studentId);
            statement.executeUpdate();
        }
    }

    private static UUID insertRule(
            Connection connection,
            UUID orgId,
            UUID branchId,
            String category,
            String authority,
            UUID parentUserId,
            String expression) throws SQLException {
        UUID ruleId = UUID.randomUUID();
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO gate_policy_rules(
                    id, organization_id, branch_id, category, authority_source,
                    parent_user_id, scope, status, expression_schema_version, expression
                ) VALUES (?, ?, ?, ?::varchar, ?::varchar, ?, 'BRANCH', 'ACTIVE', 1, ?::jsonb)
                """)) {
            statement.setObject(1, ruleId);
            statement.setObject(2, orgId);
            statement.setObject(3, branchId);
            statement.setString(4, category);
            statement.setString(5, authority);
            if (parentUserId == null) statement.setObject(6, null);
            else statement.setObject(6, parentUserId);
            statement.setString(7, expression);
            statement.executeUpdate();
        }
        return ruleId;
    }

    private static void insertTarget(
            Connection connection,
            UUID orgId,
            UUID ruleId,
            String targetType,
            UUID targetId,
            Short minimumAge,
            Short maximumAge) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO gate_policy_rule_targets(
                    organization_id, rule_id, target_type, target_id, minimum_age, maximum_age
                ) VALUES (?, ?, ?::varchar, ?, ?, ?)
                """)) {
            statement.setObject(1, orgId);
            statement.setObject(2, ruleId);
            statement.setString(3, targetType);
            if (targetId == null) statement.setObject(4, null);
            else statement.setObject(4, targetId);
            if (minimumAge == null) statement.setObject(5, null);
            else statement.setShort(5, minimumAge);
            if (maximumAge == null) statement.setObject(6, null);
            else statement.setShort(6, maximumAge);
            statement.executeUpdate();
        }
    }

    private static void insertParentMapping(
            Connection connection,
            UUID orgId,
            UUID parentId,
            UUID studentId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO parent_student_maps(
                    parent_user_id, student_profile_id, relationship, is_primary_contact
                ) VALUES (?, ?, 'GUARDIAN', TRUE)
                """)) {
            statement.setObject(1, parentId);
            statement.setObject(2, studentId);
            statement.executeUpdate();
        }
    }

    private static void insertSnapshot(
            Connection connection,
            UUID orgId,
            UUID ruleId,
            UUID studentId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO gate_policy_rule_students(
                    organization_id, rule_id, student_profile_id
                ) VALUES (?, ?, ?)
                """)) {
            statement.setObject(1, orgId);
            statement.setObject(2, ruleId);
            statement.setObject(3, studentId);
            statement.executeUpdate();
        }
    }

    private static UUID insertRuleHistory(
            Connection connection,
            UUID orgId,
            UUID placeholderRuleId,
            UUID ruleId) throws SQLException {
        UUID historyId = UUID.randomUUID();
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO gate_policy_rule_history(
                    id, organization_id, rule_id, action, after_state
                ) VALUES (?, ?, ?, 'CREATED', '{}'::jsonb)
                """)) {
            statement.setObject(1, historyId);
            statement.setObject(2, orgId);
            statement.setObject(3, ruleId);
            statement.executeUpdate();
        }
        return historyId;
    }

    private static void updateRuleHistory(Connection connection, UUID historyId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE gate_policy_rule_history SET reason='changed' WHERE id=?")) {
            statement.setObject(1, historyId);
            statement.executeUpdate();
        }
    }

    private static void deleteRuleHistory(Connection connection, UUID historyId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM gate_policy_rule_history WHERE id=?")) {
            statement.setObject(1, historyId);
            statement.executeUpdate();
        }
    }

    private static void expectSQLException(
            Connection connection,
            SqlAction action,
            String description) throws SQLException {
        try {
            action.run();
            fail("Expected PostgreSQL enforcement for " + description);
        } catch (SQLException exception) {
            assertThat(exception.getSQLState()).isNotBlank();
        }
    }

    @FunctionalInterface
    private interface SqlAction {
        void run() throws SQLException;
    }

    private static String validExpression() {
        return """
                {"schemaVersion":1,"root":{"op":"AND","children":[
                  {"type":"WEEKDAY","values":[1,3,5]},
                  {"type":"TIME_RANGE","start":"22:00","end":"06:00"}
                ]}}
                """;
    }

    private static String expressionWithDuplicateWeekdays() {
        return """
                {"schemaVersion":1,"root":{"type":"WEEKDAY","values":[1,1]}}
                """;
    }

    private static String expressionWithUnknownField() {
        return """
                {"schemaVersion":1,"root":{"type":"WEEKDAY","values":[1],"unexpected":true}}
                """;
    }

    private static String expressionWithNonIntegerSchema() {
        return """
                {"schemaVersion":1.0,"root":{"type":"WEEKDAY","values":[1]}}
                """;
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " is required.");
        }
        return value;
    }
}
