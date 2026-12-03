package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.AdminManualVerificationRequest;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformUserPatchRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformUserDetailResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformUserManagerService;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class PlatformUserManagerController {

    private final PlatformUserManagerService userManagerService;
    private final PlatformAuditLogService platformAuditLogService;

    @GetMapping
    @PreAuthorize("hasAuthority('USER_VIEW')")
    public ResponseEntity<List<PlatformUserDetailResponse>> getAllUsers() {
        return ResponseEntity.ok(userManagerService.getAllUsers());
    }

    @GetMapping("/{userId}")
    @PreAuthorize("hasAuthority('USER_VIEW')")
    public ResponseEntity<PlatformUserDetailResponse> getUserById(@PathVariable UUID userId) {
        return ResponseEntity.ok(userManagerService.getUserById(userId));
    }

    @PatchMapping("/{userId}")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public ResponseEntity<Void> patchUser(@PathVariable UUID userId, @RequestBody @Valid PlatformUserPatchRequest request) {
        userManagerService.updateUserProfile(userId, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{userId}/activate")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public ResponseEntity<Void> activateUser(@PathVariable UUID userId) {
        userManagerService.updateUserActivationState(userId, true);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{userId}/suspend")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public ResponseEntity<Void> suspendUser(@PathVariable UUID userId) {
        userManagerService.updateUserActivationState(userId, false);
        return ResponseEntity.noContent().build();
    }

    /** Manually verifies a school user's email address and invalidates outstanding verification links. */
    @PostMapping("/{userId}/verify-email")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public ResponseEntity<Void> verifyEmail(
            @PathVariable UUID userId,
            @RequestBody @Valid AdminManualVerificationRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        PlatformUserDetailResponse user = userManagerService.getUserById(userId);
        userManagerService.verifyEmail(userId);
        audit(authentication, httpRequest, user, "VERIFY_EMAIL",
                request.note() == null || request.note().isBlank()
                        ? "Platform admin manually verified the user's email address."
                        : request.note());
        return ResponseEntity.noContent().build();
    }

    /** Marks a school user's email as unverified again. */
    @PostMapping("/{userId}/unverify-email")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public ResponseEntity<Void> unverifyEmail(
            @PathVariable UUID userId,
            @RequestBody @Valid AdminManualVerificationRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        PlatformUserDetailResponse user = userManagerService.getUserById(userId);
        userManagerService.unverifyEmail(userId);
        audit(authentication, httpRequest, user, "UNVERIFY_EMAIL",
                request.note() == null || request.note().isBlank()
                        ? "Platform admin marked the user's email as unverified."
                        : request.note());
        return ResponseEntity.noContent().build();
    }

    /** Clears a school user's 2FA so they can enroll again after losing their device or codes. */
    @PostMapping("/{userId}/reset-2fa")
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    public ResponseEntity<Void> resetTwoFactor(
            @PathVariable UUID userId,
            @RequestBody @Valid AdminManualVerificationRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        PlatformUserDetailResponse user = userManagerService.getUserById(userId);
        userManagerService.resetTwoFactor(userId);
        audit(authentication, httpRequest, user, "RESET_2FA",
                request.note() == null || request.note().isBlank()
                        ? "Platform admin reset the user's two-factor authentication."
                        : request.note());
        return ResponseEntity.noContent().build();
    }

    private void audit(Authentication authentication, HttpServletRequest request,
                       PlatformUserDetailResponse user, String action, String description) {
        AdminAuthenticatedUser admin = (AdminAuthenticatedUser) authentication.getPrincipal();
        platformAuditLogService.record(
                admin.adminId(),
                user.organizationId(),
                user.id(),
                action,
                "USER",
                user.id(),
                description,
                request.getRemoteAddr(),
                request.getHeader("User-Agent"),
                Map.of()
        );
    }
}
