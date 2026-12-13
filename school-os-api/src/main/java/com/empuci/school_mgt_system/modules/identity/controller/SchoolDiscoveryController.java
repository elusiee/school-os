package com.empuci.school_mgt_system.modules.identity.controller;

import com.empuci.school_mgt_system.common.exception.RecaptchaVerificationException;
import com.empuci.school_mgt_system.modules.admin.service.discovery.SchoolDiscoveryService;
import com.empuci.school_mgt_system.modules.identity.dto.discovery.DiscoveryDtos.*;
import com.empuci.school_mgt_system.security.RecaptchaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Email-first school discovery. These endpoints never authenticate a user and
 * never accept an Authorization bearer token; they only establish which schools
 * an email owner may then authenticate against using the existing school login.
 */
@RestController
@RequiredArgsConstructor
public class SchoolDiscoveryController {

    private final SchoolDiscoveryService discoveryService;
    private final RecaptchaService recaptchaService;

    @PostMapping("/api/${api.version:v1}/auth/school-discovery/start")
    public ResponseEntity<StartResponse> start(@Valid @RequestBody StartRequest request,
                                               HttpServletRequest httpServletRequest) {
        boolean human = recaptchaService.verify(request.recaptchaToken(), "school-discovery",
                clientIp(httpServletRequest));
        if (!human) {
            throw new RecaptchaVerificationException("reCAPTCHA verification failed. Please try again.");
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(discoveryService.start(request.email(), clientIp(httpServletRequest)));
    }

    @PostMapping("/api/${api.version:v1}/auth/school-discovery/verify")
    public ResponseEntity<VerifyResponse> verify(@Valid @RequestBody VerifyRequest request,
                                                 HttpServletRequest httpServletRequest) {
        return ResponseEntity.ok(discoveryService.verify(
                request.email(), request.code(), clientIp(httpServletRequest)));
    }

    @PostMapping("/api/${api.version:v1}/auth/school-discovery/schools")
    public ResponseEntity<SchoolsResponse> schools(
            @RequestHeader(value = "X-Discovery-Token", required = false) String discoveryToken,
            @Valid @RequestBody SchoolsRequest request,
            HttpServletRequest httpServletRequest) {
        return ResponseEntity.ok(discoveryService.schools(
                discoveryToken, request.email(), clientIp(httpServletRequest)));
    }

    @PostMapping("/api/${api.version:v1}/auth/school-discovery/select")
    public ResponseEntity<SelectResponse> select(@Valid @RequestBody SelectRequest request,
                                                 HttpServletRequest httpServletRequest) {
        return ResponseEntity.ok(discoveryService.select(
                request.selectionToken(), request.email(), request.schoolId(), clientIp(httpServletRequest)));
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) return forwarded.split(",")[0].trim();
        return request.getRemoteAddr();
    }
}
