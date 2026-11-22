package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorChallengeResponse;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.common.twofactor.dto.TwoFactorLoginRequest;
import com.empuci.school_mgt_system.modules.admin.dto.request.AdminLoginRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.AdminLoginResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformAdminRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformPermissionRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformPasswordResetTokenRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformRefreshTokenRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlatformRoleRepository;
import com.empuci.school_mgt_system.modules.admin.security.AdminJwtService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminAuthServiceTwoFactorLoginTest {

    private final PlatformAdminRepository platformAdminRepository =
            mock(PlatformAdminRepository.class);
    private final PlatformRoleRepository roleRepository = mock(PlatformRoleRepository.class);
    private final PlatformPermissionRepository permissionRepository =
            mock(PlatformPermissionRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final AdminJwtService adminJwtService = mock(AdminJwtService.class);
    private final PlatformRefreshTokenRepository platformRefreshTokenRepository =
            mock(PlatformRefreshTokenRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final PlatformPasswordResetTokenRepository tokenRepository =
            mock(PlatformPasswordResetTokenRepository.class);
    private final AdminTwoFactorAuthService adminTwoFactorAuthService =
            mock(AdminTwoFactorAuthService.class);
    private final PortalUrlBuilder portalUrlBuilder = mock(PortalUrlBuilder.class);

    private final AdminAuthService service = new AdminAuthService(
            platformAdminRepository,
            roleRepository,
            permissionRepository,
            passwordEncoder,
            adminJwtService,
            platformRefreshTokenRepository,
            notificationService,
            tokenRepository,
            adminTwoFactorAuthService,
            portalUrlBuilder);

    private final UUID adminId = UUID.randomUUID();
    private final PlatformAdmin admin = PlatformAdmin.builder()
            .id(adminId)
            .email("root@platform.test")
            .passwordHash("hashed")
            .firstName("Root")
            .lastName("Admin")
            .status("ACTIVE")
            .build();

    @Test
    void platformAdminLoginWithoutTwoFactorKeepsTheExistingResponseContract() {
        when(platformAdminRepository.findByEmail("root@platform.test"))
                .thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("password", "hashed")).thenReturn(true);
        when(adminTwoFactorAuthService.isEnabled(adminId)).thenReturn(false);
        when(adminJwtService.generateToken(admin)).thenReturn("admin-access");
        when(adminJwtService.generateRefreshToken(adminId)).thenReturn("admin-refresh");
        when(adminJwtService.getExpirationFromToken("admin-refresh"))
                .thenReturn(Instant.now().plusSeconds(3600));
        when(platformAdminRepository.findByIdWithAuthorization(adminId))
                .thenReturn(Optional.of(admin));
        when(platformRefreshTokenRepository.save(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Object result = service.authenticate(
                new AdminLoginRequest("root@platform.test", "password"), "JUnit");

        assertThat(result).isInstanceOf(AdminLoginResponse.class);
        AdminLoginResponse response = (AdminLoginResponse) result;
        assertThat(response.accessToken()).isEqualTo("admin-access");
        assertThat(response.refreshToken()).isEqualTo("admin-refresh");
    }

    @Test
    void platformAdminLoginWithTwoFactorReturnsOnlyAChallenge() {
        TwoFactorChallengeResponse challenge =
                new TwoFactorChallengeResponse(true, "admin-challenge", 300);
        when(platformAdminRepository.findByEmail("root@platform.test"))
                .thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("password", "hashed")).thenReturn(true);
        when(adminTwoFactorAuthService.isEnabled(adminId)).thenReturn(true);
        when(adminTwoFactorAuthService.createLoginChallenge(adminId)).thenReturn(challenge);

        Object result = service.authenticate(
                new AdminLoginRequest("root@platform.test", "password"), "JUnit");

        assertThat(result).isEqualTo(challenge);
        assertThat(result).isNotInstanceOf(AdminLoginResponse.class);
    }

    @Test
    void unknownAdminEmailReturnsUnauthorizedInsteadOfServerError() {
        when(platformAdminRepository.findByEmail("missing@platform.test"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.authenticate(
                new AdminLoginRequest("missing@platform.test", "password"), "JUnit"))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception)
                        .getStatusCode().value())
                .isEqualTo(401);
    }

    @Test
    void completingAdminTwoFactorLoginIssuesAdminSession() {
        when(adminTwoFactorAuthService.verifyLoginChallenge(
                "admin-challenge", "123456", "10.0.0.1")).thenReturn(adminId);
        when(platformAdminRepository.findById(adminId)).thenReturn(Optional.of(admin));
        when(adminJwtService.generateToken(admin)).thenReturn("admin-access");
        when(adminJwtService.generateRefreshToken(adminId)).thenReturn("admin-refresh");
        when(adminJwtService.getExpirationFromToken("admin-refresh"))
                .thenReturn(Instant.now().plusSeconds(3600));
        when(platformAdminRepository.findByIdWithAuthorization(adminId))
                .thenReturn(Optional.of(admin));
        when(platformRefreshTokenRepository.save(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AdminLoginResponse response = service.completeTwoFactorLogin(
                new TwoFactorLoginRequest("admin-challenge", "123456"),
                "JUnit",
                "10.0.0.1");

        assertThat(response.accessToken()).isEqualTo("admin-access");
        assertThat(response.user().email()).isEqualTo("root@platform.test");
        verify(platformAdminRepository).save(admin);
    }
}
