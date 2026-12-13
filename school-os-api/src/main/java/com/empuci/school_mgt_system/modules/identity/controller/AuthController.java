package com.empuci.school_mgt_system.modules.identity.controller;

import com.empuci.school_mgt_system.common.exception.RecaptchaVerificationException;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.common.twofactor.TwoFactorWebUtils;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorLoginRequest;
import com.empuci.school_mgt_system.modules.admin.service.PlatformPreloaderService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSettingManagerService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.modules.organization.service.OrganizationQueryService;
import com.empuci.school_mgt_system.modules.identity.dto.request.ForgotPasswordRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.LoginRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.OrganizationRegistrationRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.RefreshTokenRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.ResetPasswordRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.ChangePasswordRequest;
import com.empuci.school_mgt_system.modules.identity.dto.response.*;
import com.empuci.school_mgt_system.modules.identity.service.AuthService;
import com.empuci.school_mgt_system.security.RecaptchaService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final AuthorizationService authorizationService;
    private final SecurityContextHelper securityContext;
    private final RecaptchaService recaptchaService;
    private final PlatformSettingManagerService settingService;
    private final PlatformThemeService platformThemeService;
    private final PlatformPreloaderService platformPreloaderService;
    private final OrganizationQueryService organizationQueryService;
    private final PortalUrlBuilder portalUrlBuilder;

    @PostMapping("/api/${api.version:v1}/auth/register")
    public ResponseEntity<OrganizationRegistrationResponse> registerOrganization(
            @Valid @RequestBody OrganizationRegistrationRequest request,
            HttpServletRequest httpServletRequest
    ) {
        // Verify the reCAPTCHA token first
        boolean isHuman = recaptchaService.verify(request.recaptchaToken(), "register", resolveClientIp(httpServletRequest));

        if (!isHuman) {
            throw new RecaptchaVerificationException("reCAPTCHA verification failed. Please try again.");
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.registerOrganization(request));
    }

    /** Reissues the one-time school-owner verification link without revealing whether the account exists. */
    @PostMapping("/{schoolSlug}/api/${api.version:v1}/auth/resend-verification")
    public ResponseEntity<Void> resendVerification(
            @PathVariable String schoolSlug,
            @Valid @RequestBody LoginRequest request
    ) {
        authService.resendVerificationEmail(schoolSlug, request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/${api.version:v1}/public/config")
    public PublicConfigResponse getConfig(
            @org.springframework.web.bind.annotation.RequestParam(value = "schoolSlug", required = false) String schoolSlug) {
        var cfg = settingService.loadRecaptchaConfig();
        boolean recaptchaEnabled = recaptchaService.isEnabledForSchool(schoolSlug);
        String normalizedSlug = (schoolSlug == null || schoolSlug.isBlank())
                ? null
                : schoolSlug.trim().toLowerCase(java.util.Locale.ROOT);
        SchoolPreloaderConfigResponse schoolPreloader = normalizedSlug != null
                ? organizationQueryService.getPublicPreloaderBySlug(normalizedSlug)
                : null;
        return new PublicConfigResponse(
                recaptchaEnabled,
                recaptchaEnabled ? cfg.siteKey() : null,
                platformThemeService.getTheme(),
                platformPreloaderService.getPreloader(),
                schoolPreloader
        );
    }

    /** Public school slug existence check for routing; returns minimal payload on success. */
    @GetMapping("/api/${api.version:v1}/public/schools/resolve")
    public ResponseEntity<Map<String, Object>> resolveSchool(
            @org.springframework.web.bind.annotation.RequestParam(value = "schoolSlug", required = false) String schoolSlug) {
        authService.resolveSchoolSlug(schoolSlug);
        return ResponseEntity.ok(Map.of("exists", true));
    }

    /**
     * Public email-confirmation callback used by the registration email.
     * Always redirects back to the tenant login page with a status hint.
     */
    @GetMapping("/{schoolSlug}/api/${api.version:v1}/auth/verify-email")
    public ResponseEntity<Void> verifyEmail(
            @PathVariable("schoolSlug") String schoolSlug,
            @RequestParam("token") String token
    ) {
        try {
            authService.verifyEmail(schoolSlug, token);
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create(portalUrlBuilder.getLoginUrl(schoolSlug) + "?verified=1"))
                    .build();
        } catch (ResponseStatusException ex) {
            return ResponseEntity.status(HttpStatus.FOUND)
                    .location(URI.create(portalUrlBuilder.getLoginUrl(schoolSlug) + "?verify=expired"))
                    .build();
        }
    }

    @PostMapping("/{schoolSlug}/api/${api.version:v1}/auth/login")
    public ResponseEntity<?> login(
            @PathVariable("schoolSlug") String schoolSlug,
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpServletRequest,
            @RequestHeader(value = "User-Agent", required = false) String userAgent
    ) {
        // Verify the reCAPTCHA token first
        boolean isHuman = recaptchaService.verify(request.recaptchaToken(), "login", resolveClientIp(httpServletRequest), schoolSlug);

        if (!isHuman) {
            throw new RecaptchaVerificationException("reCAPTCHA verification failed. Please try again.");
        }
        return ResponseEntity.ok(authService.login(request, schoolSlug, userAgent));
    }

    @PostMapping("/{schoolSlug}/api/${api.version:v1}/auth/2fa/login")
    public ResponseEntity<?> completeTwoFactorLogin(
            @PathVariable("schoolSlug") String schoolSlug,
            @Valid @RequestBody TwoFactorLoginRequest request,
            HttpServletRequest httpServletRequest,
            @RequestHeader(value = "User-Agent", required = false) String userAgent
    ) {
        return ResponseEntity.ok(authService.completeTwoFactorLogin(
                schoolSlug,
                request,
                userAgent,
                TwoFactorWebUtils.clientIp(httpServletRequest)));
    }

    @PostMapping("/{schoolSlug}/api/${api.version:v1}/auth/refresh-token")
    public ResponseEntity<RefreshTokenResponse> refreshToken(
            @PathVariable("schoolSlug") String schoolSlug,
            @Valid @RequestBody RefreshTokenRequest request
    ) {
        return ResponseEntity.ok(authService.refreshAccessToken(request, schoolSlug));
    }

    @PostMapping("/{schoolSlug}/api/${api.version:v1}/auth/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        authService.logout(request.refreshToken());
        // Clean 204 response explicitly mapping to your OpenAPI definition
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @PostMapping("/{schoolSlug}/api/${api.version:v1}/auth/forgot-password")
    public ResponseEntity<Void> forgotPassword(@PathVariable("schoolSlug") String schoolSlug, @Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest httpServletRequest) {
        // Verify the reCAPTCHA token first
        boolean isHuman = recaptchaService.verify(request.recaptchaToken(), "login", resolveClientIp(httpServletRequest), schoolSlug);

        if (!isHuman) {
            throw new RecaptchaVerificationException("reCAPTCHA verification failed. Please try again.");
        }

        String email = request.email();

        authService.initiatePasswordReset(schoolSlug, email);

        // 💡 Security Best Practice: Return an identical status regardless of whether the email existed or not
        return ResponseEntity.status(HttpStatus.OK).build();
    }

    @PostMapping("/{schoolSlug}/api/${api.version:v1}/auth/reset-password")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        String token = request.token();
        String newPassword = request.newPassword();

        authService.completePasswordReset(token, newPassword);

        return ResponseEntity.status(HttpStatus.OK).build();
    }

    // Self-service: the currently authenticated user changes their own password.
    @PostMapping("/{schoolSlug}/api/${api.version:v1}/auth/change-password")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> changePassword(
            @PathVariable("schoolSlug") String schoolSlug,
            @Valid @RequestBody ChangePasswordRequest request
    ) {
        UUID userId = securityContext.getAuthenticatedUserId();
        authService.changePassword(userId, request);
        return ResponseEntity.status(HttpStatus.OK).build();
    }

    // Get authorization info for the currently authenticated user
    @GetMapping("/{schoolSlug}/api/${api.version:v1}/auth/me")
    public ResponseEntity<AuthorizationResponse> getCurrentUserInfo() {

        UUID userId =
                securityContext.getAuthenticatedUserId();

        UUID organizationId =
                securityContext.getAuthenticatedOrganizationId();

        return ResponseEntity.ok(
                authorizationService.getAuthorization(
                        userId,
                        organizationId
                )
        );
    }

    @PostMapping("/{schoolSlug}/api/${api.version:v1}/auth/self-assign-parent")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Void> selfAssignParent(@PathVariable("schoolSlug") String schoolSlug) {
        authService.selfAssignParentRole(schoolSlug);
        return ResponseEntity.noContent().build();
    }

    // Endpoint to check if the user is authenticated
//    @GetMapping("/is-authenticated")
//    public ResponseEntity<Map<String, Boolean>> isAuthenticated() {
//        boolean isAuthenticated = authService.isUserAuthenticated();
//        return ResponseEntity.ok(Map.of("isAuthenticated", isAuthenticated));
//    }

    // Endpoint to check if the user has a specific permission
    @GetMapping("/{schoolSlug}/api/${api.version:v1}/auth/has-permission")
    public ResponseEntity<Map<String, Boolean>> hasPermission(
            @RequestParam String permissionCode,
            @RequestParam(required = false) UUID branchId
    ) {

        UUID userId =
                securityContext.getAuthenticatedUserId();

        UUID organizationId =
                securityContext.getAuthenticatedOrganizationId();

        boolean allowed =
                authorizationService.hasPermission(
                        userId,
                        organizationId,
                        branchId,
                        permissionCode
                );

        return ResponseEntity.ok(
                Map.of("hasPermission", allowed)
        );
    }

    private String resolveClientIp(HttpServletRequest req) {
        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();   // first hop is the client
        }
        return req.getRemoteAddr();
    }
}
