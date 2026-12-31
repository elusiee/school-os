package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentCredentialRedeemRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentDeviceEnrollmentRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentDeviceCleanupConfirmRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateAccessResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentComputerResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentDeviceHeartbeatResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentDeviceService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.OffsetDateTime;

@RestController
@RequestMapping("/public/assessment-device-client")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.CBT_ASSESSMENTS, displayName = "CBT and assessment devices")
public class AssessmentDeviceClientController {

    private static final Duration DEVICE_COOKIE_LIFETIME = Duration.ofDays(365);
    private final AssessmentDeviceService deviceService;

    @PostMapping("/enroll")
    @PreAuthorize("permitAll()")
    public ResponseEntity<AssessmentComputerResponse> enroll(
            @Valid @RequestBody AssessmentDeviceEnrollmentRequest request,
            HttpServletRequest servletRequest) {
        var enrollment = deviceService.enroll(TenantContext.getOrganizationId(), request.oneTimeCode());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie(
                        AssessmentDeviceService.DEVICE_COOKIE, enrollment.deviceToken(),
                        DEVICE_COOKIE_LIFETIME, servletRequest).toString())
                .body(enrollment.computer());
    }

    @PostMapping("/heartbeat")
    @PreAuthorize("permitAll()")
    public ResponseEntity<AssessmentDeviceHeartbeatResponse> heartbeat(
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(deviceService.heartbeat(deviceToken));
    }

    @PostMapping("/rescope")
    @PreAuthorize("permitAll()")
    public ResponseEntity<Void> rescopeCredentials(
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken,
            @CookieValue(name = AssessmentDeviceService.CANDIDATE_COOKIE, required = false) String candidateToken,
            HttpServletRequest servletRequest) {
        var lease = deviceService.requireCandidateAccess(candidateToken, deviceToken);
        OffsetDateTime now = OffsetDateTime.now();
        Duration deviceLifetime = Duration.between(
                now, lease.getComputer().getEnrolledAt().plus(DEVICE_COOKIE_LIFETIME));
        Duration candidateLifetime = Duration.between(now, lease.getCandidateTokenExpiresAt());
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE,
                        cookie(AssessmentDeviceService.DEVICE_COOKIE, deviceToken,
                                deviceLifetime, servletRequest).toString(),
                        cookie(AssessmentDeviceService.CANDIDATE_COOKIE, candidateToken,
                                candidateLifetime, servletRequest).toString(),
                        legacyCookie(AssessmentDeviceService.DEVICE_COOKIE, servletRequest).toString(),
                        legacyCookie(AssessmentDeviceService.CANDIDATE_COOKIE, servletRequest).toString())
                .build();
    }

    @PostMapping("/redeem")
    @PreAuthorize("permitAll()")
    public ResponseEntity<AssessmentCandidateAccessResponse> redeem(
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken,
            @Valid @RequestBody AssessmentCredentialRedeemRequest request,
            HttpServletRequest servletRequest) {
        var redemption = deviceService.redeemCandidateCode(
                deviceToken, request.code(), request.practiceMode());
        if (!redemption.valid()) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Candidate access code is invalid or expired.");
        }
        Duration lifetime = Duration.between(OffsetDateTime.now(), redemption.response().expiresAt());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie(
                        AssessmentDeviceService.CANDIDATE_COOKIE,
                        redemption.token(), lifetime, servletRequest).toString())
                .body(redemption.response());
    }

    @PostMapping("/release-preparation")
    @PreAuthorize("permitAll()")
    public ResponseEntity<com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentDeviceCleanupPrepareResponse> prepareRelease(
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken,
            @CookieValue(name = AssessmentDeviceService.CANDIDATE_COOKIE, required = false) String candidateToken,
            HttpServletRequest servletRequest) {
        var response = deviceService.prepareSecureRelease(deviceToken, candidateToken);
        ResponseCookie clearCandidate = cookie(
                AssessmentDeviceService.CANDIDATE_COOKIE, "", Duration.ZERO, servletRequest);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, clearCandidate.toString())
                .body(response);
    }

    @PostMapping("/release-confirmation")
    @PreAuthorize("permitAll()")
    public ResponseEntity<AssessmentDeviceHeartbeatResponse> release(
            @CookieValue(name = AssessmentDeviceService.DEVICE_COOKIE, required = false) String deviceToken,
            @CookieValue(name = AssessmentDeviceService.CANDIDATE_COOKIE, required = false) String candidateToken,
            @Valid @RequestBody AssessmentDeviceCleanupConfirmRequest request,
            HttpServletRequest servletRequest) {
        var response = deviceService.confirmSecureRelease(
                deviceToken, candidateToken, request.cleanupNonce(), request.attemptId());
        ResponseCookie clearCandidate = cookie(
                AssessmentDeviceService.CANDIDATE_COOKIE, "", Duration.ZERO, servletRequest);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, clearCandidate.toString())
                .body(response);
    }

    private ResponseCookie cookie(
            String name, String value, Duration maxAge, HttpServletRequest request) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("None")
                .path(publicApiPath(request))
                .maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge)
                .build();
    }

    private ResponseCookie legacyCookie(String name, HttpServletRequest request) {
        return ResponseCookie.from(name, "")
                .httpOnly(true)
                .secure(true)
                .sameSite("None")
                .path(deviceClientPath(request))
                .maxAge(Duration.ZERO)
                .build();
    }

    private String publicApiPath(HttpServletRequest request) {
        String path = request.getRequestURI();
        String endpoint = "/public/assessment-device-client";
        int index = path == null ? -1 : path.indexOf(endpoint);
        return index < 0 ? "/" : path.substring(0, index) + "/public";
    }

    private String deviceClientPath(HttpServletRequest request) {
        String path = request.getRequestURI();
        String endpoint = "/public/assessment-device-client";
        int index = path == null ? -1 : path.indexOf(endpoint);
        return index < 0 ? "/" : path.substring(0, index) + endpoint;
    }

}
