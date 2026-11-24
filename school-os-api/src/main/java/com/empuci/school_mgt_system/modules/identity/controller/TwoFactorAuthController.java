package com.empuci.school_mgt_system.modules.identity.controller;

import com.empuci.school_mgt_system.common.twofactor.TwoFactorWebUtils;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorCodeRequest;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorDisableRequest;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorRecoveryCodesResponse;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorSetupResponse;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorStatusResponse;
import com.empuci.school_mgt_system.modules.identity.service.TwoFactorAuthService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

/**
 * Self-service TOTP endpoints for school users.
 *
 * <p>The school prefix ({@code /{schoolSlug}/api/v1}) is added by WebConfig,
 * so the effective paths are {@code /{schoolSlug}/api/v1/auth/2fa/...}.
 */
@RestController
@RequestMapping("/auth/2fa")
@RequiredArgsConstructor
public class TwoFactorAuthController {

    private final TwoFactorAuthService twoFactorAuthService;
    private final SecurityContextHelper securityContext;

    @GetMapping("/status")
    public ResponseEntity<TwoFactorStatusResponse> status() {
        return ResponseEntity.ok(twoFactorAuthService.status(userId(), organizationId()));
    }

    @PostMapping("/setup")
    public ResponseEntity<TwoFactorSetupResponse> setup() {
        String email = securityContext.getAuthenticatedEmail();
        return ResponseEntity.ok(
                twoFactorAuthService.setup(userId(), organizationId(), email));
    }

    @PostMapping("/confirm")
    public ResponseEntity<TwoFactorRecoveryCodesResponse> confirm(
            @Valid @RequestBody TwoFactorCodeRequest request,
            HttpServletRequest httpServletRequest) {
        return ResponseEntity.ok(twoFactorAuthService.confirmEnrollment(
                userId(),
                organizationId(),
                request.code(),
                TwoFactorWebUtils.clientIp(httpServletRequest)));
    }

    @PostMapping("/disable")
    public ResponseEntity<Void> disable(
            @Valid @RequestBody TwoFactorDisableRequest request,
            HttpServletRequest httpServletRequest) {
        twoFactorAuthService.disable(
                userId(),
                organizationId(),
                request.password(),
                request.code(),
                TwoFactorWebUtils.clientIp(httpServletRequest));
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @PostMapping("/recovery-codes")
    public ResponseEntity<TwoFactorRecoveryCodesResponse> regenerateRecoveryCodes(
            @Valid @RequestBody TwoFactorCodeRequest request,
            HttpServletRequest httpServletRequest) {
        return ResponseEntity.ok(twoFactorAuthService.regenerateRecoveryCodes(
                userId(),
                organizationId(),
                request.code(),
                TwoFactorWebUtils.clientIp(httpServletRequest)));
    }

    private UUID userId() {
        UUID userId = securityContext.getAuthenticatedUserId();
        if (userId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        return userId;
    }

    private UUID organizationId() {
        UUID organizationId = securityContext.getAuthenticatedOrganizationId();
        if (organizationId == null) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Authentication is required.");
        }
        return organizationId;
    }
}
