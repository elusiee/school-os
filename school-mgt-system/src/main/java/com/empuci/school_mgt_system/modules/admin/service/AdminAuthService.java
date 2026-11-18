package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorLoginRequest;
import com.empuci.school_mgt_system.modules.admin.dto.request.AdminLoginRequest;
import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformChangePasswordRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.AdminLoginResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.AuthorizationAssignment;
import com.empuci.school_mgt_system.modules.admin.dto.response.PermissionView;
import com.empuci.school_mgt_system.modules.admin.entity.*;
import com.empuci.school_mgt_system.modules.admin.repository.*;
import com.empuci.school_mgt_system.modules.admin.security.AdminJwtService;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformRefreshTokenRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformRefreshTokenResponse;

import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminAuthService {

    private final PlatformAdminRepository platformAdminRepository;
    private final PlatformRoleRepository roleRepository;
    private final PlatformPermissionRepository permissionRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminJwtService adminJwtService;
    private final PlatformRefreshTokenRepository platformRefreshTokenRepository;
    private final NotificationService notificationService;
    private final PlatformPasswordResetTokenRepository tokenRepository;
    private final AdminTwoFactorAuthService adminTwoFactorAuthService;
    private final PortalUrlBuilder portalUrlBuilder;

    @Value("${app.token.expiration}")
    private int EXPIRATION_MINUTES;

    @Transactional
    public Object authenticate(AdminLoginRequest request, String userAgent) {
        PlatformAdmin admin = findAdminByEmail(request.email());
        // 3. Verify credentials
        assert admin != null;
        if (!passwordEncoder.matches(request.password(), admin.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        if (!admin.getStatus().equalsIgnoreCase("ACTIVE")) { // Changed to match primitive or active getter configuration
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account deactivated by management");
        }

        if (adminTwoFactorAuthService.isEnabled(admin.getId())) {
            return adminTwoFactorAuthService.createLoginChallenge(admin.getId());
        }

        return issueSession(admin, userAgent);
    }

    /**
     * Second step of a platform-admin login. The challenge is bound to the
     * admin database and to the {@code ADMIN} domain, so a school challenge
     * can never complete this flow.
     */
    @Transactional
    public AdminLoginResponse completeTwoFactorLogin(TwoFactorLoginRequest request,
                                                     String userAgent, String clientIp) {
        UUID adminId = adminTwoFactorAuthService.verifyLoginChallenge(
                request.challengeToken(), request.code(), clientIp);

        PlatformAdmin admin = platformAdminRepository.findById(adminId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Two-factor authentication failed. Sign in again."));

        if (!admin.getStatus().equalsIgnoreCase("ACTIVE")) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Account deactivated by management");
        }

        return issueSession(admin, userAgent);
    }

    private AdminLoginResponse issueSession(PlatformAdmin admin, String userAgent) {
        // 5. Generate Access Token packed with permission codes and target scopes
        String accessToken = adminJwtService.generateToken(admin);

        // 6. Generate and persist single Refresh Token instance mapping securely
        String rawRefreshToken = adminJwtService.generateRefreshToken(admin.getId());

        PlatformRefreshToken refreshToken = PlatformRefreshToken.builder()
                .admin(admin)
                .tokenHash(adminJwtService.hashToken(rawRefreshToken))
                .deviceInfo(userAgent)
                .issuedAt(Instant.now())
                .expiresAt(adminJwtService.getExpirationFromToken(rawRefreshToken))
                .build();
        platformRefreshTokenRepository.save(refreshToken);

        // 7. Update user audit logging trail
        admin.setLastLoginAt(Instant.now());
        platformAdminRepository.save(admin);

        // 8. Retrieve complete contextual role assignments mapped to this user's profile
        List<AuthorizationAssignment> assignments = getAdminAssignments(admin.getId());

        AdminLoginResponse.AuthenticatedUser authenticatedUser = new AdminLoginResponse.AuthenticatedUser(
                admin.getId(),
                admin.getEmail(),
                admin.getFirstName(),
                admin.getLastName(),
                assignments
        );

        log.info("Admin session verified successfully: [{} {}]: ",
                admin.getFirstName(), admin.getLastName());

        return new AdminLoginResponse(accessToken, rawRefreshToken, authenticatedUser);
    }

    @Transactional(readOnly = true)
    public PlatformRefreshTokenResponse refreshAccessToken(PlatformRefreshTokenRequest request) {
        // 2. Hash incoming refresh payload token to perform quick DB lookups
        String incomingHash = adminJwtService.hashToken(request.refreshToken());

        PlatformRefreshToken storedToken = platformRefreshTokenRepository.findByTokenHash(incomingHash)
                .orElseThrow(() -> new BadCredentialsException("Invalid session context token signature"));

        // 3. State verification gates
        if (storedToken.getRevokedAt() != null || storedToken.getExpiresAt().isBefore(Instant.now())) {
            throw new BadCredentialsException("Session context has expired or been terminated");
        }

        // 4. Load fresh profile mapping enforcing correct tenant context values
        PlatformAdmin admin = platformAdminRepository.findById(storedToken.getAdmin().getId())
                .orElseThrow(() -> new BadCredentialsException("User profile target invalid for active workspace context"));

        if (!admin.getStatus().equalsIgnoreCase("ACTIVE")) {
            throw new BadCredentialsException("Access denied: Account deactivated by management");
        }

        String newAccessToken = adminJwtService.generateToken(admin);

        return new PlatformRefreshTokenResponse(newAccessToken);
    }


    @Transactional(transactionManager = "adminTransactionManager")
    public void logout(String rawRefreshToken) {
        String targetHash = adminJwtService.hashToken(rawRefreshToken);
        platformRefreshTokenRepository.revokeToken(targetHash, Instant.now());
    }

    /**
     * PHASE 1: GENERATE RESET TOKEN & DISPATCH EMAIL
     */
    @Transactional
    public void initiatePasswordReset(String email) {
        // 1. Silently drop requests for non-existent users to prevent user-enumeration attacks
        PlatformAdmin admin = platformAdminRepository.findByEmail(email.trim()).orElse(null);
        if (admin == null) {
            log.debug("Password reset request did not match an account in the active organization");
            return; // Exit silently. The controller should still tell the UI "Email sent if registered"
        }

        issuePasswordResetToken(admin);
    }

    @Transactional
    public void initiatePasswordResetForUser(PlatformAdmin admin) {
        issuePasswordResetToken(admin);
    }

    private void issuePasswordResetToken(PlatformAdmin admin) {
        // Clear out any old pending tokens this user generated earlier.
        tokenRepository.deleteByAdmin(admin);

        // 3. Generate a secure, unguessable cryptographic token string
        String secureToken = UUID.randomUUID() + "-" + UUID.randomUUID();

        // 4. Save token meta row securely to the database ledger
        PlatformPasswordResetToken resetToken = PlatformPasswordResetToken.builder()
                .token(secureToken)
                .admin(admin)
                .expiryDate(Instant.now().plus(Duration.ofMinutes(EXPIRATION_MINUTES)))
                .build();
        tokenRepository.save(resetToken);

        // 5. Construct absolute, generic Frontend Route Url
        Map<String, Object> emailVariables = getEmailVariables(secureToken, admin);

        // 7. Fire notification email background worker thread safely
        try {
            notificationService.sendEmailNotification(new NotificationModel(
                    admin.getEmail(),
                    EmailContext.PASSWORD_RESET,
                    null,
                    emailVariables
            ), null);
        } catch (Exception ex) {
            log.error("Failed to dispatch password reset email for user {}", admin.getId(), ex);
            throw new RuntimeException("Notification channel offline. Please retry processing your request.");
        }
    }

    private @NonNull Map<String, Object> getEmailVariables(String secureToken, PlatformAdmin admin) {
        // Platform admin portal uses root-level routes (no tenant slug)
        String resetPasswordLink = portalUrlBuilder.getAdminResetPasswordUrl(secureToken);

        // 6. Build Thymeleaf template map context grid properties
        Map<String, Object> emailVariables = new HashMap<>();
        emailVariables.put("userDisplayName", admin.getFirstName() != null ? admin.getFirstName() : "there");
        emailVariables.put("resetPasswordUrl", resetPasswordLink);
        emailVariables.put("tokenExpiryDuration", EXPIRATION_MINUTES);
        return emailVariables;
    }

    /**
     * PHASE 2: VALIDATE THE SECURE TOKEN AND SUBMIT NEW PASSWORD STRINGS
     */
    @Transactional
    public void completePasswordReset(String token, String newPassword) {
        // 1. Verify token exists within system records lookup table
        PlatformPasswordResetToken resetToken = tokenRepository.findByToken(token)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or corrupted security token matching payload context."));

        // 2. Security Check: Assert token state window hasn't expired out
        if (resetToken.getExpiryDate().isBefore(Instant.now())) {
            tokenRepository.delete(resetToken); // Cleanup expired tokens
            throw new IllegalStateException("Security threshold breached: Token has already expired. Please re-initiate flow.");
        }

        // 3. Safely update User profile database fields using cryptographic hashing algorithms
        PlatformAdmin admin = resetToken.getAdmin();
        String secureHashedPassword = passwordEncoder.encode(newPassword);
        admin.setPasswordHash(secureHashedPassword);
        platformAdminRepository.save(admin);
        revokeAllRefreshTokensForUser(admin.getId());

        // 4. Invalidate token explicitly so it cannot be maliciously reused a second time
        tokenRepository.delete(resetToken);
        log.info("Account credential updates successfully committed for user tracking ID: {}", admin.getId());
    }

    // revoke all refresh tokens for a user (e.g., on password reset)
    @Transactional
    public void revokeAllRefreshTokensForUser(UUID adminId) {
        // Get all refresh tokens for the user and revoke them
        List<PlatformRefreshToken> refreshTokens = platformRefreshTokenRepository.findByAdminId(adminId);
        for (PlatformRefreshToken token : refreshTokens) {
            // check if it's valid and not already revoked
            if (!token.isRevoked() && !token.isExpired()) {
                platformRefreshTokenRepository.revokeToken(token.getTokenHash(), Instant.now());
            }
        }
    }

    @Transactional(readOnly = true)
    public boolean hasPermission(PlatformRole role, String permissionCode) {
        return role.getPermissions()
                .stream()
                .map(PlatformPermission::getCode)
                .toList()
                .contains(permissionCode);
    }

//    private List<AuthorizationAssignment> getAdminAssignments(UUID adminId) {
//        return roleRepository.findRolesByAdminId(adminId)
//                .stream()
//                .map(role -> new AuthorizationAssignment(
//                        role.getId(),
//                        role.getName(),
//                        permissionRepository.findPermissionsByRoleId(role.getId())
//                ))
//                .toList();
//    }

    @Transactional(readOnly = true)
    public List<AuthorizationAssignment> getAdminAssignments(UUID adminId) {
        return platformAdminRepository.findByIdWithAuthorization(adminId)
                .map(admin -> admin.getRoles().stream()
                        .sorted(Comparator.comparing(PlatformRole::getName))
                        .map(this::toAssignment)
                        .toList())
                .orElse(List.of());
    }

    private AuthorizationAssignment toAssignment(PlatformRole role) {
        List<PermissionView> perms = role.getPermissions().stream()
                .sorted(Comparator.comparing(PlatformPermission::getCode))
                .map(p -> new PermissionView(p.getId(), p.getCode(), p.getDescription()))
                .toList();

        return new AuthorizationAssignment(
                role.getId(),
                role.getName(),
                role.getCode(),
                perms
        );
    }

    private PlatformAdmin findAdminByEmail(String email) {
        return platformAdminRepository.findByEmail(email).isPresent() ? platformAdminRepository.findByEmail(email).get() : null;
    }

    @Transactional
    public void changePassword(UUID adminId, PlatformChangePasswordRequest request) {
        // req: currentPassword, newPassword
        // Get authenticated Admin
        PlatformAdmin admin = platformAdminRepository.findById(adminId).orElseThrow();
        if (!passwordEncoder.matches(request.currentPassword(), admin.getPasswordHash())) {
            throw new BadCredentialsException("Current password is incorrect");
        }
        admin.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        platformAdminRepository.save(admin);

        platformRefreshTokenRepository.deleteAllByAdminId(adminId);
    }
}
