package com.empuci.school_mgt_system.modules.tenantlifecycle.controller;

import com.empuci.school_mgt_system.modules.tenantlifecycle.dto.TenantDeletionRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TenantLifecycleControllerAuthorizationTest {

    @Test
    void tenantExportsAndDeletionRequireOrganizationScopedPermissions() throws NoSuchMethodException {
        assertOrganizationPermission("listExports", "SCHOOL_EXPORT");
        assertOrganizationPermission("requestExport", "SCHOOL_EXPORT", Authentication.class);
        assertOrganizationPermission("download", "SCHOOL_EXPORT", UUID.class, Authentication.class);
        assertOrganizationPermission("requestDeletion", "SCHOOL_DELETE",
                TenantDeletionRequest.class, Authentication.class, HttpServletRequest.class);
        assertOrganizationPermission("cancelDeletion", "SCHOOL_DELETE",
                Authentication.class, HttpServletRequest.class);
    }

    private static void assertOrganizationPermission(
            String methodName, String permission, Class<?>... parameterTypes) throws NoSuchMethodException {
        PreAuthorize authorization = TenantLifecycleController.class
                .getMethod(methodName, parameterTypes)
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value())
                .isEqualTo("@authorizationEvaluator.hasOrganizationPermission(authentication, '" + permission + "')");
    }
}
