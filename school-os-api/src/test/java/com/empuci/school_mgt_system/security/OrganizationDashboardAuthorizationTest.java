package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.modules.dashboard.controller.DashboardController;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class OrganizationDashboardAuthorizationTest {

    @Test
    void organizationOverviewRequiresOrganizationScopedPermission() throws Exception {
        Method method = DashboardController.class.getMethod("organizationOverview");
        PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).contains("hasOrganizationPermission");
        assertThat(annotation.value()).contains("ORGANIZATION_DASHBOARD_VIEW");
    }
}
