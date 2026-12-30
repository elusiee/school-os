package com.empuci.school_mgt_system.modules.gate.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

@EnabledIfEnvironmentVariable(
        named = "SCHOOL_OS_ATTEMPT_POLICY_IT_DB_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:5432/school_os_assessment_it_[0-9]{8}")
class GateDismissalConstraintPostgresIntegrationTest {

    private static final String TEST_ROLE = "school_os_flyway_test";
    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID OTHER_ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();
    private static final UUID OTHER_BRANCH_ID = UUID.randomUUID();
    private static final UUID AUTHORIZED_STUDENT_ID = UUID.randomUUID();
    private static final UUID OTHER_STUDENT_ID = UUID.randomUUID();
    private static final UUID AUTHORIZATION_ID = UUID.randomUUID();

    @Test
    void persistsStandardAndAuthorizedDeparturesAndRejectsPartialOrCrossScopeReferences() throws Exception {
        String url = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_URL");
        String username = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_USERNAME");
        String password = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_PASSWORD");

        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            verifyIsolatedDatabase(connection);
            createTemporaryConstraintFixture(connection);
            insertAuthorization(connection, ORGANIZATION_ID, BRANCH_ID, AUTHORIZED_STUDENT_ID, AUTHORIZATION_ID);

            insertEvent(connection, ORGANIZATION_ID, BRANCH_ID, OTHER_STUDENT_ID,
                    null, "DEPARTURE", "ALLOWED_TO_LEAVE", "{}");
            insertEvent(connection, ORGANIZATION_ID, BRANCH_ID, AUTHORIZED_STUDENT_ID,
                    AUTHORIZATION_ID, "DEPARTURE", "ALLOWED_TO_LEAVE", "{\"authorizationId\":\"present\"}");
            assertThat(countEvents(connection)).isEqualTo(2);

            expectSqlState(connection, "23514", ORGANIZATION_ID, BRANCH_ID, AUTHORIZED_STUDENT_ID,
                    AUTHORIZATION_ID, "DEPARTURE", null, "{}");
            expectSqlState(connection, "23514", ORGANIZATION_ID, BRANCH_ID, AUTHORIZED_STUDENT_ID,
                    null, "DEPARTURE", "ALLOWED_TO_LEAVE", null);
            expectSqlState(connection, "23514", ORGANIZATION_ID, BRANCH_ID, AUTHORIZED_STUDENT_ID,
                    null, "ARRIVAL", "ALLOWED_TO_LEAVE", "{}");

            expectSqlState(connection, "23503", ORGANIZATION_ID, BRANCH_ID, OTHER_STUDENT_ID,
                    AUTHORIZATION_ID, "DEPARTURE", "ALLOWED_TO_LEAVE", "{}");
            expectSqlState(connection, "23503", OTHER_ORGANIZATION_ID, OTHER_BRANCH_ID, AUTHORIZED_STUDENT_ID,
                    AUTHORIZATION_ID, "DEPARTURE", "ALLOWED_TO_LEAVE", "{}");
            expectSqlState(connection, "23503", ORGANIZATION_ID, OTHER_BRANCH_ID, AUTHORIZED_STUDENT_ID,
                    AUTHORIZATION_ID, "DEPARTURE", "ALLOWED_TO_LEAVE", "{}");
            assertThat(countEvents(connection)).isEqualTo(2);
        }
    }

    private static void createTemporaryConstraintFixture(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TEMP TABLE student_dismissal_authorizations (
                        id UUID NOT NULL,
                        organization_id UUID NOT NULL,
                        branch_id UUID NOT NULL,
                        student_profile_id UUID NOT NULL,
                        CONSTRAINT uq_student_dismissal_authorization_student_scope_id
                            UNIQUE (organization_id, branch_id, student_profile_id, id)
                    )
                    """);
            statement.execute("""
                    CREATE TEMP TABLE gate_events (
                        id UUID PRIMARY KEY,
                        event_type VARCHAR(20) NOT NULL,
                        organization_id UUID NOT NULL,
                        branch_id UUID NOT NULL,
                        student_profile_id UUID NOT NULL,
                        dismissal_authorization_id UUID,
                        dismissal_decision_code VARCHAR(40),
                        dismissal_decision_snapshot JSONB,
                        CONSTRAINT fk_gate_events_dismissal_authorization_student
                            FOREIGN KEY (
                                organization_id, branch_id, student_profile_id, dismissal_authorization_id
                            )
                            REFERENCES student_dismissal_authorizations (
                                organization_id, branch_id, student_profile_id, id
                            ) ON DELETE RESTRICT,
                        CONSTRAINT chk_gate_events_dismissal_authorization
                            CHECK (
                                (dismissal_authorization_id IS NULL
                                    AND dismissal_decision_code IS NULL
                                    AND dismissal_decision_snapshot IS NULL)
                                OR (event_type = 'DEPARTURE'
                                    AND dismissal_decision_code IS NOT NULL
                                    AND dismissal_decision_code = 'ALLOWED_TO_LEAVE'
                                    AND dismissal_decision_snapshot IS NOT NULL
                                    AND jsonb_typeof(dismissal_decision_snapshot) = 'object')
                            )
                    )
                    """);
        }
    }

    private static void verifyIsolatedDatabase(Connection connection) throws SQLException {
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("""
                     SELECT current_database(), current_user, inet_server_addr()::text,
                            (SELECT rolsuper FROM pg_roles WHERE rolname = current_user)
                     """)) {
            if (!result.next()
                    || !result.getString(1).matches("school_os_assessment_it_[0-9]{8}")
                    || !TEST_ROLE.equals(result.getString(2))
                    || result.getString(3) == null
                    || !result.getString(3).startsWith("127.0.0.1")
                    || result.getBoolean(4)) {
                throw new IllegalStateException("Refusing PostgreSQL dismissal test outside the isolated non-superuser database.");
            }
        }
    }

    private static void insertAuthorization(
            Connection connection,
            UUID organizationId,
            UUID branchId,
            UUID studentId,
            UUID authorizationId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO student_dismissal_authorizations (id, organization_id, branch_id, student_profile_id)
                VALUES (?, ?, ?, ?)
                """)) {
            statement.setObject(1, authorizationId);
            statement.setObject(2, organizationId);
            statement.setObject(3, branchId);
            statement.setObject(4, studentId);
            statement.executeUpdate();
        }
    }

    private static void insertEvent(
            Connection connection,
            UUID organizationId,
            UUID branchId,
            UUID studentId,
            UUID authorizationId,
            String eventType,
            String decisionCode,
            String snapshot) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO gate_events (
                    id, event_type, organization_id, branch_id, student_profile_id,
                    dismissal_authorization_id, dismissal_decision_code, dismissal_decision_snapshot
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb)
                """)) {
            statement.setObject(1, UUID.randomUUID());
            statement.setString(2, eventType);
            statement.setObject(3, organizationId);
            statement.setObject(4, branchId);
            statement.setObject(5, studentId);
            statement.setObject(6, authorizationId);
            statement.setString(7, decisionCode);
            statement.setString(8, snapshot);
            statement.executeUpdate();
        }
    }

    private static void expectSqlState(
            Connection connection,
            String sqlState,
            UUID organizationId,
            UUID branchId,
            UUID studentId,
            UUID authorizationId,
            String eventType,
            String decisionCode,
            String snapshot) throws SQLException {
        try {
            insertEvent(connection, organizationId, branchId, studentId,
                    authorizationId, eventType, decisionCode, snapshot);
            fail("Expected PostgreSQL SQLSTATE " + sqlState);
        } catch (SQLException exception) {
            assertThat(exception.getSQLState()).isEqualTo(sqlState);
        }
    }

    private static int countEvents(Connection connection) throws SQLException {
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT count(*) FROM gate_events")) {
            result.next();
            return result.getInt(1);
        }
    }

    private static String requiredEnvironmentVariable(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must point to the isolated PostgreSQL integration database.");
        }
        return value;
    }
}
