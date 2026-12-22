package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentDeviceEnrollmentRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentComputerResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentDeviceService;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.OffsetDateTime;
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
    }

    @Test
    void enrollmentReturnsOnlyAnHttpOnlySecureCookieAndDoesNotCacheTheCredential() {
        UUID organizationId = UUID.randomUUID();
        UUID computerId = UUID.randomUUID();
        TenantContext.setOrganizationId(organizationId);
        AssessmentComputerResponse computer = new AssessmentComputerResponse(
                computerId, UUID.randomUUID(), "Exam hall", "LAB-01", "Computer 1", "A-01",
                null, "UNKNOWN", false, null);
        when(deviceService.enroll(organizationId, "short-lived-code"))
                .thenReturn(new AssessmentDeviceService.EnrollmentResult(
                        computerId, "device-secret", computer));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/school/api/v1/public/assessment-device-client/enroll");
        var response = controller.enroll(new AssessmentDeviceEnrollmentRequest("short-lived-code"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(computer);
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        assertThat(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE))
                .contains("schoolos_exam_device=", "HttpOnly", "Secure", "SameSite=None",
                        "Path=/school/api/v1/public/assessment-device-client");
        assertThat(response.getBody().toString()).doesNotContain("device-secret");
        verify(deviceService).enroll(organizationId, "short-lived-code");
    }
}
