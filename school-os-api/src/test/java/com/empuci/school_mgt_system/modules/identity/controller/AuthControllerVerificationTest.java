package com.empuci.school_mgt_system.modules.identity.controller;

import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSettingManagerService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.modules.identity.service.AuthService;
import com.empuci.school_mgt_system.security.RecaptchaService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthControllerVerificationTest {

    private final AuthService authService = mock(AuthService.class);
    private final PortalUrlBuilder portalUrlBuilder = mock(PortalUrlBuilder.class);

    private final AuthController controller = new AuthController(
            authService,
            mock(AuthorizationService.class),
            mock(SecurityContextHelper.class),
            mock(RecaptchaService.class),
            mock(PlatformSettingManagerService.class),
            mock(PlatformThemeService.class),
            portalUrlBuilder);

    @Test
    void successfulVerificationRedirectsToTheAbsoluteSchoolLoginUrl() {
        when(portalUrlBuilder.getLoginUrl("sunrise"))
                .thenReturn("https://portal.test/sunrise/login");

        ResponseEntity<Void> response = controller.verifyEmail("sunrise", "raw-token");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation())
                .hasToString("https://portal.test/sunrise/login?verified=1");
    }

    @Test
    void failedVerificationRedirectsWithExpiredHint() {
        when(portalUrlBuilder.getLoginUrl("sunrise"))
                .thenReturn("https://portal.test/sunrise/login");
        when(authService.verifyEmail("sunrise", "bad-token"))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired verification link"));

        ResponseEntity<Void> response = controller.verifyEmail("sunrise", "bad-token");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation())
                .hasToString("https://portal.test/sunrise/login?verify=expired");
    }
}
