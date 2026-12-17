package com.empuci.school_mgt_system.modules.grading.controller;

import com.empuci.school_mgt_system.common.exception.GlobalExceptionHandler;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardResponse;
import com.empuci.school_mgt_system.modules.grading.entity.TermResultStatus;
import com.empuci.school_mgt_system.modules.grading.service.ReportCardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP-level tests for both report-card read endpoints.
 *
 * <p>Standalone MVC keeps the test focused on the controller/exception mapping
 * without starting the full application context.</p>
 */
@ExtendWith(MockitoExtension.class)
class ReportCardControllerTest {

    private static final UUID STUDENT_ID = UUID.fromString("b0000000-0000-4000-8000-000000000002");
    private static final UUID TERM_ID = UUID.fromString("60000000-0000-4000-8000-000000000002");
    private static final UUID RESULT_ID = UUID.fromString("c0000000-0000-4000-8000-000000000001");

    @Mock private ReportCardService reportCardService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new ReportCardController(reportCardService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private ReportCardResponse sampleReportCard() {
        return new ReportCardResponse(
                RESULT_ID,
                new ReportCardResponse.TermSummary(TERM_ID, "First Term"),
                new ReportCardResponse.ClassSectionSummary(UUID.randomUUID(), "JSS 1", "JSS 1A"),
                new ReportCardResponse.AcademicSessionSummary(UUID.randomUUID(), "2026/2027"),
                new ReportCardResponse.StudentSummary(STUDENT_ID, "Chioma", "Okoro", "GFA/2026/002", "FEMALE", "2012-01-01"),
                new ReportCardResponse.OrganizationSummary(UUID.randomUUID(), "Greenfield Academy"),
                "Chioma Okoro",
                "GFA/2026/002",
                new BigDecimal("90.00"),
                new BigDecimal("90.00"),
                null,
                null,
                1,
                TermResultStatus.FINALIZED,
                List.of(),
                Map.of(),
                Map.of(),
                null,
                null,
                null,
                0, 0, 0, 0,
                BigDecimal.ZERO,
                Instant.now()
        );
    }

    @Test
    void staffEndpointReturnsOkForAValidReportCard() throws Exception {
        when(reportCardService.loadStaffReportCard(STUDENT_ID, TERM_ID)).thenReturn(sampleReportCard());

        mockMvc.perform(get("/report-card/results/staff/student/{studentId}/term/{termId}",
                        STUDENT_ID, TERM_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(RESULT_ID.toString()))
                .andExpect(jsonPath("$.studentName").value("Chioma Okoro"));
    }

    @Test
    void studentEndpointReturnsOkForAValidReportCard() throws Exception {
        when(reportCardService.loadReportCard(STUDENT_ID, TERM_ID)).thenReturn(sampleReportCard());

        mockMvc.perform(get("/report-card/results/student/{studentId}/term/{termId}",
                        STUDENT_ID, TERM_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(RESULT_ID.toString()))
                .andExpect(jsonPath("$.studentName").value("Chioma Okoro"));
    }

    @Test
    void staffEndpointReturnsNotFoundWhenTheReportCardIsNotCompiled() throws Exception {
        when(reportCardService.loadStaffReportCard(STUDENT_ID, TERM_ID))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Report card results have not been compiled for this student and term yet."));

        mockMvc.perform(get("/report-card/results/staff/student/{studentId}/term/{termId}",
                        STUDENT_ID, TERM_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(
                        "Report card results have not been compiled for this student and term yet."))
                .andExpect(content().string(not(containsString("Exception"))));
    }

    @Test
    void studentEndpointReturnsNotFoundWhenTheReportCardIsNotCompiled() throws Exception {
        when(reportCardService.loadReportCard(STUDENT_ID, TERM_ID))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Report card results have not been compiled for this student and term yet."));

        mockMvc.perform(get("/report-card/results/student/{studentId}/term/{termId}",
                        STUDENT_ID, TERM_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(
                        "Report card results have not been compiled for this student and term yet."));
    }

    @Test
    void unexpectedFailuresReturnGeneric500WithoutInternalDetails() throws Exception {
        when(reportCardService.loadStaffReportCard(STUDENT_ID, TERM_ID))
                .thenThrow(new RuntimeException(
                        "SQL select password_hash from users; at com.empuci.SecretService"));

        mockMvc.perform(get("/report-card/results/staff/student/{studentId}/term/{termId}",
                        STUDENT_ID, TERM_ID))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(
                        "An unexpected error occurred processing your transaction."))
                .andExpect(content().string(not(containsString("password_hash"))))
                .andExpect(content().string(not(containsString("SecretService"))))
                .andExpect(content().string(not(containsString("SQL"))));
    }

    @Test
    void malformedStudentIdReturnsBadRequestInsteadOfServerError() throws Exception {
        mockMvc.perform(get("/report-card/results/staff/student/not-a-uuid/term/{termId}", TERM_ID))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "The request is missing something or is not in the right format."));
    }

    @Test
    void bothEndpointsKeepTheirPermissionRequirements() throws Exception {
        PreAuthorize studentEndpoint = ReportCardController.class
                .getMethod("getStudentReportCard", UUID.class, UUID.class)
                .getAnnotation(PreAuthorize.class);
        assertNotNull(studentEndpoint);
        assertEquals(
                "@authorizationEvaluator.hasResourcePermission(authentication, 'RESULT_VIEW', "
                        + "T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId) "
                        + "|| @authorizationEvaluator.canAccessStudentData(#studentId)",
                studentEndpoint.value());

        PreAuthorize staffEndpoint = ReportCardController.class
                .getMethod("getStaffReportCard", UUID.class, UUID.class)
                .getAnnotation(PreAuthorize.class);
        assertNotNull(staffEndpoint);
        assertEquals(
                "@authorizationEvaluator.hasResourcePermission(authentication, 'RESULT_VIEW', "
                        + "T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId)",
                staffEndpoint.value());

        PreAuthorize accessEndpoint = ReportCardController.class
                .getMethod("getStudentReportCardAccess", UUID.class, UUID.class)
                .getAnnotation(PreAuthorize.class);
        assertNotNull(accessEndpoint);
        assertEquals(
                "@authorizationEvaluator.hasResourcePermission(authentication, 'RESULT_VIEW', "
                        + "T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId) "
                        + "|| @authorizationEvaluator.canAccessStudentData(#studentId)",
                accessEndpoint.value());

        PreAuthorize renderEndpoint = com.empuci.school_mgt_system.modules.reportcarddesigner.controller
                .ReportCardRenderController.class
                .getMethod("render", UUID.class, UUID.class)
                .getAnnotation(PreAuthorize.class);
        assertNotNull(renderEndpoint);
        assertEquals(
                "@authorizationEvaluator.hasResourcePermission(authentication, 'RESULT_VIEW', "
                        + "T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId) "
                        + "|| @authorizationEvaluator.canAccessStudentData(#studentId)",
                renderEndpoint.value());

        PreAuthorize signatoryAssetEndpoint = ReportCardSignatoryController.class
                .getMethod("signatoryAsset", UUID.class, UUID.class, UUID.class)
                .getAnnotation(PreAuthorize.class);
        assertNotNull(signatoryAssetEndpoint);
        assertEquals(
                "@authorizationEvaluator.hasResourcePermission(authentication, 'RESULT_VIEW', "
                        + "T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId) "
                        + "|| @authorizationEvaluator.canAccessStudentData(#studentId)",
                signatoryAssetEndpoint.value());

        java.lang.reflect.Method statusMethod = ReportCardController.class.getMethod(
                "updateResultStatus", UUID.class,
                com.empuci.school_mgt_system.modules.grading.dto.request.ResultStatusUpdateRequest.class);
        PreAuthorize statusAuth = statusMethod.getAnnotation(PreAuthorize.class);
        assertNotNull(statusAuth);
        assertEquals(
                "@authorizationEvaluator.hasPermission(authentication, 'RESULT_PUBLISH') "
                        + "|| @authorizationEvaluator.hasPermission(authentication, 'RESULT_UPDATE')",
                statusAuth.value());
        org.junit.jupiter.api.Assertions.assertNull(
                statusMethod.getAnnotation(com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement.class));
    }
}
