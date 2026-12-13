package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.exception.EmailNotVerifiedException;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorLoginRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformThemeResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.modules.identity.dto.request.LoginRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.OrganizationRegistrationRequest;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.identity.dto.request.RefreshTokenRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.ChangePasswordRequest;
import com.empuci.school_mgt_system.modules.identity.dto.response.*;
import com.empuci.school_mgt_system.modules.identity.entity.*;
import com.empuci.school_mgt_system.modules.identity.repository.*;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.JwtService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private static final int EMAIL_VERIFICATION_EXPIRY_HOURS = 24;
    private static final int VERIFICATION_RESEND_COOLDOWN_SECONDS = 60;

    /** In-memory per-user cooldown; a restart simply allows one immediate resend. */
    private final Map<UUID, Instant> verificationResendAt = new ConcurrentHashMap<>();

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PasswordResetTokenRepository tokenRepository;
    private final OrganizationRepository organizationRepository;
    private final NotificationService notificationService;
    private final UserRoleAssignmentRepository assignmentRepository;
    private final PermissionRepository permissionRepository;
    private final RoleRepository roleRepository;
    private final RoleProvisioningService roleProvisioningService;
    private final AssignmentResourceScopeRepository assignmentResourceScopeRepository;
    private final TwoFactorAuthService twoFactorAuthService;
    private final PortalUrlBuilder portalUrlBuilder;
    private final EmailVerificationTokenRepository emailVerificationTokenRepository;
    private final PlatformThemeService platformThemeService;
    private final SecurityContextHelper securityContextHelper;

    private final com.empuci.school_mgt_system.modules.subscriptionbilling.service.TrialProvisioningService trialProvisioningService;
    private final PlanRepository planRepository;

    @Value("${app.token.expiration}")
    private int EXPIRATION_MINUTES; // Tokens expire rapidly for safety

    @Transactional
    public OrganizationRegistrationResponse registerOrganization(
            OrganizationRegistrationRequest request
    ) {
        UUID selectedPlanId = null;
        if (request.planId() != null) {
            Plan selectedPlan = planRepository.findById(request.planId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected plan was not found."));
            if (!Boolean.TRUE.equals(selectedPlan.getIsActive()) || !Boolean.TRUE.equals(selectedPlan.getIsPublic())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected plan is not available.");
            }
            selectedPlanId = selectedPlan.getId();
        }
        String normalizedSlug = request.schoolSlug().trim().toLowerCase(Locale.ROOT);
        if (!normalizedSlug.matches("[a-z0-9]+(?:-[a-z0-9]+)*")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "School slug must contain lowercase letters, numbers, and hyphens only");
        }
        if (organizationRepository.findBySlug(normalizedSlug).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "School slug is already registered");
        }

        Organization organization = Organization.builder()
                .name(request.organizationName())
                .slug(normalizedSlug)
                .email(request.email())
                .address(request.address())
                .phone(request.phone())
                .hasBranches(false)
                .subscriptionTier(com.empuci.school_mgt_system.modules.organization.entity.SubscriptionTier.BASIC)
                .build();
        organization = organizationRepository.save(organization);
        trialProvisioningService.provisionTrial(organization.getId());
        trialProvisioningService.assertOwnerSlotAvailable(organization.getId());

        User owner = User.builder()
                .organization(organization)
                .email(request.ownerEmail())
                .passwordHash(passwordEncoder.encode(request.ownerPassword()))
                .firstName(request.ownerFirstName())
                .lastName(request.ownerLastName())
                .otherNames(request.ownerOtherNames())
                .phone(request.ownerPhone())
                .isActive(true)
                .build();
        owner = userRepository.save(owner);

        Role ownerRole = roleProvisioningService.createSchoolOwnerRole(organization);

        UserRoleAssignment assignment = UserRoleAssignment.builder()
                .user(owner)
                .role(ownerRole)
                .organization(organization)
                .scopeType(ScopeType.ORGANIZATION)
                .build();
        assignmentRepository.save(assignment);

        // Provision PARENT role (idempotent, centralized) for new organizations.
        roleProvisioningService.ensureParentRole(organization);

        // Snapshot the persisted entities for the after-commit callback: owner and organization
        // were reassigned above, so they are not effectively final for the anonymous class.
        final Organization registeredOrganization = organization;
        final User registeredOwner = owner;

        // Single-use, hashed verification link. The raw token only exists in the email.
        String rawVerificationToken = UUID.randomUUID() + "-" + UUID.randomUUID();
        EmailVerificationToken verificationToken = EmailVerificationToken.builder()
                .tokenHash(jwtService.hashToken(rawVerificationToken))
                .user(owner)
                .organization(organization)
                .expiresAt(Instant.now().plus(Duration.ofHours(EMAIL_VERIFICATION_EXPIRY_HOURS)))
                .build();
        emailVerificationTokenRepository.save(verificationToken);

        String ccEmail = request.email() != null && !request.email().equalsIgnoreCase(request.ownerEmail())
                ? request.email()
                : null;
        Map<String, Object> emailVariables = buildSchoolRegistrationEmailVariables(
                theme(), organization, owner, rawVerificationToken);

        dispatchVerificationEmail(registeredOrganization, registeredOwner, ccEmail, emailVariables);

        return new OrganizationRegistrationResponse(
                organization.getId(),
                organization.getName(),
                organization.getSlug(),
                owner.getId(),
                owner.getEmail(),
                ownerRole.getId(),
                selectedPlanId
        );
    }

    private PlatformThemeResponse theme() {
        return platformThemeService.getTheme();
    }

    private Map<String, Object> buildSchoolRegistrationEmailVariables(
            PlatformThemeResponse theme,
            Organization organization,
            User owner,
            String rawVerificationToken) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("productName", theme.productName());
        variables.put("primaryColor", theme.primaryColor());
        variables.put("accentColor", theme.accentColor());
        variables.put("secondaryColor", theme.secondaryColor());
        variables.put("backgroundColor", theme.backgroundColor());
        variables.put("sidebarColor", theme.sidebarColor());
        variables.put("fontFamily", theme.fontFamily());
        variables.put("schoolName", organization.getName());
        variables.put("firstName", owner.getFirstName());
        variables.put("schoolSlug", organization.getSlug());
        variables.put("verificationUrl",
                portalUrlBuilder.getVerifyEmailUrl(organization.getSlug(), rawVerificationToken));
        variables.put("loginUrl", portalUrlBuilder.getLoginUrl(organization.getSlug()));
        variables.put("expiryHours", EMAIL_VERIFICATION_EXPIRY_HOURS);
        return variables;
    }

    /** NotificationService is @Async; dispatch only after commit so rolled-back work sends no email. */
    private void dispatchVerificationEmail(Organization organization, User owner, String ccEmail,
                                           Map<String, Object> variables) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    notificationService.sendEmailNotification(new NotificationModel(
                            owner.getEmail(), EmailContext.SCHOOL_REGISTRATION_CONFIRMED, null, variables), ccEmail);
                } catch (Exception ex) {
                    log.error("Failed to dispatch school registration confirmation email for organization {}",
                            organization.getId(), ex);
                }
            }
        });
    }

    /** Issues a fresh email-verification token and dispatches the verification email after commit. */
    @Transactional
    public void issueEmailVerification(User user, Organization organization) {
        String rawToken = UUID.randomUUID() + "-" + UUID.randomUUID();
        emailVerificationTokenRepository.save(EmailVerificationToken.builder()
                .tokenHash(jwtService.hashToken(rawToken))
                .user(user)
                .organization(organization)
                .expiresAt(Instant.now().plus(Duration.ofHours(EMAIL_VERIFICATION_EXPIRY_HOURS)))
                .build());
        dispatchVerificationEmail(organization, user, null,
                buildSchoolRegistrationEmailVariables(theme(), organization, user, rawToken));
    }

    /**
     * Consumes a school registration verification link. Login is gated separately
     * for the account this token was issued to; this only records confirmation.
     */
    @Transactional
    public boolean verifyEmail(String slug, String rawToken) {
        if (slug == null || slug.isBlank() || rawToken == null || rawToken.isBlank()) {
            throw invalidVerificationLink();
        }

        Organization organization = organizationRepository
                .findBySlug(slug.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(AuthService::invalidVerificationLink);

        String tokenHash = jwtService.hashToken(rawToken);
        EmailVerificationToken token = emailVerificationTokenRepository
                .findByOrganizationIdAndTokenHashAndConsumedAtIsNull(organization.getId(), tokenHash)
                .orElseThrow(AuthService::invalidVerificationLink);

        Instant now = Instant.now();
        if (token.getExpiresAt() == null || token.getExpiresAt().isBefore(now)
                || token.getConsumedAt() != null) {
            throw invalidVerificationLink();
        }

        User user = token.getUser();
        user.setEmailVerifiedAt(now);
        userRepository.save(user);

        token.setConsumedAt(now);
        emailVerificationTokenRepository.save(token);
        return true;
    }

    private static ResponseStatusException invalidVerificationLink() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired verification link");
    }

    /**
     * All users must verify their email before signing in.
     */
    private void requireVerifiedEmail(User user) {
        if (user.getEmailVerifiedAt() == null) {
            throw new EmailNotVerifiedException();
        }
    }

    /** Reissues a fresh verification link for a school owner. Silently ignores non-owner accounts. */
    @Transactional
    public void resendVerificationEmail(String schoolSlug, LoginRequest request) {
        Organization organization = organizationRepository.findBySlug(schoolSlug).orElse(null);
        if (organization == null) return;

        User user = userRepository.findByOrganizationIdAndEmail(organization.getId(), request.email()).orElse(null);
        if (user == null || user.getEmailVerifiedAt() != null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())
                || !Boolean.TRUE.equals(user.getIsActive())) {
            return;
        }

        Instant now = Instant.now();
        Instant lastSent = verificationResendAt.get(user.getId());
        if (lastSent != null && lastSent.plusSeconds(VERIFICATION_RESEND_COOLDOWN_SECONDS).isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Please wait before requesting another verification email.");
        }

        List<EmailVerificationToken> outstanding =
                emailVerificationTokenRepository.findByUserIdAndConsumedAtIsNull(user.getId());
        if (!outstanding.isEmpty()) {
            for (EmailVerificationToken token : outstanding) {
                token.setConsumedAt(now);
            }
            emailVerificationTokenRepository.saveAll(outstanding);
        }

        String rawToken = UUID.randomUUID() + "-" + UUID.randomUUID();
        emailVerificationTokenRepository.save(EmailVerificationToken.builder()
                .tokenHash(jwtService.hashToken(rawToken))
                .user(user)
                .organization(organization)
                .expiresAt(now.plus(Duration.ofHours(EMAIL_VERIFICATION_EXPIRY_HOURS)))
                .build());
        verificationResendAt.put(user.getId(), now);

        dispatchVerificationEmail(organization, user, null,
                buildSchoolRegistrationEmailVariables(theme(), organization, user, rawToken));
    }

    @Transactional
    public Object login(LoginRequest request, String schoolSlug, String userAgent) {
        // 1. Resolve Organization by its URL path slug parameter to get the workspace boundary
        Organization organization = organizationRepository.findBySlug(schoolSlug)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "School workspace not found"));

        // 2. Locate User locked explicitly to this specific Organization ID to handle email duplication safety
        User user = userRepository.findByOrganizationIdAndEmail(organization.getId(), request.email())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        // 3. Verify credentials
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        if (!Boolean.TRUE.equals(user.getIsActive())) { // Changed to match primitive or active getter configuration
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account deactivated by management");
        }

        requireVerifiedEmail(user);

        // 4. Accounts with TOTP enabled get an opaque, single-use challenge instead of tokens.
        if (twoFactorAuthService.isEnabled(user.getId(), organization.getId())) {
            return twoFactorAuthService.createLoginChallenge(user.getId(), organization.getId());
        }

        return issueSession(user, organization, userAgent);
    }

    /** Resolves a school slug for public routing/UX checks. Returns 400 if blank, 404 if not found. */
    public void resolveSchoolSlug(String schoolSlug) {
        if (schoolSlug == null || schoolSlug.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "schoolSlug is required");
        }
        organizationRepository.findBySlug(schoolSlug.trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "School not found"));
    }

    /**
     * Second step of a school-user login. The challenge row carries the tenant
     * id and must match the slug in the URL; a challenge is never reusable.
     */
    @Transactional
    public LoginResponse completeTwoFactorLogin(String schoolSlug, TwoFactorLoginRequest request,
                                                String userAgent, String clientIp) {
        Organization organization = organizationRepository.findBySlug(schoolSlug)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "School workspace not found"));

        UUID userId = twoFactorAuthService.verifyLoginChallenge(
                request.challengeToken(), request.code(), organization.getId(), clientIp);

        User user = userRepository.findByOrganizationIdAndId(organization.getId(), userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Two-factor authentication failed. Sign in again."));

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Account deactivated by management");
        }

        requireVerifiedEmail(user);

        return issueSession(user, organization, userAgent);
    }

    private LoginResponse issueSession(User user, Organization organization, String userAgent) {
        // 5. Generate Access Token packed with permission codes and target scopes
        String accessToken = jwtService.generateToken(user, organization);

        // 6. Generate and persist single Refresh Token instance mapping securely
        String rawRefreshToken = jwtService.generateRefreshToken(user.getId());

        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .tokenHash(jwtService.hashToken(rawRefreshToken))
                .deviceInfo(userAgent)
                .issuedAt(Instant.now())
                .expiresAt(jwtService.getExpirationFromToken(rawRefreshToken))
                .build();
        refreshTokenRepository.save(refreshToken);

        // 7. Update user audit logging trail
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        // 8. Retrieve complete contextual role assignments mapped to this user's profile
        List<AuthorizationAssignment> assignments = getUserAssignments(user.getId(), organization.getId());

        LoginResponse.AuthenticatedUser authenticatedUser = new LoginResponse.AuthenticatedUser(
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getOtherNames(),
                organization.getId(),
                assignments
        );

        log.info("User session verified successfully: [{} {}], tenant workspace: [{}]",
                user.getFirstName(), user.getLastName(), organization.getSlug());

        return new LoginResponse(accessToken, rawRefreshToken, authenticatedUser);
    }

    @Transactional(readOnly = true)
    public RefreshTokenResponse refreshAccessToken(RefreshTokenRequest request, String schoolSlug) {
        // 1. Resolve active workspace parameter first to keep tenant isolated during mapping loops
        Organization organization = organizationRepository.findBySlug(schoolSlug)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "School workspace context invalid"));

        // 2. Hash incoming refresh payload token to perform quick DB lookups
        String incomingHash = jwtService.hashToken(request.refreshToken());

        RefreshToken storedToken = refreshTokenRepository.findByTokenHash(incomingHash)
                .orElseThrow(() -> new BadCredentialsException("Invalid session context token signature"));

        // 3. State verification gates
        if (storedToken.getRevokedAt() != null || storedToken.getExpiresAt().isBefore(Instant.now())) {
            throw new BadCredentialsException("Session context has expired or been terminated");
        }

        // 4. Load fresh profile mapping enforcing correct tenant context values
        User user = userRepository.findByOrganizationIdAndId(organization.getId(), storedToken.getUser().getId())
                .orElseThrow(() -> new BadCredentialsException("User profile target invalid for active workspace context"));

        if (!Boolean.TRUE.equals(user.getIsActive())) {
            throw new BadCredentialsException("Access denied: Account deactivated by management");
        }

        requireVerifiedEmail(user);

        String newAccessToken = jwtService.generateToken(user, organization);

        return new RefreshTokenResponse(newAccessToken);
    }


    @Transactional
    public void logout(String rawRefreshToken) {
        String targetHash = jwtService.hashToken(rawRefreshToken);
        refreshTokenRepository.revokeToken(targetHash, Instant.now());
    }

    /**
     * PHASE 1: GENERATE RESET TOKEN & DISPATCH EMAIL
     */
    @Transactional
    public void initiatePasswordReset(String schoolSlug, String email) {
        Organization organization = organizationRepository.findBySlug(schoolSlug)
                .orElseThrow(() -> new IllegalStateException("Organization context missing for tenant"));

        // 1. Silently drop requests for non-existent users to prevent user-enumeration attacks
        User user = userRepository.findByOrganizationIdAndEmail(organization.getId(), email.trim()).orElse(null);
        if (user == null) {
            log.debug("Password reset request did not match an account in the active organization");
            return; // Exit silently. The controller should still tell the UI "Email sent if registered"
        }

        issuePasswordResetToken(user, organization);
    }

    @Transactional
    public void initiatePasswordResetForUser(User user) {
        Organization organization = user.getOrganization();
        if (organization == null) throw new IllegalStateException("User organization missing");
        issuePasswordResetToken(user, organization);
    }

    private void issuePasswordResetToken(User user, Organization organization) {
        // Clear out any old pending tokens this user generated earlier.
        tokenRepository.deleteByUser(user);

        // 3. Generate a secure, unguessable cryptographic token string
        String secureToken = UUID.randomUUID() + "-" + UUID.randomUUID();

        // 4. Save token meta row securely to the database ledger
        PasswordResetToken resetToken = PasswordResetToken.builder()
                .token(secureToken)
                .user(user)
                .expiryDate(Instant.now().plus(Duration.ofMinutes(EXPIRATION_MINUTES)))
                .build();
        tokenRepository.save(resetToken);

        // 5. Construct absolute, generic Frontend Route Url
        Map<String, Object> emailVariables = getEmailVariables(secureToken, user, organization);

        // 7. Fire notification email background worker thread safely
        try {
            notificationService.sendEmailNotification(new NotificationModel(
                    user.getEmail(),
                    EmailContext.PASSWORD_RESET,
                    null,
                    emailVariables
            ), null);
        } catch (Exception ex) {
            log.error("Failed to dispatch password reset email for user {}", user.getId(), ex);
            throw new RuntimeException("Notification channel offline. Please retry processing your request.");
        }
    }

    private @NonNull Map<String, Object> getEmailVariables(String secureToken, User user, Organization organization) {
        String resetPasswordLink = portalUrlBuilder.getResetPasswordUrl(organization.getSlug(), secureToken);

        // 6. Build Thymeleaf template map context grid properties
        Map<String, Object> emailVariables = new HashMap<>();
        emailVariables.put("userDisplayName", user.getFirstName() != null ? user.getFirstName() : "there");
        emailVariables.put("resetPasswordUrl", resetPasswordLink);
        emailVariables.put("tokenExpiryDuration", EXPIRATION_MINUTES);
        emailVariables.put("schoolName", organization.getName());
        emailVariables.put("schoolAddress", organization.getAddress());
        return emailVariables;
    }

    /**
     * PHASE 2: VALIDATE THE SECURE TOKEN AND SUBMIT NEW PASSWORD STRINGS
     */
    @Transactional
    public void completePasswordReset(String token, String newPassword) {
        // 1. Verify token exists within system records lookup table
        PasswordResetToken resetToken = tokenRepository.findByToken(token)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or corrupted security token matching payload context."));

        // 2. Security Check: Assert token state window hasn't expired out
        if (resetToken.getExpiryDate().isBefore(Instant.now())) {
            tokenRepository.delete(resetToken); // Cleanup expired tokens
            throw new IllegalStateException("Security threshold breached: Token has already expired. Please re-initiate flow.");
        }

        // 3. Safely update User profile database fields using cryptographic hashing algorithms
        User user = resetToken.getUser();
        String secureHashedPassword = passwordEncoder.encode(newPassword);
        user.setPasswordHash(secureHashedPassword);
        userRepository.save(user);
        revokeAllRefreshTokensForUser(user.getId());

        // 4. Invalidate token explicitly so it cannot be maliciously reused a second time
        tokenRepository.delete(resetToken);
        log.info("Account credential updates successfully committed for user tracking ID: {}", user.getId());
    }

    /**
     * Self-service password change for the currently authenticated user.
     * Verifies the current password, replaces it, and revokes all refresh tokens
     * so every other session must sign in again with the new password.
     */
    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        UUID organizationId = TenantContext.getOrganizationId();
        User user = userRepository.findByOrganizationIdAndId(organizationId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadCredentialsException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        revokeAllRefreshTokensForUser(userId);
        log.info("Password changed successfully for user {}", userId);
    }

    // revoke all refresh tokens for a user (e.g., on password reset)
    @Transactional
    public void revokeAllRefreshTokensForUser(UUID userId) {
        // Get all refresh tokens for the user and revoke them
        List<RefreshToken> refreshTokens = refreshTokenRepository.findByUserId(userId);
        for (RefreshToken token : refreshTokens) {
            // check if it's valid and not already revoked
            if (!token.isRevoked() && !token.isExpired()) {
                refreshTokenRepository.revokeToken(token.getTokenHash(), Instant.now());
            }
        }
    }

    public AuthorizationResponse getAuthorization(UUID userId, UUID orgId){
        List<UserRoleAssignment> assignments = assignmentRepository.findAllAuthorizationAssignments(userId, orgId);

        List<AuthorizationAssignment> result = assignments.stream()
                .map(this::toAuthorizationAssignment)
                .toList();

        return new AuthorizationResponse(userId, orgId, result);
    }

    private AuthorizationAssignment toAuthorizationAssignment(UserRoleAssignment assignment){
        Role role = assignment.getRole();
        RoleInfo roleInfo = new RoleInfo(role.getId(), role.getName(), role.getDescription(), role.isSystemRole());

        BranchInfo branchInfo = null;
        if(assignment.getBranch() != null){
            branchInfo = new BranchInfo(assignment.getBranch().getId(), assignment.getBranch().getName());
        }

        OrganizationInfo orgInfo = new OrganizationInfo(assignment.getOrganization().getId(), assignment.getOrganization().getName());

        // 5. Retrieve assigned resource scope mapped to this user
        List<AssignmentResourceScope> scopes = assignmentResourceScopeRepository.findByAssignmentId(assignment.getId());

        List<ResourceInfo> resourceInfo = scopes.stream()
                .map(scope -> new ResourceInfo(scope.getId(), scope.getResourceType(), scope.getResourceId()))
                .toList();

        ScopeInfo scopeInfo = new ScopeInfo(assignment.getScopeType(), orgInfo, branchInfo, null, null, null, resourceInfo);

        List<String> permissions = role.getRolePermissions().stream()
                .map(rolePermission -> rolePermission.getPermission().getCode()).sorted().toList();

        return new AuthorizationAssignment(assignment.getId(), roleInfo, scopeInfo, permissions);
    }

    @Transactional(readOnly = true)
    public Set<String> getUserRoles(UUID userId, UUID orgId) {
        return getAuthorization(userId, orgId).assignments().stream()
                .map(assignment -> assignment.role().name())
                .collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public Set<String> getUserPermissions(UUID userId, UUID orgId) {
        return getAuthorization(userId, orgId).assignments().stream()
                .flatMap(assignment -> assignment.permissions().stream())
                .collect(Collectors.toSet());
    }

    public List<AuthorizationAssignment> getUserAssignments(UUID userId, UUID orgId) {
        return getAuthorization(userId, orgId).assignments();
    }

    @Transactional(readOnly = true)
    public boolean hasPermission(UUID userId, UUID orgId, String permissionCode) {
        return getUserPermissions(userId, orgId).contains(permissionCode);
    }

    @Transactional
    public void selfAssignParentRole(String schoolSlug) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        UUID orgId = securityContextHelper.getAuthenticatedOrganizationId();
        Organization org = organizationRepository.findById(orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
        if (!org.getSlug().equalsIgnoreCase(schoolSlug)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "School context mismatch");
        }
        boolean isSchoolOwner = assignmentRepository.findByUserId(userId).stream()
                .anyMatch(a -> orgId.equals(a.getOrganization().getId()) && "SCHOOL_OWNER".equalsIgnoreCase(a.getRole().getName()));
        if (!isSchoolOwner) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only School Owner accounts can add the Parent role to themselves");
        }
        Role parentRole = roleRepository.findByOrganizationIdAndName(orgId, "PARENT")
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Parent role is not configured for this school"));
        if (!parentRole.isActive() || !parentRole.isSystemRole()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Parent role is not available");
        }
        boolean alreadyHas = assignmentRepository.findByUserId(userId).stream()
                .anyMatch(a -> orgId.equals(a.getOrganization().getId()) && "PARENT".equalsIgnoreCase(a.getRole().getName()));
        if (alreadyHas) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Parent role is already assigned to your account");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        UserRoleAssignment assignment = UserRoleAssignment.builder()
                .user(user)
                .role(parentRole)
                .organization(org)
                .scopeType(ScopeType.ORGANIZATION)
                .branch(null)
                .build();
        assignmentRepository.save(assignment);
    }
}
