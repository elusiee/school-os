package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentAttemptRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidatePaperRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentPaperConfigRepository;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(classes = AssessmentAttemptPolicyPostgresIntegrationTest.TestApplication.class)
@EnabledIfEnvironmentVariable(
        named = "SCHOOL_OS_ATTEMPT_POLICY_IT_DB_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:5432/school_os_assessment_it_[0-9]{8}")
class AssessmentAttemptPolicyPostgresIntegrationTest {

    private static final String TEST_ROLE = "school_os_flyway_test";
    private static long attemptCountBeforeMigration;

    @Autowired private AssessmentAttemptRepository attemptRepository;
    @Autowired private AssessmentCandidateRepository candidateRepository;
    @Autowired private AssessmentCandidatePaperRepository candidatePaperRepository;
    @Autowired private AssessmentPaperConfigRepository paperConfigRepository;
    private final JdbcTemplate jdbcTemplate;

    @Autowired
    AssessmentAttemptPolicyPostgresIntegrationTest(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @DynamicPropertySource
    static void isolatedDatabaseProperties(DynamicPropertyRegistry registry) {
        String url = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_URL");
        String username = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_USERNAME");
        String password = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_PASSWORD");
        if (!url.matches("jdbc:postgresql://127\\.0\\.0\\.1:5432/school_os_assessment_it_[0-9]{8}")
                || !TEST_ROLE.equals(username)) {
            throw new IllegalStateException(
                    "Attempt policy integration tests require the isolated loopback assessment database and test role.");
        }
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> username);
        registry.add("spring.datasource.password", () -> password);
        registry.add("spring.datasource.hikari.read-only", () -> false);
        registry.add("spring.flyway.enabled", () -> false);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
        registry.add("spring.jpa.open-in-view", () -> false);
    }

    @BeforeAll
    static void migrateOnlyTheVerifiedIsolatedDatabase() throws Exception {
        String url = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_URL");
        String username = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_USERNAME");
        String password = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_PASSWORD");
        try (var connection = DriverManager.getConnection(url, username, password);
             var statement = connection.createStatement();
             var identity = statement.executeQuery("""
                     SELECT current_database(), current_user, inet_server_addr()::text,
                            (SELECT rolsuper FROM pg_roles WHERE rolname = current_user)
                     """)) {
            if (!identity.next()
                    || !identity.getString(1).matches("school_os_assessment_it_[0-9]{8}")
                    || !TEST_ROLE.equals(identity.getString(2))
                    || !identity.getString(3).startsWith("127.0.0.1")
                    || identity.getBoolean(4)) {
                throw new IllegalStateException(
                        "Refusing attempt policy migration outside the isolated non-superuser test database: "
                                + identity.getString(1) + "/" + identity.getString(2) + "/"
                                + identity.getString(3) + "/superuser=" + identity.getBoolean(4));
            }
            attemptCountBeforeMigration = countAttempts(connection);
        }
        Flyway flyway = Flyway.configure()
                .dataSource(url, username, password)
                .locations("classpath:db/migration")
                .load();
        String currentVersion = flyway.info().current().getVersion().getVersion();
        if (!"107".equals(currentVersion) && !"108".equals(currentVersion)
                && !"109".equals(currentVersion) && !"110".equals(currentVersion)) {
            throw new IllegalStateException(
                    "Attempt policy integration database must be at V107, V108, V109 or V110 before testing.");
        }
        flyway.migrate();
        if (!"110".equals(flyway.info().current().getVersion().getVersion())) {
            throw new IllegalStateException("The isolated assessment database did not reach V110.");
        }
    }

    @Test
    @Transactional
    void migratedSchemaAcceptsAttemptElevenAndKeepsTheActiveAttemptGuard() {
        assertThat(jdbcTemplate.queryForObject("SELECT current_database()", String.class))
                .matches("school_os_assessment_it_[0-9]{8}");
        assertThat(jdbcTemplate.queryForObject("SELECT current_user", String.class)).isEqualTo(TEST_ROLE);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT data_type FROM information_schema.columns
                WHERE table_schema = current_schema()
                  AND table_name = 'assessment_attempts'
                  AND column_name = 'attempt_number'
                """, String.class)).isEqualTo("integer");

        String probeTable = "attempt_number_probe";
        jdbcTemplate.execute("CREATE TEMP TABLE " + probeTable
                + " (LIKE assessment_attempts INCLUDING ALL) ON COMMIT DROP");
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID paperId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO attempt_number_probe (
                    id, organization_id, branch_id, session_id, candidate_id,
                    candidate_paper_id, attempt_number, status, started_at, deadline_at
                ) VALUES (?, ?, ?, ?, ?, ?, 11, 'IN_PROGRESS', CURRENT_TIMESTAMP,
                          CURRENT_TIMESTAMP + INTERVAL '60 minutes')
                """, UUID.randomUUID(), organizationId, branchId, sessionId, candidateId, paperId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT attempt_number FROM attempt_number_probe", Integer.class)).isEqualTo(11);
        assertThat(attemptCountBeforeMigration).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM assessment_attempts", Long.class)).isEqualTo(attemptCountBeforeMigration);
    }

    @Test
    @Transactional
    void migratedSchemaRejectsNonPositiveAttemptNumbers() {
        jdbcTemplate.execute("""
                CREATE TEMP TABLE attempt_active_probe
                (LIKE assessment_attempts INCLUDING ALL) ON COMMIT DROP
                """);

        assertThatThrownBy(() ->
                insertActiveProbe(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                        UUID.randomUUID(), UUID.randomUUID(), 0))
                .hasMessageContaining("violates check constraint");
    }

    @Test
    @Transactional
    void widenedAttemptNumberConversionPreservesAnExistingValue() {
        jdbcTemplate.execute("""
                CREATE TEMP TABLE attempt_migration_preservation_probe (
                    attempt_id UUID PRIMARY KEY,
                    attempt_number SMALLINT NOT NULL CHECK (attempt_number BETWEEN 1 AND 10),
                    status TEXT NOT NULL
                ) ON COMMIT DROP
                """);
        UUID attemptId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO attempt_migration_preservation_probe (attempt_id, attempt_number, status)
                VALUES (?, 10, 'SUBMITTED')
                """, attemptId);
        jdbcTemplate.execute("""
                ALTER TABLE attempt_migration_preservation_probe
                    ALTER COLUMN attempt_number TYPE INTEGER USING attempt_number::INTEGER
                """);
        jdbcTemplate.execute("""
                ALTER TABLE attempt_migration_preservation_probe
                    DROP CONSTRAINT attempt_migration_preservation_probe_attempt_number_check,
                    ADD CONSTRAINT chk_attempt_number_positive CHECK (attempt_number > 0)
                """);

        assertThat(jdbcTemplate.queryForMap("""
                SELECT attempt_id, attempt_number, status
                FROM attempt_migration_preservation_probe
                """))
                .containsEntry("attempt_id", attemptId)
                .containsEntry("attempt_number", 10)
                .containsEntry("status", "SUBMITTED");
    }

    @Test
    @Transactional
    void databaseStillRejectsTwoActiveAttemptsForOneCandidateAndSitting() {
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*) FROM pg_indexes
                WHERE schemaname = current_schema()
                  AND indexname = 'uq_assessment_active_attempt_candidate'
                """, Long.class)).isEqualTo(1);
        jdbcTemplate.execute("""
                CREATE TEMP TABLE attempt_active_probe
                (LIKE assessment_attempts INCLUDING ALL) ON COMMIT DROP
                """);
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID paperId = UUID.randomUUID();
        insertActiveProbe(organizationId, branchId, sessionId, candidateId, paperId, 11);

        assertThatThrownBy(() ->
                insertActiveProbe(organizationId, branchId, sessionId, candidateId, paperId, 12))
                .hasMessageContaining("duplicate key value violates unique constraint");
    }

    @Test
    @Transactional
    void jpaRepositoriesReadTheWidenedAttemptAndConfiguredPolicySchema() {
        UUID sessionId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();

        assertThat(attemptRepository.findActiveForUpdate(
                sessionId, candidateId, AssessmentAttemptStatus.IN_PROGRESS)).isEmpty();
        assertThat(candidateRepository.findForAttemptPolicy(
                sessionId, candidateId, UUID.randomUUID(), UUID.randomUUID())).isEmpty();
        assertThat(candidatePaperRepository.findByCandidateIdAndSnapshotVersionId(
                candidateId, versionId)).isEmpty();
        assertThat(paperConfigRepository.findByVersionId(versionId)).isEmpty();
    }

    @Test
    @Transactional
    void migratedAnswerTriggerRemainsAttachedToTheExistingAnswerTable() {
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*)
                FROM pg_trigger t
                JOIN pg_class c ON c.oid = t.tgrelid
                WHERE c.relname = 'assessment_attempt_answers'
                  AND NOT t.tgisinternal
                  AND t.tgname = 'trg_assessment_attempt_answer_submission_guard'
                  AND t.tgfoid = 'prevent_assessment_attempt_answer_mutation_after_submission()'::regprocedure
                """, Long.class)).isEqualTo(1);
        String functionDefinition = jdbcTemplate.queryForObject("""
                SELECT pg_get_functiondef(
                    'prevent_assessment_attempt_answer_mutation_after_submission()'::regprocedure)
                """, String.class);
        assertThat(functionDefinition).contains(
                "'SUBMITTED'", "'AUTO_SUBMITTED'", "'ABANDONED'", "'RESET'",
                "Submitted assessment attempt answers are immutable");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUBMITTED", "AUTO_SUBMITTED", "ABANDONED", "RESET"})
    @Transactional
    void databaseRejectsAnswerUpdatesForImmutableAttemptStatuses(String status) {
        UUID answerId = createAnswerGuardProbe(status);

        assertThatThrownBy(() -> jdbcTemplate.update("""
                UPDATE assessment_attempt_answers
                SET answer_json = '{"response":"changed"}'::jsonb
                WHERE id = ?
                """, answerId))
                .hasMessageContaining("Submitted assessment attempt answers are immutable");
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUBMITTED", "AUTO_SUBMITTED", "ABANDONED", "RESET"})
    @Transactional
    void databaseRejectsAnswerDeletesForImmutableAttemptStatuses(String status) {
        UUID answerId = createAnswerGuardProbe(status);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "DELETE FROM assessment_attempt_answers WHERE id = ?", answerId))
                .hasMessageContaining("Submitted assessment attempt answers are immutable");
    }

    @Test
    @Transactional
    void normalAnswerInsertAndUpdateRemainPossibleWhileAttemptIsInProgress() {
        UUID answerId = createAnswerGuardProbe("IN_PROGRESS");
        UUID secondAnswerId = UUID.randomUUID();

        jdbcTemplate.update("""
                INSERT INTO assessment_attempt_answers (id, attempt_id, answer_json)
                SELECT ?, attempt_id, '{"response":"second"}'::jsonb
                FROM assessment_attempt_answers WHERE id = ?
                """, secondAnswerId, answerId);
        jdbcTemplate.update("""
                UPDATE assessment_attempt_answers
                SET answer_json = '{"response":"updated"}'::jsonb
                WHERE id = ?
                """, answerId);

        assertThat(jdbcTemplate.queryForList("""
                SELECT answer_json ->> 'response'
                FROM assessment_attempt_answers ORDER BY id
                """, String.class)).contains("updated", "second");
    }

    @Test
    @Transactional
    void answerHistoryRemainsUnchangedAfterResetStatusTransition() {
        UUID answerId = createAnswerGuardProbe("SUBMITTED");

        jdbcTemplate.update("""
                UPDATE assessment_attempts
                SET status = 'RESET'
                WHERE id = (SELECT attempt_id FROM assessment_attempt_answers WHERE id = ?)
                """, answerId);

        assertThat(jdbcTemplate.queryForMap("""
                SELECT a.status, answer.answer_json ->> 'response' AS response
                FROM assessment_attempts a
                JOIN assessment_attempt_answers answer ON answer.attempt_id = a.id
                WHERE answer.id = ?
                """, answerId))
                .containsEntry("status", "RESET")
                .containsEntry("response", "original");
    }

    @Test
    void concurrentTransactionsCannotInsertTwoActiveAttemptsForOneCandidateAndSitting() throws Exception {
        String table = "attempt_concurrency_probe_" + UUID.randomUUID().toString().replace("-", "");
        String applicationName = "attempt-policy-" + UUID.randomUUID().toString().replace("-", "");
        jdbcTemplate.execute("CREATE TABLE " + table + " (LIKE assessment_attempts INCLUDING ALL)");
        var executor = Executors.newSingleThreadExecutor();
        try {
            UUID organizationId = UUID.randomUUID();
            UUID branchId = UUID.randomUUID();
            UUID sessionId = UUID.randomUUID();
            UUID candidateId = UUID.randomUUID();
            UUID paperId = UUID.randomUUID();
            try (var first = newConnection()) {
                first.setAutoCommit(false);
                insertActiveProbe(first, table, organizationId, branchId, sessionId, candidateId, paperId, 11);
                CountDownLatch secondInsertStarted = new CountDownLatch(1);
                var secondInsert = executor.submit(() -> {
                    try (var second = newConnection()) {
                        second.setAutoCommit(false);
                        try (var statement = second.createStatement()) {
                            statement.execute("SET application_name = '" + applicationName + "'");
                        }
                        secondInsertStarted.countDown();
                        try {
                            insertActiveProbe(second, table, organizationId, branchId,
                                    sessionId, candidateId, paperId, 12);
                            second.commit();
                            return "inserted";
                        } catch (SQLException exception) {
                            second.rollback();
                            return exception.getSQLState();
                        }
                    }
                });
                assertThat(secondInsertStarted.await(5, TimeUnit.SECONDS)).isTrue();
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                boolean waitingForFirstTransaction = false;
                while (System.nanoTime() < deadline) {
                    List<String> waitTypes = jdbcTemplate.query("""
                            SELECT wait_event_type FROM pg_stat_activity
                            WHERE application_name = ?
                            """, (result, row) -> result.getString(1), applicationName);
                    if (waitTypes.contains("Lock")) {
                        waitingForFirstTransaction = true;
                        break;
                    }
                    Thread.sleep(25);
                }
                first.commit();
                String secondState = secondInsert.get(5, TimeUnit.SECONDS);
                assertThat(waitingForFirstTransaction).isTrue();
                assertThat(secondState).isEqualTo("23505");
            }
        } finally {
            executor.shutdownNow();
            jdbcTemplate.execute("DROP TABLE IF EXISTS " + table);
        }
    }

    private void insertActiveProbe(
            UUID organizationId, UUID branchId, UUID sessionId, UUID candidateId, UUID paperId, int number) {
        jdbcTemplate.update("""
                INSERT INTO attempt_active_probe (
                    id, organization_id, branch_id, session_id, candidate_id,
                    candidate_paper_id, attempt_number, status, started_at, deadline_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 'IN_PROGRESS', CURRENT_TIMESTAMP,
                          CURRENT_TIMESTAMP + INTERVAL '60 minutes')
                """, UUID.randomUUID(), organizationId, branchId, sessionId, candidateId, paperId, number);
    }

    private UUID createAnswerGuardProbe(String status) {
        jdbcTemplate.execute("""
                CREATE TEMP TABLE assessment_attempts (
                    id UUID PRIMARY KEY,
                    status VARCHAR(24) NOT NULL
                ) ON COMMIT DROP
                """);
        jdbcTemplate.execute("""
                CREATE TEMP TABLE assessment_attempt_answers (
                    id UUID PRIMARY KEY,
                    attempt_id UUID NOT NULL,
                    answer_json JSONB NOT NULL
                ) ON COMMIT DROP
                """);
        jdbcTemplate.execute("""
                CREATE TRIGGER trg_assessment_attempt_answer_submission_guard
                BEFORE UPDATE OR DELETE ON assessment_attempt_answers
                FOR EACH ROW EXECUTE FUNCTION
                    prevent_assessment_attempt_answer_mutation_after_submission()
                """);
        UUID attemptId = UUID.randomUUID();
        UUID answerId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO assessment_attempts (id, status) VALUES (?, ?)", attemptId, status);
        jdbcTemplate.update("""
                INSERT INTO assessment_attempt_answers (id, attempt_id, answer_json)
                VALUES (?, ?, '{"response":"original"}'::jsonb)
                """, answerId, attemptId);
        return answerId;
    }

    private void insertActiveProbe(
            java.sql.Connection connection,
            String table,
            UUID organizationId,
            UUID branchId,
            UUID sessionId,
            UUID candidateId,
            UUID paperId,
            int number) throws SQLException {
        try (var statement = connection.prepareStatement("""
                INSERT INTO %s (
                    id, organization_id, branch_id, session_id, candidate_id,
                    candidate_paper_id, attempt_number, status, started_at, deadline_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 'IN_PROGRESS', CURRENT_TIMESTAMP,
                          CURRENT_TIMESTAMP + INTERVAL '60 minutes')
                """.formatted(table))) {
            statement.setObject(1, UUID.randomUUID());
            statement.setObject(2, organizationId);
            statement.setObject(3, branchId);
            statement.setObject(4, sessionId);
            statement.setObject(5, candidateId);
            statement.setObject(6, paperId);
            statement.setInt(7, number);
            statement.executeUpdate();
        }
    }

    private java.sql.Connection newConnection() throws SQLException {
        return DriverManager.getConnection(
                requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_URL"),
                requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_USERNAME"),
                requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_PASSWORD"));
    }

    private static long countAttempts(java.sql.Connection connection) throws Exception {
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT count(*) FROM assessment_attempts")) {
            if (!result.next()) throw new IllegalStateException("Could not read the isolated attempt count.");
            return result.getLong(1);
        }
    }

    private static String requiredEnvironmentVariable(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must identify the isolated assessment test database.");
        }
        return value;
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackages = "com.empuci.school_mgt_system")
    @EnableJpaRepositories(basePackageClasses = AssessmentAttemptRepository.class)
    static class TestApplication {
    }
}
