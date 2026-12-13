package com.empuci.school_mgt_system.modules.identity.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.dto.response.AuthorizationResponse;
import com.empuci.school_mgt_system.modules.identity.repository.*;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.security.JwtService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.TrialProvisioningService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AuthServiceAuthorizationDelegationTest {

    @Test
    void getAuthorizationDelegatesToCommonAuthorizationService() {
        AuthorizationService authorizationService = mock(AuthorizationService.class);
        AuthService service = new AuthService(
                mock(UserRepository.class), mock(RefreshTokenRepository.class), mock(PasswordEncoder.class),
                mock(JwtService.class), mock(PasswordResetTokenRepository.class), mock(OrganizationRepository.class),
                mock(NotificationService.class), mock(UserRoleAssignmentRepository.class), mock(PermissionRepository.class),
                mock(RoleRepository.class), mock(RoleProvisioningService.class), mock(AssignmentResourceScopeRepository.class),
                mock(TwoFactorAuthService.class), mock(PortalUrlBuilder.class), mock(EmailVerificationTokenRepository.class),
                mock(PlatformThemeService.class), mock(SecurityContextHelper.class), authorizationService,
                mock(TrialProvisioningService.class), mock(PlanRepository.class));

        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        AuthorizationResponse expected = new AuthorizationResponse(userId, orgId, List.of(), List.of());
        when(authorizationService.getAuthorization(userId, orgId)).thenReturn(expected);

        AuthorizationResponse actual = service.getAuthorization(userId, orgId);

        assertThat(actual).isSameAs(expected);
        verify(authorizationService).getAuthorization(userId, orgId);
        verifyNoMoreInteractions(authorizationService);
    }
}
