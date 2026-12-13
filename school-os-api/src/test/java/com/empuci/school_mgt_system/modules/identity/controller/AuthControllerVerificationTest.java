package com.empuci.school_mgt_system.modules.identity.controller;

import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPreloaderResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformThemeResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformPreloaderService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSettingManagerService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformThemeService;
import com.empuci.school_mgt_system.modules.identity.dto.response.PublicConfigResponse;
import com.empuci.school_mgt_system.modules.identity.dto.response.SchoolPreloaderConfigResponse;
import com.empuci.school_mgt_system.modules.identity.service.AuthService;
import com.empuci.school_mgt_system.modules.organization.service.OrganizationQueryService;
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
    private final PlatformSettingManagerService settingService = mock(PlatformSettingManagerService.class);
    private final PlatformThemeService platformThemeService = mock(PlatformThemeService.class);
    private final PlatformPreloaderService platformPreloaderService = mock(PlatformPreloaderService.class);
    private final OrganizationQueryService organizationQueryService = mock(OrganizationQueryService.class);

    private final AuthController controller = new AuthController(
            authService,
            mock(AuthorizationService.class),
            mock(SecurityContextHelper.class),
            mock(RecaptchaService.class),
            settingService,
            platformThemeService,
            platformPreloaderService,
            organizationQueryService,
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

    @Test
    void publicConfigOmitsSchoolPreloaderOnRootAndResolvesForMatchingSlugOnly() {
        when(settingService.loadRecaptchaConfig()).thenReturn(new PlatformSettingManagerService.RecaptchaConfig(false, "", "", 0.5));
        when(platformThemeService.getTheme()).thenReturn(PlatformThemeService.DEFAULT_THEME);
        PlatformPreloaderResponse platformPreloader = PlatformPreloaderService.DEFAULT_PRELOADER;
        when(platformPreloaderService.getPreloader()).thenReturn(platformPreloader);
        SchoolPreloaderConfigResponse sunrisePreloader = new SchoolPreloaderConfigResponse(
                "CUSTOM", "Sunrise Portal", "Opening", "RING", "#1e3a8a", false, true, true, null, "Sunrise Academy");
        when(organizationQueryService.getPublicPreloaderBySlug("sunrise")).thenReturn(sunrisePreloader);

        PublicConfigResponse rootConfig = controller.getConfig(null);
        assertThat(rootConfig.preloader()).isEqualTo(platformPreloader);
        assertThat(rootConfig.schoolPreloader()).isNull();

        PublicConfigResponse schoolConfig = controller.getConfig("Sunrise");
        assertThat(schoolConfig.preloader()).isEqualTo(platformPreloader);
        assertThat(schoolConfig.schoolPreloader()).isEqualTo(sunrisePreloader);
    }
}
