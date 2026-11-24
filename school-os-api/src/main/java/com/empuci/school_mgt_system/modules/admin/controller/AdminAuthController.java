package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.common.twofactor.TwoFactorWebUtils;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorLoginRequest;
import com.empuci.school_mgt_system.modules.admin.dto.request.*;
import com.empuci.school_mgt_system.modules.admin.dto.response.AdminLoginResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformRefreshTokenResponse;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.AdminAuthService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/auth")
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @Valid @RequestBody AdminLoginRequest request,
            @RequestHeader(value = "User-Agent", required = false) String userAgent
    ) {
        return ResponseEntity.ok(adminAuthService.authenticate(request, userAgent));
    }

    @PostMapping("/2fa/login")
    public ResponseEntity<?> completeTwoFactorLogin(
            @Valid @RequestBody TwoFactorLoginRequest request,
            HttpServletRequest httpServletRequest,
            @RequestHeader(value = "User-Agent", required = false) String userAgent
    ) {
        return ResponseEntity.ok(adminAuthService.completeTwoFactorLogin(
                request,
                userAgent,
                TwoFactorWebUtils.clientIp(httpServletRequest)));
    }

    @PostMapping("/refresh-token")
    public ResponseEntity<PlatformRefreshTokenResponse> refreshToken(
            @Valid @RequestBody PlatformRefreshTokenRequest request
    ) {
        return ResponseEntity.ok(adminAuthService.refreshAccessToken(request));
    }

    @PostMapping("/logout")
    @PreAuthorize("hasAuthority('ADMIN_SESSION_REVOKE')")
    public ResponseEntity<Void> logout(@Valid @RequestBody PlatformRefreshTokenRequest request) {
        adminAuthService.logout(request.refreshToken());
        // Clean 204 response explicitly mapping to your OpenAPI definition
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody PlatformForgotPasswordRequest request) {
        String email = request.email();

        adminAuthService.initiatePasswordReset(email);

        // 💡 Security Best Practice: Return an identical status regardless of whether the email existed or not
        return ResponseEntity.status(HttpStatus.OK).build();
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody PlatformResetPasswordRequest request) {
        String token = request.token();
        String newPassword = request.newPassword();

        adminAuthService.completePasswordReset(token, newPassword);

        return ResponseEntity.status(HttpStatus.OK).build();
    }

    // change password route
    @PreAuthorize("hasAuthority('ADMIN_PASSWORD_CHANGE')")
    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal AdminAuthenticatedUser me,
            @Valid @RequestBody PlatformChangePasswordRequest request
    ) {

        adminAuthService.changePassword(me.adminId(), request);

        return ResponseEntity.status(HttpStatus.OK).build();
    }

    @PreAuthorize("hasAuthority('ADMIN_PROFILE_VIEW')")
    @GetMapping("/me")
    public ResponseEntity<AdminAuthenticatedUser> getCurrentUser(
            @AuthenticationPrincipal AdminAuthenticatedUser me
    ) {
        return ResponseEntity.ok(me);
    }
}
