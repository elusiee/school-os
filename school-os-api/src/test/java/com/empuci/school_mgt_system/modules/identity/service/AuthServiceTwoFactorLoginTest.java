package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorChallengeResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorLoginRequest;
import com.empuci.school_mgt_system.modules.identity.dto.request.LoginRequest;
import com.empuci.school_mgt_system.modules.identity.dto.response.LoginResponse;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.AssignmentResourceScopeRepository;
import com.empuci.school_mgt_system.modules.identity.repository.EmailVerificationTokenRepository;
import com.empuci.school_mgt_system.modules.identity.repository.PasswordResetTokenRepository;
import com.empuci.school_mgt_system.modules.identity.repository.PermissionRepository;
import com.empuci.school_mgt_system.modules.identity.repository.RefreshTokenRepository;
import com.empuci.school_mgt_system.modules.identity.repository.RoleRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRoleAssignmentRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTwoFactorLoginTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final PasswordResetTokenRepository tokenRepository = mock(PasswordResetTokenRepository.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final UserRoleAssignmentRepository assignmentRepository =
            mock(UserRoleAssignmentRepository.class);
    private final PermissionRepository permissionRepository = mock(PermissionRepository.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final AssignmentResourceScopeRepository assignmentResourceScopeRepository =
            mock(AssignmentResourceScopeRepository.class);
    private final TwoFactorAuthService twoFactorAuthService = mock(TwoFactorAuthService.class);
    private final PortalUrlBuilder portalUrlBuilder = mock(PortalUrlBuilder.class);
    private final EmailVerificationTokenRepository emailVerificationTokenRepository =
            mock(EmailVerificationTokenRepository.class);
    private final PlatformThemeService platformThemeService = mock(PlatformThemeService.class);
    private final com.empuci.school_mgt_system.security.SecurityContextHelper securityContextHelper =
            mock(com.empuci.school_mgt_system.security.SecurityContextHelper.class);
    private final com.empuci.school_mgt_system.modules.identity.service.RoleProvisioningService roleProvisioningService =
            mock(com.empuci.school_mgt_system.modules.identity.service.RoleProvisioningService.class);
    private final com.empuci.school_mgt_system.modules.subscriptionbilling.service.TrialProvisioningService trialProvisioningService =
            mock(com.empuci.school_mgt_system.modules.subscriptionbilling.service.TrialProvisioningService.class);

    private final com.empuci.school_mgt_system.modules.admin.repository.PlanRepository planRepository =
            mock(com.empuci.school_mgt_system.modules.admin.repository.PlanRepository.class);
    private final com.empuci.school_mgt_system.common.service.AuthorizationService authorizationService =
            mock(com.empuci.school_mgt_system.common.service.AuthorizationService.class);

    private final AuthService service = new AuthService(
            userRepository,
            refreshTokenRepository,
            passwordEncoder,
            jwtService,
            tokenRepository,
            organizationRepository,
            notificationService,
            assignmentRepository,
            permissionRepository,
            roleRepository,
            roleProvisioningService,
            assignmentResourceScopeRepository,
            twoFactorAuthService,
            portalUrlBuilder,
            emailVerificationTokenRepository,
            platformThemeService,
            securityContextHelper,
            authorizationService,
            trialProvisioningService,
            planRepository);

    @BeforeEach
    void setUp() {
        when(authorizationService.getAuthorization(any(), any()))
                .thenReturn(new com.empuci.school_mgt_system.modules.identity.dto.response.AuthorizationResponse(
                        UUID.randomUUID(), UUID.randomUUID(), List.of(), List.of()));
    }

    private final UUID userId = UUID.randomUUID();
    private final Organization organization = Organization.builder()
            .id(UUID.randomUUID())
            .name("Sunrise School")
            .slug("sunrise")
            .build();
    private final User user = User.builder()
            .id(userId)
            .organization(organization)
            .email("teacher@sunrise.test")
            .passwordHash("hashed")
            .firstName("Tara")
            .lastName("Teacher")
            .isActive(true)
            .emailVerifiedAt(Instant.now())
            .build();

    @Test
    void passwordLoginWithoutTwoFactorKeepsTheExistingResponseContract() {
        when(organizationRepository.findBySlug("sunrise")).thenReturn(Optional.of(organization));
        when(userRepository.findByOrganizationIdAndEmail(organization.getId(), "teacher@sunrise.test"))
                .thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", "hashed")).thenReturn(true);
        when(twoFactorAuthService.isEnabled(userId, organization.getId())).thenReturn(false);
        when(jwtService.generateToken(user, organization)).thenReturn("access-token");
        when(jwtService.generateRefreshToken(userId)).thenReturn("refresh-token");
        when(jwtService.getExpirationFromToken("refresh-token"))
                .thenReturn(Instant.now().plusSeconds(3600));
        when(assignmentRepository.findAllAuthorizationAssignments(userId, organization.getId()))
                .thenReturn(List.of());

        Object result = service.login(
                new LoginRequest("teacher@sunrise.test", "password", null), "sunrise", "JUnit");

        assertThat(result).isInstanceOf(LoginResponse.class);
        LoginResponse response = (LoginResponse) result;
        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isEqualTo("refresh-token");
        assertThat(response.user().id()).isEqualTo(userId);
        assertThat(response.user().organizationId()).isEqualTo(organization.getId());
        verify(refreshTokenRepository).save(any());
    }

    @Test
    void passwordLoginWithTwoFactorReturnsOnlyAChallenge() {
        TwoFactorChallengeResponse challenge =
                new TwoFactorChallengeResponse(true, "opaque-challenge", 300);
        when(organizationRepository.findBySlug("sunrise")).thenReturn(Optional.of(organization));
        when(userRepository.findByOrganizationIdAndEmail(organization.getId(), "teacher@sunrise.test"))
                .thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", "hashed")).thenReturn(true);
        when(twoFactorAuthService.isEnabled(userId, organization.getId())).thenReturn(true);
        when(twoFactorAuthService.createLoginChallenge(userId, organization.getId()))
                .thenReturn(challenge);

        Object result = service.login(
                new LoginRequest("teacher@sunrise.test", "password", null), "sunrise", "JUnit");

        assertThat(result).isEqualTo(challenge);
        assertThat(result).isNotInstanceOf(LoginResponse.class);
    }

    @Test
    void completingTwoFactorLoginIssuesTheSameSessionPayload() {
        UUID challengeUser = userId;
        when(organizationRepository.findBySlug("sunrise")).thenReturn(Optional.of(organization));
        when(twoFactorAuthService.verifyLoginChallenge(
                "opaque-challenge", "123456", organization.getId(), "1.2.3.4"))
                .thenReturn(challengeUser);
        when(userRepository.findByOrganizationIdAndId(organization.getId(), challengeUser))
                .thenReturn(Optional.of(user));
        when(jwtService.generateToken(user, organization)).thenReturn("access-token");
        when(jwtService.generateRefreshToken(challengeUser)).thenReturn("refresh-token");
        when(jwtService.getExpirationFromToken("refresh-token"))
                .thenReturn(Instant.now().plusSeconds(3600));
        when(assignmentRepository.findAllAuthorizationAssignments(challengeUser, organization.getId()))
                .thenReturn(List.of());

        LoginResponse response = service.completeTwoFactorLogin(
                "sunrise",
                new TwoFactorLoginRequest("opaque-challenge", "123456"),
                "JUnit",
                "1.2.3.4");

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isEqualTo("refresh-token");
        assertThat(response.user().email()).isEqualTo("teacher@sunrise.test");
    }
}
