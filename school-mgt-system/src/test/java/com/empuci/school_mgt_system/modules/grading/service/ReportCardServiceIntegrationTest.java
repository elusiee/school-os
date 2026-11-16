package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.modules.academic.repository.TermRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Regression test against the local dev database for the report-card HTTP 500s
 * found by the November 2026 OWASP ZAP scan.
 *
 * <p>These assertions are skipped when the seeded fixtures are not present, so
 * the suite still works in a clean environment.</p>
 */
@SpringBootTest(properties = {
        "app.datasource.school.hikari.maximum-pool-size=5",
        "app.datasource.school.hikari.minimum-idle=1",
        "app.datasource.admin.hikari.maximum-pool-size=2",
        "app.datasource.admin.hikari.minimum-idle=1",
        "server.tomcat.threads.max=100",
        "server.tomcat.processor-cache=100"
})
@ActiveProfiles("dev")
class ReportCardServiceIntegrationTest {

    private static final UUID GREENFIELD_ORG =
            UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID GREENFIELD_BRANCH_1 =
            UUID.fromString("20000000-0000-4000-8000-000000000001");
    private static final UUID GREENFIELD_BRANCH_2 =
            UUID.fromString("20000000-0000-4000-8000-000000000002");
    private static final UUID SCANNED_TERM =
            UUID.fromString("60000000-0000-4000-8000-000000000002");
    private static final UUID BRANCH_1_STUDENT =
            UUID.fromString("b0000000-0000-4000-8000-000000000002");
    private static final UUID RIVERSIDE_STUDENT =
            UUID.fromString("b0000000-0000-4000-8000-000000000101");

    @MockitoBean(name = "schoolFlyway")
    private Flyway schoolFlyway;

    @MockitoBean(name = "adminFlyway")
    private Flyway adminFlyway;

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @Autowired private ReportCardService reportCardService;
    @Autowired private StudentProfileRepository studentRepository;
    @Autowired private TermRepository termRepository;
    @Autowired private TermResultRepository termResultRepository;

    @BeforeEach
    void useGreenfieldTenant() {
        TenantContext.setOrganizationId(GREENFIELD_ORG);
        BranchContext.setBranchId(null);
    }

    @AfterEach
    void clearRequestContexts() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "b0000000-0000-4000-8000-000000000005",
            "b0000000-0000-4000-8000-000000000006",
            "b0000000-0000-4000-8000-000000000007",
            "cadf195f-ed2c-4b10-a483-97502dce690f"
    })
    void scannedStudentsWithoutCompiledResultsReturnNotFoundInsteadOf500(String studentId) {
        UUID id = UUID.fromString(studentId);
        requireFixture(id, SCANNED_TERM);

        ResponseStatusException studentEndpoint = assertThrows(ResponseStatusException.class,
                () -> reportCardService.loadReportCard(id, SCANNED_TERM));
        assertEquals(HttpStatus.NOT_FOUND, studentEndpoint.getStatusCode());

        ResponseStatusException staffEndpoint = assertThrows(ResponseStatusException.class,
                () -> reportCardService.loadStaffReportCard(id, SCANNED_TERM));
        assertEquals(HttpStatus.NOT_FOUND, staffEndpoint.getStatusCode());
    }

    @Test
    void studentFromAnotherTenantIsNotFound() {
        TenantContext.setOrganizationId(GREENFIELD_ORG);
        BranchContext.setBranchId(null);
        assumeTrue(studentRepository.findById(RIVERSIDE_STUDENT).isPresent(),
                "Riverside fixture is not present");

        assertTrue(studentRepository.findByIdInActiveBranch(RIVERSIDE_STUDENT).isEmpty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> reportCardService.loadReportCard(RIVERSIDE_STUDENT, SCANNED_TERM));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void studentFromAnotherBranchIsNotFound() {
        TenantContext.setOrganizationId(GREENFIELD_ORG);
        BranchContext.setBranchId(GREENFIELD_BRANCH_2);
        assumeTrue(studentRepository.findById(BRANCH_1_STUDENT).isPresent(),
                "Branch fixture is not present");

        assertTrue(studentRepository.findByIdInActiveBranch(BRANCH_1_STUDENT).isEmpty());

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> reportCardService.loadReportCard(BRANCH_1_STUDENT, SCANNED_TERM));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    private void requireFixture(UUID studentId, UUID termId) {
        assumeTrue(studentRepository.findByIdInActiveBranch(studentId).isPresent(),
                "Student fixture " + studentId + " is not present");
        assumeTrue(termRepository.findByIdAndOrganizationId(termId, GREENFIELD_ORG).isPresent(),
                "Term fixture " + termId + " is not present");
        assumeTrue(termResultRepository.findByStudentProfileIdAndTermId(studentId, termId).isEmpty(),
                "Report card fixture changed for student " + studentId);
    }
}
