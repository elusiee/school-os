package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentDeviceEnrollmentRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCredentialRedeemRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentComputerResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateAccessResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentComputer;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceLease;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentDeviceService;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.TenantInterceptor;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerMapping;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssessmentDeviceClientControllerTest {

    private final AssessmentDeviceService deviceService = mock(AssessmentDeviceService.class);
    private final AssessmentDeviceClientController controller =
            new AssessmentDeviceClientController(deviceService);

    @AfterEach
    void clearTenantContext() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void anonymousEnrollmentResolvesTenantAndReturnsOnlyAnHttpOnlySecureCookie() throws Exception {
        UUID organizationId = UUID.randomUUID();
        UUID computerId = UUID.randomUUID();
        Organization organization = new Organization();
        organization.setId(organizationId);
        OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
        when(organizationRepository.findBySlug("school")).thenReturn(Optional.of(organization));
        TenantInterceptor tenantInterceptor = new TenantInterceptor(organizationRepository);
        AssessmentComputerResponse computer = new AssessmentComputerResponse(
                computerId, UUID.randomUUID(), "Exam hall", "LAB-01", "Computer 1", "A-01",
                null, "UNKNOWN", false, null);
        when(deviceService.enroll(organizationId, "short-lived-code"))
                .thenReturn(new AssessmentDeviceService.EnrollmentResult(
                        computerId, "device-secret", computer));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/school/api/v1/public/assessment-device-client/enroll");
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("schoolSlug", "school"));
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        SecurityContextHolder.clearContext();
        assertThat(tenantInterceptor.preHandle(request, servletResponse, new Object())).isTrue();
        assertThat(TenantContext.getOrganizationId()).isEqualTo(organizationId);

        var response = controller.enroll(new AssessmentDeviceEnrollmentRequest("short-lived-code"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(computer);
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        assertThat(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE))
                .contains("schoolos_exam_device=", "HttpOnly", "Secure", "SameSite=None",
                        "Path=/school/api/v1/public")
                .doesNotContain("Domain=");
        assertThat(response.getBody().toString()).doesNotContain("device-secret");
        verify(deviceService).enroll(organizationId, "short-lived-code");
        tenantInterceptor.afterCompletion(request, servletResponse, new Object(), null);
    }

    @Test
    void candidateRedemptionUsesTheCommonPublicCookiePath() {
        AssessmentCandidateAccessResponse access = new AssessmentCandidateAccessResponse(
                UUID.randomUUID(), UUID.randomUUID(), OffsetDateTime.now().plusMinutes(30), true);
        when(deviceService.redeemCandidateCode("device-secret", "candidate-code", true))
                .thenReturn(AssessmentDeviceService.OptionalCandidateAccess.valid("candidate-secret", access));
        MockHttpServletRequest request = request("/school/api/v1/public/assessment-device-client/redeem");

        var response = controller.redeem("device-secret",
                new AssessmentCredentialRedeemRequest("candidate-code", true), request);

        assertThat(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE))
                .contains("schoolos_exam_candidate=candidate-secret", "HttpOnly", "Secure", "SameSite=None",
                        "Path=/school/api/v1/public")
                .doesNotContain("Domain=");
        assertThat(response.getBody().practiceMode()).isTrue();
    }

    @Test
    void rescopesOnlyValidatedCredentialsAndExpiresTheOldPathCookies() {
        String deviceToken = "device-secret";
        String candidateToken = "candidate-secret";
        var computer = new AssessmentComputer();
        computer.setEnrolledAt(OffsetDateTime.now().minusDays(1));
        AssessmentDeviceLease lease = new AssessmentDeviceLease();
        lease.setComputer(computer);
        lease.setCandidateTokenExpiresAt(OffsetDateTime.now().plusMinutes(20));
        when(deviceService.requireCandidateAccess(candidateToken, deviceToken)).thenReturn(lease);
        MockHttpServletRequest request = request("/school/api/v1/public/assessment-device-client/rescope");

        var response = controller.rescopeCredentials(deviceToken, candidateToken, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        List<String> cookies = response.getHeaders().get(HttpHeaders.SET_COOKIE);
        assertThat(cookies).hasSize(4);
        assertThat(cookies.get(0)).contains(
                "schoolos_exam_device=device-secret", "Path=/school/api/v1/public", "HttpOnly", "Secure", "SameSite=None");
        long deviceMaxAge = cookieMaxAgeSeconds(cookies.get(0));
        assertThat(deviceMaxAge).isBetween(363L * 24 * 60 * 60, 364L * 24 * 60 * 60);
        assertThat(cookies.get(1)).contains(
                "schoolos_exam_candidate=candidate-secret", "Path=/school/api/v1/public", "HttpOnly", "Secure", "SameSite=None");
        assertThat(cookies.get(2)).contains(
                "schoolos_exam_device=", "Path=/school/api/v1/public/assessment-device-client", "Max-Age=0");
        assertThat(cookies.get(3)).contains(
                "schoolos_exam_candidate=", "Path=/school/api/v1/public/assessment-device-client", "Max-Age=0");
        cookies.forEach(cookie -> assertThat(cookie).doesNotContain("Domain="));
        verify(deviceService).requireCandidateAccess(candidateToken, deviceToken);
    }

    private MockHttpServletRequest request(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(uri);
        return request;
    }

    private long cookieMaxAgeSeconds(String cookie) {
        String maxAge = cookie.substring(cookie.indexOf("Max-Age=") + "Max-Age=".length());
        return Long.parseLong(maxAge.substring(0, maxAge.indexOf(';')));
    }
}
