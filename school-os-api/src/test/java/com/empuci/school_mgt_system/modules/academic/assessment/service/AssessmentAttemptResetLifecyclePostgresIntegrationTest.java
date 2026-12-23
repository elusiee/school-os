package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.assessment.controller.AssessmentResultController;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptResetRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentAttemptRepository;
import com.empuci.school_mgt_system.modules.academic.repository.AcademicSessionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.repository.SubjectRepository;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.audit.repository.AuditLogRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.grading.service.CbtScoreTransferService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.repository.VenueRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentAttemptService;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentDeviceService;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentObjectiveMarkingService;

import java.sql.DriverManager;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(
        classes = AssessmentAttemptResetLifecyclePostgresIntegrationTest.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(
        named = "SCHOOL_OS_ATTEMPT_POLICY_IT_DB_URL",
        matches = "jdbc:postgresql://127\\.0\\.0\\.1:5432/school_os_assessment_it_[0-9]{8}")
class AssessmentAttemptResetLifecyclePostgresIntegrationTest {

    private static final String TEST_ROLE = "school_os_flyway_test";
    private static final String RESET_PERMISSION = "ASSESSMENT_ATTEMPT_RESET";
    private static final String REASON = "Approved candidate retake";
    private static final String CANDIDATE_TOKEN = "test-candidate-token";
    private static final String DEVICE_TOKEN = "test-device-token";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private AssessmentAttemptService attemptService;
    @Autowired private AssessmentResultController resultController;
    @Autowired private UserRepository userRepository;

    @MockitoBean private AssessmentDeviceService deviceService;
    @MockitoBean private AssessmentAccessService assessmentAccess;
    @MockitoBean private AssessmentObjectiveMarkingService objectiveMarker;
    @MockitoBean private SecurityContextHelper securityContextHelper;
    @MockitoBean private CbtScoreTransferService transferService;
    @MockitoSpyBean private AuditService auditService;

    private TransactionTemplate transactions;
    private Fixture fixture;

    @DynamicPropertySource
    static void isolatedDatabaseProperties(DynamicPropertyRegistry registry) {
        String url = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_URL");
        String username = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_USERNAME");
        String password = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_PASSWORD");
        if (!url.matches("jdbc:postgresql://127\\.0\\.0\\.1:5432/school_os_assessment_it_[0-9]{8}")
                || !TEST_ROLE.equals(username)) {
            throw new IllegalStateException(
                    "Retake lifecycle tests require the isolated loopback assessment database and test role.");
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
    static void verifyIsolatedDatabaseIdentityAndMigrationVersion() throws Exception {
        String url = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_URL");
        String username = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_USERNAME");
        String password = requiredEnvironmentVariable("SCHOOL_OS_ATTEMPT_POLICY_IT_DB_PASSWORD");
        try (var connection = DriverManager.getConnection(url, username, password)) {
            connection.setReadOnly(true);
            try (var statement = connection.createStatement();
                 var result = statement.executeQuery("""
                         SELECT current_database(), current_user, inet_server_addr()::text,
                                (SELECT rolsuper FROM pg_roles WHERE rolname = current_user),
                                (SELECT version FROM flyway_schema_history
                                 WHERE success ORDER BY installed_rank DESC LIMIT 1)
                         """)) {
                if (!result.next()
                        || !result.getString(1).matches("school_os_assessment_it_[0-9]{8}")
                        || !TEST_ROLE.equals(result.getString(2))
                        || !result.getString(3).startsWith("127.0.0.1")
                        || result.getBoolean(4)
                        || (!"108".equals(result.getString(5))
                        && !"109".equals(result.getString(5))
                        && !"110".equals(result.getString(5)))) {
                    throw new IllegalStateException(
                            "Refusing lifecycle test writes outside the verified isolated V108/V109/V110 database.");
                }
            }
        }
        Flyway.configure().dataSource(url, username, password)
                .locations("classpath:db/migration").load().migrate();
        try (var connection = DriverManager.getConnection(url, username, password)) {
            connection.setReadOnly(true);
            try (var statement = connection.createStatement();
                 var result = statement.executeQuery("""
                         SELECT current_database(), current_user, inet_server_addr()::text,
                                (SELECT rolsuper FROM pg_roles WHERE rolname = current_user),
                                (SELECT version FROM flyway_schema_history
                                 WHERE success ORDER BY installed_rank DESC LIMIT 1)
                         """)) {
                if (!result.next()
                        || !result.getString(1).matches("school_os_assessment_it_[0-9]{8}")
                        || !TEST_ROLE.equals(result.getString(2))
                        || !result.getString(3).startsWith("127.0.0.1")
                        || result.getBoolean(4)
                        || !"110".equals(result.getString(5))) {
                    throw new IllegalStateException(
                            "Refusing lifecycle test writes before verified isolated V110 schema.");
                }
            }
        }
    }

    @org.junit.jupiter.api.BeforeEach
    void initializeTransactionTemplate() {
        transactions = new TransactionTemplate(transactionManager);
    }

    @AfterEach
    void cleanTestOwnedRowsAndContexts() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
        BranchContext.clear();
        if (fixture != null) {
            transactions.executeWithoutResult(status -> {
                assertDatabaseIdentityForWrite();
                disableImmutableFixtureTriggers();
                try {
                    deleteFixtureRows();
                } finally {
                    enableImmutableFixtureTriggers();
                }
            });
            fixture = null;
        }
    }

    @Test
    void controllerRejectsResetWithoutThePermissionBeforeAnyDatabaseMutation() {
        Fixture f = createScenario(2, 1, "DRAFT", false);
        authenticate(f, false);

        assertThatThrownBy(() -> resultController.reset(
                f.targetAttemptId, new AssessmentAttemptResetRequest(REASON)))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(attemptStatus(f.targetAttemptId)).isEqualTo("SUBMITTED");
        assertThat(resetEventCount(f.targetAttemptId)).isZero();
    }

    @Test
    void authorizedControllerStillRejectsBlankResetReasonWithoutMutation() {
        Fixture f = createScenario(2, 1, "DRAFT", true);
        authenticate(f, true);

        assertThatThrownBy(() -> resultController.reset(
                f.targetAttemptId, new AssessmentAttemptResetRequest("  ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("reset reason");

        assertThat(attemptStatus(f.targetAttemptId)).isEqualTo("SUBMITTED");
        assertThat(resetEventCount(f.targetAttemptId)).isZero();
    }

    @Test
    void unreleasedLeaseBlocksResetAndKeepsComputerReserved() {
        Fixture f = createScenario(2, 1, "DRAFT", false);
        authenticate(f, true);

        assertThatThrownBy(() -> resultController.reset(
                f.targetAttemptId, new AssessmentAttemptResetRequest(REASON)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("confirmed secure release");

        assertThat(attemptStatus(f.targetAttemptId)).isEqualTo("SUBMITTED");
        assertThat(leaseStatus(f.initialLeaseId)).isEqualTo("SUBMITTED_PENDING_RELEASE");
        assertThat(activeLeaseCount(f.computerId)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT operational_status FROM assessment_computers WHERE id = ?",
                String.class, f.computerId)).isEqualTo("ACTIVE");
        assertThat(resetEventCount(f.targetAttemptId)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPROVED", "PUBLISHED", "CORRECTED"})
    void approvedPublishedAndCorrectedResultsCannotBeReset(String resultStatus) {
        Fixture f = createScenario(2, 1, resultStatus, true);
        authenticate(f, true);

        assertThatThrownBy(() -> resultController.reset(
                f.targetAttemptId, new AssessmentAttemptResetRequest(REASON)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("approved or published");

        assertThat(attemptStatus(f.targetAttemptId)).isEqualTo("SUBMITTED");
        assertThat(resultStatus(f.targetResultId)).isEqualTo(resultStatus);
        assertThat(resetEventCount(f.targetAttemptId)).isZero();
    }

    @Test
    void authorizedResetPersistsAuditAndHistoryThenStartsTheBoundNextAttempt() {
        Fixture f = createScenario(2, 1, "DRAFT", false);
        authenticate(f, true);

        assertThatThrownBy(() -> resultController.reset(
                f.targetAttemptId, new AssessmentAttemptResetRequest(REASON)))
                .isInstanceOf(ConflictException.class);
        assertThat(activeLeaseCount(f.computerId)).isEqualTo(1);
        assertThat(leaseStatus(f.initialLeaseId)).isEqualTo("SUBMITTED_PENDING_RELEASE");

        securelyRelease(f, f.targetAttemptId, f.initialLeaseId);
        UUID nextLeaseId = createNextLease(f);
        configureCandidateDevice(f, nextLeaseId);

        Map<String, Object> answerBefore = answerState(f.answerId);
        Map<String, Object> resultBefore = resultState(f.targetResultId);
        List<UUID> originalEventIds = eventIds(f.targetAttemptId);
        OffsetDateTime beforeReset = OffsetDateTime.now();

        var response = resultController.reset(
                f.targetAttemptId, new AssessmentAttemptResetRequest(REASON));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Map<String, Object> reset = jdbc.queryForMap("""
                SELECT status, reset_by, reset_at >= ? AS reset_after_request, reset_reason
                FROM assessment_attempts WHERE id = ?
                """, beforeReset, f.targetAttemptId);
        assertThat(reset.get("status")).isEqualTo("RESET");
        assertThat(reset.get("reset_by")).isEqualTo(f.actorId);
        assertThat(reset.get("reset_after_request")).isEqualTo(true);
        assertThat(reset.get("reset_reason")).isEqualTo(REASON);
        assertThat(answerState(f.answerId)).isEqualTo(answerBefore);
        assertThat(resultState(f.targetResultId)).isEqualTo(resultBefore);
        assertThat(eventIds(f.targetAttemptId)).containsAll(originalEventIds);
        assertThat(resetEventCount(f.targetAttemptId)).isEqualTo(1);
        Map<String, Object> resetEvent = jdbc.queryForMap("""
                SELECT event_type, details_json ->> 'actorId' AS actor_id,
                       details_json ->> 'reason' AS reason,
                       details_json ->> 'resetAt' AS reset_at
                FROM assessment_attempt_events
                WHERE attempt_id = ? AND event_type = 'ATTEMPT_RESET'
                """, f.targetAttemptId);
        assertThat(resetEvent.get("actor_id")).isEqualTo(f.actorId.toString());
        assertThat(resetEvent.get("reason")).isEqualTo(REASON);
        assertThat(resetEvent.get("reset_at").toString()).isNotBlank();
        Map<String, Object> audit = jdbc.queryForMap("""
                SELECT organization_id, branch_id, actor_id, action, entity_type,
                       entity_id, details
                FROM audit_logs
                WHERE action = 'ASSESSMENT_ATTEMPT_RESET' AND entity_id = ?
                """, f.targetAttemptId);
        assertThat(audit.get("organization_id")).isEqualTo(f.organizationId);
        assertThat(audit.get("branch_id")).isEqualTo(f.branchId);
        assertThat(audit.get("actor_id")).isEqualTo(f.actorId);
        assertThat(audit.get("details").toString()).contains(REASON, f.candidateId.toString());
        assertThat(leaseStatus(f.initialLeaseId)).isEqualTo("RELEASED");
        assertThat(activeLeaseCount(f.computerId)).isEqualTo(1);

        var next = attemptService.start(f.sessionId, CANDIDATE_TOKEN, DEVICE_TOKEN);
        assertThat(next.attemptNumber()).isEqualTo(2);
        Map<String, Object> persistedNext = jdbc.queryForMap("""
                SELECT attempt_number, status, organization_id, branch_id,
                       candidate_id, device_lease_id
                FROM assessment_attempts WHERE id = ?
                """, next.attemptId());
        assertThat(persistedNext.get("attempt_number")).isEqualTo(2);
        assertThat(persistedNext.get("status")).isEqualTo("IN_PROGRESS");
        assertThat(persistedNext.get("organization_id")).isEqualTo(f.organizationId);
        assertThat(persistedNext.get("branch_id")).isEqualTo(f.branchId);
        assertThat(persistedNext.get("candidate_id")).isEqualTo(f.candidateId);
        assertThat(persistedNext.get("device_lease_id")).isEqualTo(nextLeaseId);
        assertThat(leaseStatus(nextLeaseId)).isEqualTo("IN_USE");
        assertThat(activeLeaseCount(f.computerId)).isEqualTo(1);
    }

    @Test
    void defaultPolicyAllowsFirstAttemptAndRejectsRetakeAfterCompletion() {
        Fixture f = createScenario(null, 0, "DRAFT", false);
        UUID firstLeaseId = f.initialLeaseId;
        configureCandidateDevice(f, firstLeaseId);

        var first = attemptService.start(f.sessionId, CANDIDATE_TOKEN, DEVICE_TOKEN);

        assertThat(first.attemptNumber()).isEqualTo(1);
        assertThat(firstLeaseId).isEqualTo(jdbc.queryForObject(
                "SELECT device_lease_id FROM assessment_attempts WHERE id = ?",
                UUID.class, first.attemptId()));
        securelyRelease(f, first.attemptId(), firstLeaseId);
        UUID secondLeaseId = createNextLease(f);
        configureCandidateDevice(f, secondLeaseId);

        assertThatThrownBy(() -> attemptService.start(
                f.sessionId, CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("attempt limit");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM assessment_attempts
                WHERE session_id = ? AND candidate_id = ?
                """, Long.class, f.sessionId, f.candidateId)).isEqualTo(1);
        assertThat(leaseStatus(secondLeaseId)).isEqualTo("CREDENTIAL_REDEEMED");
    }

    @Test
    void configuredHigherLimitAllowsNextAttemptWithPersistedCandidateAndDeviceBinding() {
        Fixture f = createScenario(3, 1, "DRAFT", true);
        UUID nextLeaseId = createNextLease(f);
        configureCandidateDevice(f, nextLeaseId);

        var second = attemptService.start(f.sessionId, CANDIDATE_TOKEN, DEVICE_TOKEN);

        assertThat(second.attemptNumber()).isEqualTo(2);
        Map<String, Object> persisted = jdbc.queryForMap("""
                SELECT attempt_number, candidate_id, device_lease_id, organization_id, branch_id
                FROM assessment_attempts WHERE id = ?
                """, second.attemptId());
        assertThat(persisted.get("attempt_number")).isEqualTo(2);
        assertThat(persisted.get("candidate_id")).isEqualTo(f.candidateId);
        assertThat(persisted.get("device_lease_id")).isEqualTo(nextLeaseId);
        assertThat(persisted.get("organization_id")).isEqualTo(f.organizationId);
        assertThat(persisted.get("branch_id")).isEqualTo(f.branchId);
    }

    @Test
    void rejectsStartWhenConfiguredAttemptLimitIsExhausted() {
        Fixture f = createScenario(2, 2, "DRAFT", true);
        UUID nextLeaseId = createNextLease(f);
        configureCandidateDevice(f, nextLeaseId);

        assertThatThrownBy(() -> attemptService.start(
                f.sessionId, CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("attempt limit");
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM assessment_attempts
                WHERE session_id = ? AND candidate_id = ?
                """, Long.class, f.sessionId, f.candidateId)).isEqualTo(2);
        assertThat(leaseStatus(nextLeaseId)).isEqualTo("CREDENTIAL_REDEEMED");
    }

    @Test
    void resetCannotCrossTenantOrBranchBoundaries() {
        Fixture f = createScenario(2, 1, "DRAFT", true);
        authenticate(f, true);

        BranchContext.setBranchId(f.otherBranchId);
        assertThatThrownBy(() -> resultController.reset(
                f.targetAttemptId, new AssessmentAttemptResetRequest(REASON)))
                .isInstanceOf(RuntimeException.class);
        BranchContext.setBranchId(f.branchId);
        TenantContext.setOrganizationId(f.otherOrganizationId);

        assertThatThrownBy(() -> resultController.reset(
                f.targetAttemptId, new AssessmentAttemptResetRequest(REASON)))
                .isInstanceOf(RuntimeException.class);

        TenantContext.setOrganizationId(f.organizationId);
        assertThat(attemptStatus(f.targetAttemptId)).isEqualTo("SUBMITTED");
        assertThat(resetEventCount(f.targetAttemptId)).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM audit_logs
                WHERE action = 'ASSESSMENT_ATTEMPT_RESET' AND entity_id = ?
                """, Long.class, f.targetAttemptId)).isZero();
    }

    @Test
    void auditFailureRollsBackResetEventAndLeavesCandidateAndComputerSafe() {
        Fixture f = createScenario(2, 1, "DRAFT", true);
        authenticate(f, true);
        int originalEventCount = eventIds(f.targetAttemptId).size();
        doThrow(new IllegalStateException("simulated audit persistence failure"))
                .when(auditService).record(
                        any(User.class), eq(f.branchId), eq("ASSESSMENT_ATTEMPT_RESET"),
                        eq("ASSESSMENT_ATTEMPT"), eq(f.targetAttemptId), anyString());

        assertThatThrownBy(() -> resultController.reset(
                f.targetAttemptId, new AssessmentAttemptResetRequest(REASON)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("simulated audit persistence failure");

        assertThat(attemptStatus(f.targetAttemptId)).isEqualTo("SUBMITTED");
        assertThat(resetEventCount(f.targetAttemptId)).isZero();
        assertThat(eventIds(f.targetAttemptId)).hasSize(originalEventCount);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM assessment_candidates WHERE id = ?", Long.class, f.candidateId))
                .isEqualTo(1);
        assertThat(leaseStatus(f.initialLeaseId)).isEqualTo("RELEASED");
        assertThat(activeLeaseCount(f.computerId)).isZero();
        assertThat(jdbc.queryForObject(
                "SELECT candidate_token_hash FROM assessment_device_leases WHERE id = ?",
                String.class, f.initialLeaseId)).isNull();
        assertThat(jdbc.queryForObject(
                "SELECT operational_status FROM assessment_computers WHERE id = ?",
                String.class, f.computerId)).isEqualTo("ACTIVE");
    }

    @Test
    void concurrentResetAndStartCannotExceedTheConfiguredAttemptLimit() throws Exception {
        Fixture f = createScenario(2, 1, "DRAFT", true);
        UUID nextLeaseId = createNextLease(f);
        configureCandidateDevice(f, nextLeaseId);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var reset = executor.submit(() -> {
                ready.countDown();
                start.await();
                authenticateThread(f);
                try {
                    resultController.reset(f.targetAttemptId, new AssessmentAttemptResetRequest(REASON));
                    return "RESET";
                } catch (ConflictException exception) {
                    return "CONFLICT";
                } finally {
                    clearThreadContext();
                }
            });
            var nextAttempt = executor.submit(() -> {
                ready.countDown();
                start.await();
                authenticateThread(f);
                try {
                    return attemptService.start(f.sessionId, CANDIDATE_TOKEN, DEVICE_TOKEN).attemptNumber();
                } finally {
                    clearThreadContext();
                }
            });
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            assertThat(reset.get(20, TimeUnit.SECONDS)).isIn("RESET", "CONFLICT");
            assertThat(nextAttempt.get(20, TimeUnit.SECONDS)).isEqualTo(2);
        }

        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM assessment_attempts
                WHERE session_id = ? AND candidate_id = ?
                """, Long.class, f.sessionId, f.candidateId)).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM assessment_attempts
                WHERE session_id = ? AND candidate_id = ? AND status = 'IN_PROGRESS'
                """, Long.class, f.sessionId, f.candidateId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM assessment_attempts
                WHERE session_id = ? AND candidate_id = ? AND attempt_number = 2
                  AND device_lease_id = ?
                """, Long.class, f.sessionId, f.candidateId, nextLeaseId)).isEqualTo(1);
    }

    private Fixture createScenario(
            Integer maxAttempts, int priorAttempts, String resultStatus, boolean securelyReleased) {
        Fixture value = Fixture.create();
        transactions.executeWithoutResult(status -> {
            assertDatabaseIdentityForWrite();
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM permissions WHERE code = ?", Long.class, RESET_PERMISSION)).isEqualTo(1);
            OffsetDateTime now = OffsetDateTime.now();
            jdbc.update("INSERT INTO organizations (id, name, slug) VALUES (?, ?, ?)",
                    value.organizationId, "CBT Retake Test", "cbt-it-" + value.runId);
            jdbc.update("INSERT INTO organizations (id, name, slug) VALUES (?, ?, ?)",
                    value.otherOrganizationId, "CBT Isolation Test", "cbt-isolation-" + value.runId);
            jdbc.update("INSERT INTO branches (id, organization_id, name, code) VALUES (?, ?, ?, ?)",
                    value.branchId, value.organizationId, "Primary Test Branch", "IT-" + value.code);
            jdbc.update("INSERT INTO branches (id, organization_id, name, code) VALUES (?, ?, ?, ?)",
                    value.otherBranchId, value.organizationId, "Other Test Branch", "OTHER-" + value.code);
            jdbc.update("INSERT INTO branches (id, organization_id, name, code) VALUES (?, ?, ?, ?)",
                    value.foreignBranchId, value.otherOrganizationId, "Foreign Test Branch", "FOREIGN-" + value.code);
            jdbc.update("""
                    INSERT INTO users (id, organization_id, email, password_hash, first_name, last_name)
                    VALUES (?, ?, ?, 'integration-test-hash', 'CBT', 'Staff')
                    """, value.actorId, value.organizationId, "cbt-staff-" + value.runId + "@example.test");
            jdbc.update("""
                    INSERT INTO academic_sessions (id, organization_id, name, start_date, end_date)
                    VALUES (?, ?, 'CBT Integration Session', DATE '2026-01-01', DATE '2027-01-01')
                    """, value.academicSessionId, value.organizationId);
            jdbc.update("""
                    INSERT INTO terms (id, academic_session_id, name, start_date, end_date, sequence)
                    VALUES (?, ?, 'CBT Integration Term', DATE '2026-01-01', DATE '2027-01-01', 1)
                    """, value.termId, value.academicSessionId);
            jdbc.update("""
                    INSERT INTO subjects (id, organization_id, name, code)
                    VALUES (?, ?, 'CBT Integration Subject', ?)
                    """, value.subjectId, value.organizationId, "IT-" + value.code);
            jdbc.update("""
                    INSERT INTO student_profiles (
                        id, branch_id, admission_number, first_name, last_name,
                        date_of_birth, gender, admission_date, organization_id
                    ) VALUES (?, ?, ?, 'Test', 'Candidate', DATE '2008-01-01',
                              'OTHER'::gender_enum, DATE '2026-01-01', ?)
                    """, value.studentId, value.branchId, "IT-" + value.code, value.organizationId);
            jdbc.update("""
                    INSERT INTO venues (id, organization_id, branch_id, name, venue_type)
                    VALUES (?, ?, ?, ?, 'EXAMINATION_HALL')
                    """, value.venueId, value.organizationId, value.branchId, "CBT Venue " + value.code);
            jdbc.update("""
                    INSERT INTO assessments (
                        id, organization_id, branch_id, academic_session_id, term_id,
                        name, assessment_type, start_date, end_date, created_by
                    ) VALUES (?, ?, ?, ?, ?, 'CBT Retake Assessment', 'TEST',
                              DATE '2026-12-01', DATE '2026-12-31', ?)
                    """, value.assessmentId, value.organizationId, value.branchId,
                    value.academicSessionId, value.termId, value.actorId);
            jdbc.update("""
                    INSERT INTO assessment_versions (
                        id, assessment_id, version_number, status, validated_at,
                        published_at, published_by, created_by
                    ) VALUES (?, ?, 1, 'PUBLISHED', ?, ?, ?, ?)
                    """, value.versionId, value.assessmentId, now, now, value.actorId, value.actorId);
            jdbc.update("""
                    INSERT INTO question_bank_questions (id, organization_id, owner_user_id, created_by)
                    VALUES (?, ?, ?, ?)
                    """, value.questionId, value.organizationId, value.actorId, value.actorId);
            jdbc.update("""
                    INSERT INTO question_bank_versions (
                        id, organization_id, question_id, version_number, question_type,
                        subject_id, max_marks, prompt_json, options_json, answer_key_json,
                        marking_rules_json, tags_json, tags_text, prompt_text, prompt_hash,
                        status, created_by, reviewed_by, reviewed_at
                    ) VALUES (?, ?, ?, 1, 'SINGLE_CHOICE', ?, 1.00,
                              '{"text":"Persisted test question"}'::jsonb, '[]'::jsonb,
                              '{"correctOptionId":"00000000-0000-0000-0000-000000000001"}'::jsonb,
                              '{}'::jsonb, '[]'::jsonb, '', 'Persisted test question', ?,
                              'APPROVED', ?, ?, ?)
                    """, value.questionVersionId, value.organizationId, value.questionId,
                    value.subjectId, "a".repeat(64), value.actorId, value.actorId, now);
            jdbc.update("""
                    INSERT INTO assessment_paper_configs (
                        version_id, organization_id, build_mode, duration_minutes, total_marks, max_attempts
                    ) VALUES (?, ?, 'MANUAL', 60, 1.00, ?)
                    """, value.versionId, value.organizationId, maxAttempts == null ? 1 : maxAttempts);
            jdbc.update("""
                    INSERT INTO assessment_paper_sections (id, version_id, subject_id, title, section_order)
                    VALUES (?, ?, ?, 'Persisted Section', 1)
                    """, value.paperSectionId, value.versionId, value.subjectId);
            jdbc.update("""
                    INSERT INTO assessment_paper_pools (
                        id, section_id, pool_order, label, selection_strategy, selection_count
                    ) VALUES (?, ?, 1, 'Fixed Question', 'FIXED', 1)
                    """, value.paperPoolId, value.paperSectionId);
            jdbc.update("""
                    INSERT INTO assessment_paper_pool_questions (id, pool_id, question_version_id, question_order)
                    VALUES (?, ?, ?, 1)
                    """, value.paperPoolQuestionId, value.paperPoolId, value.questionVersionId);

            String paperJson = paperJson(value.questionVersionId, maxAttempts);
            jdbc.update("""
                    INSERT INTO assessment_paper_snapshots (
                        id, version_id, paper_json, answer_key_json, print_paper_json,
                        print_answer_key_json, snapshot_sha256, published_by
                    ) VALUES (?, ?, ?::jsonb, '{}'::jsonb, ?::jsonb, '{}'::jsonb, ?, ?)
                    """, value.snapshotId, value.versionId, paperJson, paperJson,
                    "0".repeat(64), value.actorId);
            jdbc.update("""
                    INSERT INTO assessment_paper_snapshot_questions (id, snapshot_id, question_version_id, pool_id)
                    VALUES (?, ?, ?, ?)
                    """, value.snapshotQuestionId, value.snapshotId,
                    value.questionVersionId, value.paperPoolId);
            jdbc.update("""
                    INSERT INTO assessment_sessions (
                        id, version_id, subject_id, assessment_date, start_time, end_time, venue_id, status
                    ) VALUES (?, ?, ?, DATE '2026-12-23', TIME '09:00', TIME '10:00', ?, 'SCHEDULED')
                    """, value.sessionId, value.versionId, value.subjectId, value.venueId);
            jdbc.update("""
                    INSERT INTO assessment_candidates (id, session_id, student_profile_id, source, included)
                    VALUES (?, ?, ?, 'INDIVIDUAL', TRUE)
                    """, value.candidateId, value.sessionId, value.studentId);
            jdbc.update("""
                    INSERT INTO assessment_candidate_papers (
                        id, snapshot_id, candidate_id, paper_json, answer_key_json, variant_sha256
                    ) VALUES (?, ?, ?, ?::jsonb, '{}'::jsonb, ?)
                    """, value.candidatePaperId, value.snapshotId, value.candidateId,
                    paperJson, "1".repeat(64));
            jdbc.update("""
                    INSERT INTO assessment_computers (
                        id, organization_id, branch_id, venue_id, code, display_name,
                        operational_status, enrolled_at, device_token_hash, created_by
                    ) VALUES (?, ?, ?, ?, ?, 'Persisted CBT Computer', 'ACTIVE', ?, ?, ?)
                    """, value.computerId, value.organizationId, value.branchId, value.venueId,
                    "PC-" + value.code, now, "2".repeat(64), value.actorId);

            int existingAttempts = Math.max(priorAttempts, 0);
            for (int attemptNumber = 1; attemptNumber <= existingAttempts; attemptNumber++) {
                UUID attemptId = attemptNumber == existingAttempts
                        ? value.targetAttemptId : UUID.randomUUID();
                value.attemptIds.add(attemptId);
            }
            if (existingAttempts > 0) {
                insertLease(value, value.initialLeaseId,
                        securelyReleased ? "RELEASED" : "SUBMITTED_PENDING_RELEASE",
                        value.targetAttemptId, now);
                for (int attemptNumber = 1; attemptNumber <= existingAttempts; attemptNumber++) {
                    UUID attemptId = value.attemptIds.get(attemptNumber - 1);
                    boolean target = attemptNumber == existingAttempts;
                    jdbc.update("""
                            INSERT INTO assessment_attempts (
                                id, organization_id, branch_id, session_id, candidate_id,
                                candidate_paper_id, device_lease_id, attempt_number, status,
                                started_at, deadline_at, submitted_at
                            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                            """, attemptId, value.organizationId, value.branchId, value.sessionId,
                            value.candidateId, value.candidatePaperId, value.initialLeaseId,
                            attemptNumber, target ? "SUBMITTED" : "RESET", now.minusHours(1),
                            now.plusHours(1), now.minusMinutes(1));
                    UUID resultId = target ? value.targetResultId : UUID.randomUUID();
                    value.resultIds.add(resultId);
                    insertResult(value, resultId, attemptId,
                            target ? resultStatus : "DRAFT", now);
                    jdbc.update("""
                            INSERT INTO assessment_attempt_events (
                                id, organization_id, branch_id, attempt_id, event_type, details_json
                            ) VALUES (?, ?, ?, ?, 'ATTEMPT_SUBMITTED', '{"source":"integration-fixture"}'::jsonb)
                            """, UUID.randomUUID(), value.organizationId, value.branchId, attemptId);
                    if (target) {
                        jdbc.update("""
                                INSERT INTO assessment_attempt_answers (
                                    id, attempt_id, question_number, question_version_id, answer_json, sync_version
                                ) VALUES (?, ?, 1, ?, '{"optionId":"00000000-0000-0000-0000-000000000001"}'::jsonb, 3)
                                """, value.answerId, attemptId, value.questionVersionId);
                    }
                }
                if (securelyReleased) insertDeviceReleaseEvent(value, now);
            } else {
                insertLease(value, value.initialLeaseId, "CREDENTIAL_REDEEMED", null, now);
            }
        });
        fixture = value;
        return value;
    }

    private void insertResult(Fixture f, UUID resultId, UUID attemptId, String status, OffsetDateTime now) {
        boolean approved = status.equals("APPROVED") || status.equals("PUBLISHED") || status.equals("CORRECTED");
        boolean published = status.equals("PUBLISHED") || status.equals("CORRECTED");
        boolean corrected = status.equals("CORRECTED");
        jdbc.update("""
                INSERT INTO assessment_attempt_results (
                    id, organization_id, branch_id, attempt_id, status, total_awarded,
                    total_maximum, approved_by, approved_at, published_at,
                    correction_reason, corrected_by, corrected_at
                ) VALUES (?, ?, ?, ?, ?, 0.75, 1.00, ?, ?, ?, ?, ?, ?)
                """, resultId, f.organizationId, f.branchId, attemptId, status,
                approved ? f.actorId : null, approved ? now.minusMinutes(2) : null,
                published ? now.minusMinutes(1) : null,
                corrected ? "Previously authorized correction" : null,
                corrected ? f.actorId : null, corrected ? now.minusSeconds(30) : null);
    }

    private void insertLease(
            Fixture f, UUID leaseId, String status, UUID submissionId, OffsetDateTime now) {
        boolean released = status.equals("RELEASED");
        boolean submitted = submissionId != null;
        jdbc.update("""
                INSERT INTO assessment_device_leases (
                    id, organization_id, branch_id, computer_id, session_id, candidate_id,
                    status, assignment_reason, assigned_by, access_code_hash, access_code_expires_at,
                    candidate_token_hash, candidate_token_expires_at, submission_reference,
                    submission_confirmed_at, release_confirmed_at, released_by, release_reason
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 'Persisted lifecycle fixture', ?, ?, ?,
                          ?, ?, ?, ?, ?, ?, ?)
                """, leaseId, f.organizationId, f.branchId, f.computerId, f.sessionId,
                f.candidateId, status, f.actorId,
                released ? null : "3".repeat(64),
                released ? null : now.plusMinutes(5),
                released ? null : "4".repeat(64),
                released ? null : now.plusMinutes(5),
                submissionId,
                submitted ? now.minusMinutes(1) : null,
                released ? now : null,
                released ? f.actorId : null,
                released ? "SECURE_DEVICE_RELEASE" : null);
        f.leaseIds.add(leaseId);
    }

    private void securelyRelease(Fixture f, UUID attemptId, UUID leaseId) {
        transactions.executeWithoutResult(status -> {
            assertDatabaseIdentityForWrite();
            OffsetDateTime now = OffsetDateTime.now();
            jdbc.update("""
                    UPDATE assessment_device_leases
                    SET status = 'RELEASED', release_confirmed_at = ?, released_by = ?,
                        release_reason = 'SECURE_DEVICE_RELEASE',
                        candidate_token_hash = NULL, candidate_token_expires_at = NULL
                    WHERE id = ?
                    """, now, f.actorId, leaseId);
            jdbc.update("""
                    UPDATE assessment_attempts
                    SET status = 'SUBMITTED', submitted_at = COALESCE(submitted_at, ?)
                    WHERE id = ?
                    """, now, attemptId);
            insertDeviceReleaseEvent(f, now);
        });
    }

    private UUID createNextLease(Fixture f) {
        UUID id = UUID.randomUUID();
        transactions.executeWithoutResult(status -> {
            assertDatabaseIdentityForWrite();
            insertLease(f, id, "CREDENTIAL_REDEEMED", null, OffsetDateTime.now());
        });
        return id;
    }

    private void insertDeviceReleaseEvent(Fixture f, OffsetDateTime now) {
        jdbc.update("""
                INSERT INTO assessment_device_events (
                    id, organization_id, branch_id, computer_id, lease_id, actor_user_id,
                    event_type, reason, occurred_at
                ) VALUES (?, ?, ?, ?, ?, ?, 'SECURE_RELEASE_CONFIRMED',
                          'SECURE_DEVICE_RELEASE', ?)
                """, UUID.randomUUID(), f.organizationId, f.branchId, f.computerId,
                f.initialLeaseId, f.actorId, now);
    }

    private void configureCandidateDevice(Fixture f, UUID leaseId) {
        AssessmentCandidate candidate = new AssessmentCandidate();
        candidate.setId(f.candidateId);
        AssessmentSession session = new AssessmentSession();
        session.setId(f.sessionId);
        AssessmentComputer computer = new AssessmentComputer();
        computer.setId(f.computerId);
        AssessmentDeviceLease lease = new AssessmentDeviceLease();
        lease.setId(leaseId);
        lease.setOrganizationId(f.organizationId);
        lease.setBranchId(f.branchId);
        lease.setSession(session);
        lease.setCandidate(candidate);
        lease.setComputer(computer);
        when(deviceService.requireCandidateAccess(
                eq(CANDIDATE_TOKEN), eq(DEVICE_TOKEN), eq(f.sessionId))).thenReturn(lease);
        doAnswer(invocation -> {
            int updated = jdbc.update("""
                    UPDATE assessment_device_leases SET status = 'IN_USE'
                    WHERE id = ? AND status = 'CREDENTIAL_REDEEMED'
                    """, leaseId);
            if (updated != 1) throw new IllegalStateException("The test device lease was not redeemable.");
            return null;
        }).when(deviceService).confirmAttemptStarted(f.candidateId, f.sessionId, f.computerId);
    }

    private void authenticate(Fixture f, boolean permitted) {
        securityContextHelperStub(f);
        List<SimpleGrantedAuthority> authorities = permitted
                ? List.of(new SimpleGrantedAuthority(RESET_PERMISSION)) : List.of();
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                f.actorId, "not-a-secret", authorities);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        TenantContext.setUserId(f.actorId);
        TenantContext.setOrganizationId(f.organizationId);
        BranchContext.setBranchId(f.branchId);
    }

    private void authenticateThread(Fixture f) {
        securityContextHelperStub(f);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        f.actorId, "not-a-secret",
                        List.of(new SimpleGrantedAuthority(RESET_PERMISSION))));
        TenantContext.setUserId(f.actorId);
        TenantContext.setOrganizationId(f.organizationId);
        BranchContext.setBranchId(f.branchId);
    }

    private void securityContextHelperStub(Fixture f) {
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(f.actorId);
    }

    private void clearThreadContext() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
        BranchContext.clear();
    }

    private String attemptStatus(UUID attemptId) {
        return jdbc.queryForObject("SELECT status FROM assessment_attempts WHERE id = ?",
                String.class, attemptId);
    }

    private String leaseStatus(UUID leaseId) {
        return jdbc.queryForObject("SELECT status FROM assessment_device_leases WHERE id = ?",
                String.class, leaseId);
    }

    private String resultStatus(UUID resultId) {
        return jdbc.queryForObject("SELECT status FROM assessment_attempt_results WHERE id = ?",
                String.class, resultId);
    }

    private long activeLeaseCount(UUID computerId) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM assessment_device_leases
                WHERE computer_id = ? AND status <> 'RELEASED'
                """, Long.class, computerId);
    }

    private long resetEventCount(UUID attemptId) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM assessment_attempt_events
                WHERE attempt_id = ? AND event_type = 'ATTEMPT_RESET'
                """, Long.class, attemptId);
    }

    private Map<String, Object> answerState(UUID answerId) {
        return jdbc.queryForMap("""
                SELECT id, answer_json, sync_version, question_version_id
                FROM assessment_attempt_answers WHERE id = ?
                """, answerId);
    }

    private Map<String, Object> resultState(UUID resultId) {
        return jdbc.queryForMap("""
                SELECT id, status, total_awarded, total_maximum, approved_by, published_at
                FROM assessment_attempt_results WHERE id = ?
                """, resultId);
    }

    private List<UUID> eventIds(UUID attemptId) {
        return jdbc.queryForList("""
                SELECT id FROM assessment_attempt_events
                WHERE attempt_id = ? ORDER BY occurred_at, id
                """, UUID.class, attemptId);
    }

    private String paperJson(UUID questionVersionId, Integer maxAttempts) {
        String policy = maxAttempts == null ? "" : ",\"maxAttempts\":" + maxAttempts;
        return """
                {"durationMinutes":60%s,"sections":[{"title":"Persisted Section","questions":[
                {"number":1,"questionVersionId":"%s","type":"SINGLE_CHOICE","marks":1}
                ]}]}
                """.formatted(policy, questionVersionId).replaceAll("\\s+", "");
    }

    private void assertDatabaseIdentityForWrite() {
        Map<String, Object> identity = jdbc.queryForMap("""
                SELECT current_database() AS database_name, current_user AS role_name,
                       inet_server_addr()::text AS server_address,
                       (SELECT rolsuper FROM pg_roles WHERE rolname = current_user) AS is_superuser
                """);
        if (!identity.get("database_name").toString().matches("school_os_assessment_it_[0-9]{8}")
                || !TEST_ROLE.equals(identity.get("role_name"))
                || !identity.get("server_address").toString().startsWith("127.0.0.1")
                || Boolean.TRUE.equals(identity.get("is_superuser"))) {
            throw new IllegalStateException("Refusing fixture writes outside the verified isolated test database.");
        }
    }

    private void disableImmutableFixtureTriggers() {
        jdbc.execute("ALTER TABLE assessment_attempt_answers DISABLE TRIGGER trg_assessment_attempt_answer_submission_guard");
        jdbc.execute("ALTER TABLE assessment_attempt_events DISABLE TRIGGER trg_assessment_attempt_events_immutable");
        jdbc.execute("ALTER TABLE assessment_device_events DISABLE TRIGGER trg_assessment_device_events_immutable");
        jdbc.execute("ALTER TABLE assessment_paper_snapshots DISABLE TRIGGER trg_assessment_paper_snapshots_immutable");
        jdbc.execute("ALTER TABLE assessment_paper_snapshot_questions DISABLE TRIGGER trg_assessment_paper_snapshot_questions_immutable");
        jdbc.execute("ALTER TABLE assessment_candidate_papers DISABLE TRIGGER trg_assessment_candidate_papers_immutable");
    }

    private void enableImmutableFixtureTriggers() {
        jdbc.execute("ALTER TABLE assessment_attempt_answers ENABLE TRIGGER trg_assessment_attempt_answer_submission_guard");
        jdbc.execute("ALTER TABLE assessment_attempt_events ENABLE TRIGGER trg_assessment_attempt_events_immutable");
        jdbc.execute("ALTER TABLE assessment_device_events ENABLE TRIGGER trg_assessment_device_events_immutable");
        jdbc.execute("ALTER TABLE assessment_paper_snapshots ENABLE TRIGGER trg_assessment_paper_snapshots_immutable");
        jdbc.execute("ALTER TABLE assessment_paper_snapshot_questions ENABLE TRIGGER trg_assessment_paper_snapshot_questions_immutable");
        jdbc.execute("ALTER TABLE assessment_candidate_papers ENABLE TRIGGER trg_assessment_candidate_papers_immutable");
    }

    private void deleteFixtureRows() {
        Fixture f = fixture;
        jdbc.update("DELETE FROM audit_logs WHERE organization_id IN (?, ?)",
                f.organizationId, f.otherOrganizationId);
        jdbc.update("DELETE FROM assessment_attempt_result_marks WHERE result_id IN (SELECT id FROM assessment_attempt_results WHERE attempt_id IN (SELECT id FROM assessment_attempts WHERE organization_id = ?))",
                f.organizationId);
        jdbc.update("DELETE FROM assessment_attempt_answers WHERE attempt_id IN (SELECT id FROM assessment_attempts WHERE organization_id = ?)",
                f.organizationId);
        jdbc.update("DELETE FROM assessment_attempt_events WHERE attempt_id IN (SELECT id FROM assessment_attempts WHERE organization_id = ?)",
                f.organizationId);
        jdbc.update("DELETE FROM assessment_attempt_results WHERE organization_id = ?", f.organizationId);
        jdbc.update("DELETE FROM assessment_attempts WHERE organization_id = ?", f.organizationId);
        jdbc.update("DELETE FROM assessment_device_events WHERE organization_id = ?", f.organizationId);
        jdbc.update("DELETE FROM assessment_device_leases WHERE organization_id = ?", f.organizationId);
        jdbc.update("DELETE FROM assessment_candidate_papers WHERE candidate_id = ?", f.candidateId);
        jdbc.update("DELETE FROM assessment_candidates WHERE id = ?", f.candidateId);
        jdbc.update("DELETE FROM assessment_paper_snapshot_questions WHERE snapshot_id = ?", f.snapshotId);
        jdbc.update("DELETE FROM assessment_paper_snapshots WHERE id = ?", f.snapshotId);
        jdbc.update("DELETE FROM assessment_paper_pool_questions WHERE pool_id = ?", f.paperPoolId);
        jdbc.update("DELETE FROM assessment_paper_pools WHERE id = ?", f.paperPoolId);
        jdbc.update("DELETE FROM assessment_paper_sections WHERE id = ?", f.paperSectionId);
        jdbc.update("DELETE FROM assessment_paper_configs WHERE version_id = ?", f.versionId);
        jdbc.update("DELETE FROM assessment_sessions WHERE id = ?", f.sessionId);
        jdbc.update("DELETE FROM assessment_versions WHERE id = ?", f.versionId);
        jdbc.update("DELETE FROM assessments WHERE id = ?", f.assessmentId);
        jdbc.update("DELETE FROM question_bank_versions WHERE id = ?", f.questionVersionId);
        jdbc.update("DELETE FROM question_bank_questions WHERE id = ?", f.questionId);
        jdbc.update("DELETE FROM assessment_computers WHERE id = ?", f.computerId);
        jdbc.update("DELETE FROM venues WHERE id = ?", f.venueId);
        jdbc.update("DELETE FROM student_profiles WHERE id = ?", f.studentId);
        jdbc.update("DELETE FROM subjects WHERE id = ?", f.subjectId);
        jdbc.update("DELETE FROM terms WHERE id = ?", f.termId);
        jdbc.update("DELETE FROM academic_sessions WHERE id = ?", f.academicSessionId);
        jdbc.update("DELETE FROM users WHERE id = ?", f.actorId);
        jdbc.update("DELETE FROM branches WHERE id IN (?, ?, ?)",
                f.branchId, f.otherBranchId, f.foreignBranchId);
        jdbc.update("DELETE FROM organizations WHERE id IN (?, ?)",
                f.organizationId, f.otherOrganizationId);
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
    @EnableJpaRepositories(basePackageClasses = {
            AssessmentAttemptRepository.class, AuditLogRepository.class, UserRepository.class,
            BranchRepository.class, OrganizationRepository.class, AcademicSessionRepository.class,
            ClassSectionRepository.class, SubjectRepository.class, TermRepository.class, VenueRepository.class
    })
    @EnableMethodSecurity
    @Import({
            AssessmentAttemptService.class, AssessmentResultController.class,
            AssessmentAccessService.class, ScheduleAccessService.class, AuditService.class
    })
    static class TestApplication {
        @Bean("authorizationEvaluator")
        TestAuthorizationEvaluator authorizationEvaluator() {
            return new TestAuthorizationEvaluator();
        }
    }

    static class TestAuthorizationEvaluator {
        public boolean hasPermission(Authentication authentication, String permission) {
            boolean granted = authentication != null && authentication.isAuthenticated()
                    && authentication.getAuthorities().stream()
                    .anyMatch(authority -> permission.equals(authority.getAuthority()));
            return granted;
        }
    }

    private static final class Fixture {
        private final String runId = UUID.randomUUID().toString().replace("-", "");
        private final String code = runId.substring(0, 8).toUpperCase();
        private final UUID organizationId = UUID.randomUUID();
        private final UUID otherOrganizationId = UUID.randomUUID();
        private final UUID branchId = UUID.randomUUID();
        private final UUID otherBranchId = UUID.randomUUID();
        private final UUID foreignBranchId = UUID.randomUUID();
        private final UUID actorId = UUID.randomUUID();
        private final UUID academicSessionId = UUID.randomUUID();
        private final UUID termId = UUID.randomUUID();
        private final UUID subjectId = UUID.randomUUID();
        private final UUID studentId = UUID.randomUUID();
        private final UUID venueId = UUID.randomUUID();
        private final UUID assessmentId = UUID.randomUUID();
        private final UUID versionId = UUID.randomUUID();
        private final UUID questionId = UUID.randomUUID();
        private final UUID questionVersionId = UUID.randomUUID();
        private final UUID paperSectionId = UUID.randomUUID();
        private final UUID paperPoolId = UUID.randomUUID();
        private final UUID paperPoolQuestionId = UUID.randomUUID();
        private final UUID snapshotId = UUID.randomUUID();
        private final UUID snapshotQuestionId = UUID.randomUUID();
        private final UUID sessionId = UUID.randomUUID();
        private final UUID candidateId = UUID.randomUUID();
        private final UUID candidatePaperId = UUID.randomUUID();
        private final UUID computerId = UUID.randomUUID();
        private final UUID initialLeaseId = UUID.randomUUID();
        private final UUID targetAttemptId = UUID.randomUUID();
        private final UUID targetResultId = UUID.randomUUID();
        private final UUID answerId = UUID.randomUUID();
        private final List<UUID> attemptIds = new ArrayList<>();
        private final List<UUID> resultIds = new ArrayList<>();
        private final List<UUID> leaseIds = new ArrayList<>();

        private static Fixture create() {
            return new Fixture();
        }
    }
}
