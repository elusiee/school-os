package com.empuci.school_mgt_system.modules.media.controller;

import com.empuci.school_mgt_system.modules.media.dto.request.SetLogoRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class BrandingControllerAuthorizationTest {

    @Test
    void logoMutationsRequireOrganizationScopedPermission() throws NoSuchMethodException {
        assertOrganizationPermission("setLogo", SetLogoRequest.class, "BRANDING_MANAGE");
        assertOrganizationPermission("clearLogo", "BRANDING_MANAGE");
    }

    private static void assertOrganizationPermission(String methodName, String permission)
            throws NoSuchMethodException {
        assertOrganizationPermission(methodName, permission, new Class<?>[0]);
    }

    private static void assertOrganizationPermission(String methodName, Class<?> parameterType, String permission)
            throws NoSuchMethodException {
        assertOrganizationPermission(methodName, permission, new Class<?>[]{parameterType});
    }

    private static void assertOrganizationPermission(
            String methodName, String permission, Class<?>... parameterTypes) throws NoSuchMethodException {
        PreAuthorize authorization = BrandingController.class
                .getMethod(methodName, parameterTypes)
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value())
                .isEqualTo("@authorizationEvaluator.hasOrganizationPermission(authentication, '" + permission + "')");
    }
}
