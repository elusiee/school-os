package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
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
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailVerificationTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final EmailVerificationTokenRepository tokenRepository = mock(EmailVerificationTokenRepository.class);

    private final com.empuci.school_mgt_system.modules.admin.repository.PlanRepository planRepository =
            mock(com.empuci.school_mgt_system.modules.admin.repository.PlanRepository.class);
    private final com.empuci.school_mgt_system.security.SecurityContextHelper securityContextHelper =
            mock(com.empuci.school_mgt_system.security.SecurityContextHelper.class);
    private final com.empuci.school_mgt_system.modules.identity.service.RoleProvisioningService roleProvisioningService =
            mock(com.empuci.school_mgt_system.modules.identity.service.RoleProvisioningService.class);

    private final AuthService service = new AuthService(
            userRepository,
            mock(RefreshTokenRepository.class),
            mock(PasswordEncoder.class),
            jwtService,
            mock(PasswordResetTokenRepository.class),
            organizationRepository,
            mock(NotificationService.class),
            mock(UserRoleAssignmentRepository.class),
            mock(PermissionRepository.class),
            mock(RoleRepository.class),
            roleProvisioningService,
            mock(AssignmentResourceScopeRepository.class),
            mock(TwoFactorAuthService.class),
            mock(PortalUrlBuilder.class),
            tokenRepository,
            mock(PlatformThemeService.class),
            securityContextHelper,
            mock(com.empuci.school_mgt_system.common.service.AuthorizationService.class),
            mock(com.empuci.school_mgt_system.modules.subscriptionbilling.service.TrialProvisioningService.class),
            planRepository);

    private final Organization organization = Organization.builder()
            .id(UUID.randomUUID())
            .name("Sunrise School")
            .slug("sunrise")
            .build();
    private final User user = User.builder()
            .id(UUID.randomUUID())
            .organization(organization)
            .email("owner@sunrise.test")
            .passwordHash("hashed")
            .firstName("Ada")
            .lastName("Owner")
            .build();

    private EmailVerificationToken unconsumedToken(Instant expiresAt) {
        return EmailVerificationToken.builder()
                .id(UUID.randomUUID())
                .tokenHash("stored-hash")
                .user(user)
                .organization(organization)
                .expiresAt(expiresAt)
                .build();
    }

    private void stubLookup(EmailVerificationToken token) {
        when(organizationRepository.findBySlug("sunrise")).thenReturn(Optional.of(organization));
        when(jwtService.hashToken("raw-token")).thenReturn("stored-hash");
        when(tokenRepository.findByOrganizationIdAndTokenHashAndConsumedAtIsNull(
                organization.getId(), "stored-hash")).thenReturn(Optional.of(token));
    }

    @Test
    void verifyConsumesTokenAndStampsUser() {
        EmailVerificationToken token = unconsumedToken(Instant.now().plusSeconds(3600));
        stubLookup(token);

        assertThat(service.verifyEmail("SUNRISE", "raw-token")).isTrue();

        assertThat(user.getEmailVerifiedAt()).isNotNull();
        assertThat(token.getConsumedAt()).isNotNull();
        verify(userRepository).save(user);
        verify(tokenRepository).save(token);
    }

    @Test
    void reusedTokenFailsWithBadRequest() {
        EmailVerificationToken token = unconsumedToken(Instant.now().plusSeconds(3600));
        stubLookup(token);
        service.verifyEmail("sunrise", "raw-token");

        // A consumed token is no longer returned by the repository query.
        when(tokenRepository.findByOrganizationIdAndTokenHashAndConsumedAtIsNull(
                organization.getId(), "stored-hash")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verifyEmail("sunrise", "raw-token"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void expiredTokenFailsWithBadRequestAndIsNotConsumed() {
        EmailVerificationToken token = unconsumedToken(Instant.now().minusSeconds(1));
        stubLookup(token);

        assertThatThrownBy(() -> service.verifyEmail("sunrise", "raw-token"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThat(token.getConsumedAt()).isNull();
        assertThat(user.getEmailVerifiedAt()).isNull();
    }
}
