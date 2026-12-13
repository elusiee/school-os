package com.empuci.school_mgt_system.modules.careers.candidate.controller;

import com.empuci.school_mgt_system.modules.careers.candidate.dto.request.*;
import com.empuci.school_mgt_system.modules.careers.candidate.dto.response.CareerCandidateAuthResponse;
import com.empuci.school_mgt_system.modules.careers.candidate.dto.response.CareerCandidateMessageResponse;
import com.empuci.school_mgt_system.modules.careers.candidate.dto.response.CareerCandidateProfileResponse;
import com.empuci.school_mgt_system.modules.careers.candidate.security.CareerCandidatePrincipal;
import com.empuci.school_mgt_system.modules.careers.candidate.service.CareerCandidateAuthService;
import com.empuci.school_mgt_system.security.ratelimit.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/careers")
@RequiredArgsConstructor
public class CareerCandidateAuthController {

    private final CareerCandidateAuthService authService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/auth/register")
    public ResponseEntity<CareerCandidateMessageResponse> register(
            @Valid @RequestBody CareerCandidateRegisterRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request, clientIp(httpRequest)));
    }

    @PostMapping("/auth/verify-email")
    public ResponseEntity<CareerCandidateMessageResponse> verifyEmail(
            @Valid @RequestBody CareerCandidateVerifyEmailRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(authService.verifyEmail(request, clientIp(httpRequest)));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<CareerCandidateAuthResponse> login(
            @Valid @RequestBody CareerCandidateLoginRequest request,
            @RequestHeader(value = "User-Agent", required = false) String userAgent,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(authService.login(request, userAgent, clientIp(httpRequest)));
    }

    @PostMapping("/auth/refresh")
    public ResponseEntity<CareerCandidateAuthResponse> refresh(
            @Valid @RequestBody CareerCandidateRefreshRequest request,
            @RequestHeader(value = "User-Agent", required = false) String userAgent,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(authService.refresh(request, userAgent, clientIp(httpRequest)));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) CareerCandidateRefreshRequest request) {
        authService.logout(request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/auth/forgot-password")
    public ResponseEntity<CareerCandidateMessageResponse> forgotPassword(
            @Valid @RequestBody CareerCandidateForgotPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(authService.forgotPassword(request, clientIp(httpRequest)));
    }

    @PostMapping("/auth/reset-password")
    public ResponseEntity<CareerCandidateMessageResponse> resetPassword(
            @Valid @RequestBody CareerCandidateResetPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(authService.resetPassword(request, clientIp(httpRequest)));
    }

    @GetMapping("/me")
    public ResponseEntity<CareerCandidateProfileResponse> me(@AuthenticationPrincipal CareerCandidatePrincipal principal) {
        return ResponseEntity.ok(authService.me(principal.candidateId()));
    }

    @PutMapping("/me")
    public ResponseEntity<CareerCandidateProfileResponse> updateMe(
            @AuthenticationPrincipal CareerCandidatePrincipal principal,
            @Valid @RequestBody CareerCandidateProfileUpdateRequest request
    ) {
        return ResponseEntity.ok(authService.updateProfile(principal.candidateId(), request));
    }

    private String clientIp(HttpServletRequest req) {
        return clientIpResolver.resolve(req);
    }
}
