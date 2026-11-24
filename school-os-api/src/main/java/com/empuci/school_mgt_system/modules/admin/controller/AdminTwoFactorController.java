package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.common.twofactor.TwoFactorWebUtils;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorCodeRequest;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorDisableRequest;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorRecoveryCodesResponse;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorSetupResponse;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorStatusResponse;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.AdminTwoFactorAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Self-service TOTP endpoints for platform administrators. WebConfig adds the
 * {@code /api/v1/admin} prefix, so the effective paths are
 * {@code /api/v1/admin/auth/2fa/...}.
 */
@RestController
@RequestMapping("/auth/2fa")
@RequiredArgsConstructor
public class AdminTwoFactorController {

    private final AdminTwoFactorAuthService adminTwoFactorAuthService;

    @GetMapping("/status")
    public ResponseEntity<TwoFactorStatusResponse> status(
            @AuthenticationPrincipal AdminAuthenticatedUser me) {
        return ResponseEntity.ok(adminTwoFactorAuthService.status(me.adminId()));
    }

    @PostMapping("/setup")
    public ResponseEntity<TwoFactorSetupResponse> setup(
            @AuthenticationPrincipal AdminAuthenticatedUser me) {
        return ResponseEntity.ok(adminTwoFactorAuthService.setup(me.adminId(), me.email()));
    }

    @PostMapping("/confirm")
    public ResponseEntity<TwoFactorRecoveryCodesResponse> confirm(
            @AuthenticationPrincipal AdminAuthenticatedUser me,
            @Valid @RequestBody TwoFactorCodeRequest request,
            HttpServletRequest httpServletRequest) {
        return ResponseEntity.ok(adminTwoFactorAuthService.confirmEnrollment(
                me.adminId(),
                request.code(),
                TwoFactorWebUtils.clientIp(httpServletRequest)));
    }

    @PostMapping("/disable")
    public ResponseEntity<Void> disable(
            @AuthenticationPrincipal AdminAuthenticatedUser me,
            @Valid @RequestBody TwoFactorDisableRequest request,
            HttpServletRequest httpServletRequest) {
        adminTwoFactorAuthService.disable(
                me.adminId(),
                request.password(),
                request.code(),
                TwoFactorWebUtils.clientIp(httpServletRequest));
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @PostMapping("/recovery-codes")
    public ResponseEntity<TwoFactorRecoveryCodesResponse> regenerateRecoveryCodes(
            @AuthenticationPrincipal AdminAuthenticatedUser me,
            @Valid @RequestBody TwoFactorCodeRequest request,
            HttpServletRequest httpServletRequest) {
        return ResponseEntity.ok(adminTwoFactorAuthService.regenerateRecoveryCodes(
                me.adminId(),
                request.code(),
                TwoFactorWebUtils.clientIp(httpServletRequest)));
    }
}
