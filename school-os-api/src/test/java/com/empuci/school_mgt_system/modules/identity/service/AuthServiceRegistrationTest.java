package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.modules.identity.dto.request.OrganizationRegistrationRequest;
import com.empuci.school_mgt_system.modules.identity.entity.EmailVerificationToken;
import com.empuci.school_mgt_system.modules.identity.entity.Role;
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
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceRegistrationTest {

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
    private final EmailVerificationTokenRepository emailVerificationTokenRepository =
            mock(EmailVerificationTokenRepository.class);
    private final PlatformThemeService platformThemeService = mock(PlatformThemeService.class);
    private final com.empuci.school_mgt_system.modules.subscriptionbilling.service.TrialProvisioningService trialProvisioningService =
            mock(com.empuci.school_mgt_system.modules.subscriptionbilling.service.TrialProvisioningService.class);

    private final com.empuci.school_mgt_system.modules.admin.repository.PlanRepository planRepository =
            mock(com.empuci.school_mgt_system.modules.admin.repository.PlanRepository.class);
    private final com.empuci.school_mgt_system.security.SecurityContextHelper securityContextHelper =
            mock(com.empuci.school_mgt_system.security.SecurityContextHelper.class);
    private final com.empuci.school_mgt_system.modules.identity.service.RoleProvisioningService roleProvisioningService =
            mock(com.empuci.school_mgt_system.modules.identity.service.RoleProvisioningService.class);

    private final AuthService service = new AuthService(
            userRepository,
            refreshTokenRepository,
            passwordEncoder,
            jwtService,
            passwordResetTokenRepository,
            organizationRepository,
            notificationService,
            assignmentRepository,
            permissionRepository,
            roleRepository,
            roleProvisioningService,
            scopeRepository,
            twoFactorAuthService,
            portalUrlBuilder,
            emailVerificationTokenRepository,
            platformThemeService,
            securityContextHelper,
            mock(com.empuci.school_mgt_system.common.service.AuthorizationService.class),
            trialProvisioningService,
            planRepository);

    private final OrganizationRegistrationRequest request = new OrganizationRegistrationRequest(
            "Sunrise", "Sunrise School", "1 Main Street", "555-0100",
            "office@sunrise.test", "owner@sunrise.test", "password123",
            "Ada", "Owner", null, null, "recaptcha-token", null);

    @BeforeEach
    void startSynchronization() {
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void clearSynchronization() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void registrationStoresOneHashedTokenAndDispatchesEmailAfterCommit() {
        when(organizationRepository.findBySlug("sunrise")).thenReturn(Optional.empty());
        when(organizationRepository.save(any(Organization.class))).thenAnswer(invocation -> {
            Organization organization = invocation.getArgument(0);
            organization.setId(UUID.randomUUID());
            return organization;
        });
        when(passwordEncoder.encode("password123")).thenReturn("hashed-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            if (user.getId() == null) {
                user.setId(UUID.randomUUID());
            }
            return user;
        });
        when(roleRepository.save(any(Role.class))).thenAnswer(invocation -> {
            Role role = invocation.getArgument(0);
            if (role.getId() == null) {
                role.setId(UUID.randomUUID());
            }
            return role;
        });
        Role ownerRoleStub = Role.builder().id(UUID.randomUUID()).name("SCHOOL_OWNER").build();
        Role parentRoleStub = Role.builder().id(UUID.randomUUID()).name("PARENT").build();
        when(roleProvisioningService.createSchoolOwnerRole(any(Organization.class))).thenReturn(ownerRoleStub);
        when(roleProvisioningService.ensureParentRole(any(Organization.class))).thenReturn(parentRoleStub);
        when(permissionRepository.findAll()).thenReturn(List.of());
        when(assignmentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(jwtService.hashToken(anyString()))
                .thenAnswer(invocation -> "hash:" + invocation.getArgument(0));
        when(platformThemeService.getTheme()).thenReturn(PlatformThemeService.DEFAULT_THEME);
        when(portalUrlBuilder.getVerifyEmailUrl(eq("sunrise"), anyString()))
                .thenAnswer(invocation -> "https://api.test/sunrise/api/v1/auth/verify-email?token=" + invocation.getArgument(1));
        when(portalUrlBuilder.getLoginUrl("sunrise")).thenReturn("https://portal.test/sunrise/login");

        service.registerOrganization(request);

        ArgumentCaptor<EmailVerificationToken> tokenCaptor =
                ArgumentCaptor.forClass(EmailVerificationToken.class);
        verify(emailVerificationTokenRepository, times(1)).save(tokenCaptor.capture());
        verify(roleProvisioningService).ensureTeacherRole(any(Organization.class));
        EmailVerificationToken savedToken = tokenCaptor.getValue();
        assertThat(savedToken.getTokenHash()).startsWith("hash:");
        assertThat(savedToken.getConsumedAt()).isNull();
        assertThat(savedToken.getExpiresAt()).isAfter(Instant.now().plus(Duration.ofHours(23)));

        List<TransactionSynchronization> synchronizations =
                new ArrayList<>(TransactionSynchronizationManager.getSynchronizations());
        assertThat(synchronizations).hasSize(1);
        verify(notificationService, never()).sendEmailNotification(any(), any());

        synchronizations.get(0).afterCommit();

        ArgumentCaptor<NotificationModel> modelCaptor = ArgumentCaptor.forClass(NotificationModel.class);
        verify(notificationService).sendEmailNotification(modelCaptor.capture(), eq("office@sunrise.test"));
        assertThat(modelCaptor.getValue().recipientEmail()).isEqualTo("owner@sunrise.test");
        assertThat(modelCaptor.getValue().context()).isEqualTo(EmailContext.SCHOOL_REGISTRATION_CONFIRMED);
        assertThat(modelCaptor.getValue().templateVariables())
                .containsEntry("productName", PlatformThemeService.DEFAULT_THEME.productName())
                .containsEntry("schoolSlug", "sunrise")
                .containsEntry("firstName", "Ada")
                .containsEntry("expiryHours", 24)
                .containsKey("verificationUrl")
                .containsKey("loginUrl");
    }
}
