package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.exception.EmailNotVerifiedException;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorLoginRequest;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.modules.identity.dto.request.LoginRequest;
import com.empuci.school_mgt_system.modules.identity.entity.EmailVerificationToken;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceEmailGateTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final PasswordResetTokenRepository passwordResetTokenRepository = mock(PasswordResetTokenRepository.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final UserRoleAssignmentRepository assignmentRepository = mock(UserRoleAssignmentRepository.class);
    private final PermissionRepository permissionRepository = mock(PermissionRepository.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final AssignmentResourceScopeRepository scopeRepository = mock(AssignmentResourceScopeRepository.class);
    private final TwoFactorAuthService twoFactorAuthService = mock(TwoFactorAuthService.class);
    private final PortalUrlBuilder portalUrlBuilder = mock(PortalUrlBuilder.class);
    private final EmailVerificationTokenRepository tokenRepository = mock(EmailVerificationTokenRepository.class);
    private final PlatformThemeService platformThemeService = mock(PlatformThemeService.class);
    private final com.empuci.school_mgt_system.security.SecurityContextHelper securityContextHelper =
            mock(com.empuci.school_mgt_system.security.SecurityContextHelper.class);
    private final com.empuci.school_mgt_system.modules.identity.service.RoleProvisioningService roleProvisioningService =
            mock(com.empuci.school_mgt_system.modules.identity.service.RoleProvisioningService.class);
    private final com.empuci.school_mgt_system.modules.subscriptionbilling.service.TrialProvisioningService trialProvisioningService =
            mock(com.empuci.school_mgt_system.modules.subscriptionbilling.service.TrialProvisioningService.class);

    private final com.empuci.school_mgt_system.modules.admin.repository.PlanRepository planRepository =
            mock(com.empuci.school_mgt_system.modules.admin.repository.PlanRepository.class);

    private final AuthService service = new AuthService(
            userRepository, refreshTokenRepository, passwordEncoder, jwtService,
            passwordResetTokenRepository, organizationRepository, notificationService,
            assignmentRepository, permissionRepository, roleRepository, roleProvisioningService, scopeRepository,
            twoFactorAuthService, portalUrlBuilder, tokenRepository, platformThemeService,
            securityContextHelper, mock(com.empuci.school_mgt_system.common.service.AuthorizationService.class), trialProvisioningService,
            planRepository);

    private final Organization organization = Organization.builder()
            .id(UUID.randomUUID()).name("Sunrise School").slug("sunrise").build();
    private final User owner = User.builder()
            .id(UUID.randomUUID()).organization(organization).email("owner@sunrise.test")
            .passwordHash("hashed").firstName("Ada").lastName("Owner").isActive(true).build();
    private final LoginRequest request = new LoginRequest("owner@sunrise.test", "password", null);

    @BeforeEach
    void startSynchronization() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void clearSynchronization() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    private void stubCredentials() {
        when(organizationRepository.findBySlug("sunrise")).thenReturn(Optional.of(organization));
        when(userRepository.findByOrganizationIdAndEmail(organization.getId(), "owner@sunrise.test"))
                .thenReturn(Optional.of(owner));
        when(passwordEncoder.matches("password", "hashed")).thenReturn(true);
    }

    @Test
    void unverifiedSchoolOwnerCannotSignIn() {
        stubCredentials();
        when(tokenRepository.existsByUserId(owner.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.login(request, "sunrise", "JUnit"))
                .isInstanceOf(EmailNotVerifiedException.class);
    }

    @Test
    void unverifiedUserCannotSignInRegardlessOfVerificationToken() {
        stubCredentials();
        when(tokenRepository.existsByUserId(owner.getId())).thenReturn(false);

        assertThatThrownBy(() -> service.login(request, "sunrise", "JUnit"))
                .isInstanceOf(EmailNotVerifiedException.class);
    }

    @Test
    void twoFactorCompletionCannotBypassVerification() {
        when(organizationRepository.findBySlug("sunrise")).thenReturn(Optional.of(organization));
        when(twoFactorAuthService.verifyLoginChallenge(
                "challenge", "123456", organization.getId(), "1.2.3.4")).thenReturn(owner.getId());
        when(userRepository.findByOrganizationIdAndId(organization.getId(), owner.getId()))
                .thenReturn(Optional.of(owner));
        when(tokenRepository.existsByUserId(owner.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.completeTwoFactorLogin(
                "sunrise", new TwoFactorLoginRequest("challenge", "123456"), "JUnit", "1.2.3.4"))
                .isInstanceOf(EmailNotVerifiedException.class);
    }

    @Test
    void resendConsumesTheOldTokenAndDispatchesAFreshOne() {
        EmailVerificationToken oldToken = EmailVerificationToken.builder()
                .id(UUID.randomUUID()).user(owner).organization(organization)
                .tokenHash("hash:old").expiresAt(Instant.now().plusSeconds(3600)).build();
        when(organizationRepository.findBySlug("sunrise")).thenReturn(Optional.of(organization));
        when(userRepository.findByOrganizationIdAndEmail(organization.getId(), "owner@sunrise.test"))
                .thenReturn(Optional.of(owner));
        when(passwordEncoder.matches("password", "hashed")).thenReturn(true);
        when(tokenRepository.findByUserIdAndConsumedAtIsNull(owner.getId())).thenReturn(List.of(oldToken));
        when(jwtService.hashToken(anyString())).thenAnswer(invocation -> "hash:" + invocation.getArgument(0));
        when(platformThemeService.getTheme()).thenReturn(PlatformThemeService.DEFAULT_THEME);
        when(portalUrlBuilder.getVerifyEmailUrl(eq("sunrise"), anyString()))
                .thenAnswer(invocation -> "https://api.test/sunrise/api/v1/auth/verify-email?token=" + invocation.getArgument(1));
        when(portalUrlBuilder.getLoginUrl("sunrise")).thenReturn("https://portal.test/sunrise/login");

        service.resendVerificationEmail("sunrise", request);

        assertThat(oldToken.getConsumedAt()).isNotNull();
        org.mockito.ArgumentCaptor<EmailVerificationToken> captor =
                org.mockito.ArgumentCaptor.forClass(EmailVerificationToken.class);
        verify(tokenRepository).save(captor.capture());
        assertThat(captor.getValue().getTokenHash()).startsWith("hash:");
        assertThat(captor.getValue().getConsumedAt()).isNull();

        List<TransactionSynchronization> synchronizations =
                new ArrayList<>(TransactionSynchronizationManager.getSynchronizations());
        assertThat(synchronizations).hasSize(1);
        synchronizations.get(0).afterCommit();
        org.mockito.ArgumentCaptor<NotificationModel> modelCaptor =
                org.mockito.ArgumentCaptor.forClass(NotificationModel.class);
        verify(notificationService).sendEmailNotification(modelCaptor.capture(), eq(null));
        assertThat(modelCaptor.getValue().recipientEmail()).isEqualTo("owner@sunrise.test");
        assertThat(modelCaptor.getValue().context()).isEqualTo(EmailContext.SCHOOL_REGISTRATION_CONFIRMED);
        assertThat(modelCaptor.getValue().templateVariables()).containsKey("verificationUrl");
    }

    @Test
    void resendRejectsRapidRepeatedRequests() {
        EmailVerificationToken oldToken = EmailVerificationToken.builder()
                .id(UUID.randomUUID()).user(owner).organization(organization)
                .tokenHash("hash:old").expiresAt(Instant.now().plusSeconds(3600)).build();
        when(organizationRepository.findBySlug("sunrise")).thenReturn(Optional.of(organization));
        when(userRepository.findByOrganizationIdAndEmail(organization.getId(), "owner@sunrise.test"))
                .thenReturn(Optional.of(owner));
        when(passwordEncoder.matches("password", "hashed")).thenReturn(true);
        when(tokenRepository.findByUserIdAndConsumedAtIsNull(owner.getId())).thenReturn(List.of(oldToken));
        when(jwtService.hashToken(anyString())).thenAnswer(invocation -> "hash:" + invocation.getArgument(0));
        when(platformThemeService.getTheme()).thenReturn(PlatformThemeService.DEFAULT_THEME);
        when(portalUrlBuilder.getVerifyEmailUrl(eq("sunrise"), anyString()))
                .thenAnswer(invocation -> "https://api.test/sunrise/api/v1/auth/verify-email?token=" + invocation.getArgument(1));
        when(portalUrlBuilder.getLoginUrl("sunrise")).thenReturn("https://portal.test/sunrise/login");

        service.resendVerificationEmail("sunrise", request);

        assertThatThrownBy(() -> service.resendVerificationEmail("sunrise", request))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void resendCreatesFreshTokenWhenNoOutstandingTokensExist() {
        when(organizationRepository.findBySlug("sunrise")).thenReturn(Optional.of(organization));
        when(userRepository.findByOrganizationIdAndEmail(organization.getId(), "owner@sunrise.test"))
                .thenReturn(Optional.of(owner));
        when(passwordEncoder.matches("password", "hashed")).thenReturn(true);
        when(tokenRepository.findByUserIdAndConsumedAtIsNull(owner.getId())).thenReturn(List.of());
        when(jwtService.hashToken(anyString())).thenAnswer(invocation -> "hash:" + invocation.getArgument(0));
        when(platformThemeService.getTheme()).thenReturn(PlatformThemeService.DEFAULT_THEME);
        when(portalUrlBuilder.getVerifyEmailUrl(eq("sunrise"), anyString()))
                .thenAnswer(invocation -> "https://api.test/sunrise/api/v1/auth/verify-email?token=" + invocation.getArgument(1));
        when(portalUrlBuilder.getLoginUrl("sunrise")).thenReturn("https://portal.test/sunrise/login");

        service.resendVerificationEmail("sunrise", request);

        org.mockito.ArgumentCaptor<EmailVerificationToken> captor =
                org.mockito.ArgumentCaptor.forClass(EmailVerificationToken.class);
        verify(tokenRepository).save(captor.capture());
        assertThat(captor.getValue().getTokenHash()).startsWith("hash:");
        assertThat(captor.getValue().getConsumedAt()).isNull();
        assertThat(captor.getValue().getUser()).isEqualTo(owner);
        assertThat(captor.getValue().getOrganization()).isEqualTo(organization);

        List<TransactionSynchronization> synchronizations =
                new ArrayList<>(TransactionSynchronizationManager.getSynchronizations());
        assertThat(synchronizations).hasSize(1);
        synchronizations.get(0).afterCommit();
        org.mockito.ArgumentCaptor<NotificationModel> modelCaptor =
                org.mockito.ArgumentCaptor.forClass(NotificationModel.class);
        verify(notificationService).sendEmailNotification(modelCaptor.capture(), eq(null));
        assertThat(modelCaptor.getValue().recipientEmail()).isEqualTo("owner@sunrise.test");
        assertThat(modelCaptor.getValue().context()).isEqualTo(EmailContext.SCHOOL_REGISTRATION_CONFIRMED);
    }
}
