package com.empuci.school_mgt_system.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatformAuthorizationAnnotationTest {

    private static final String CONTROLLER_PACKAGE =
            "com.empuci.school_mgt_system.modules.admin.controller.";

    @Test
    void everyPlatformManagementHandlerHasExplicitAuthorization() throws Exception {
        assertControllerMethods("PlatformImpersonationController", "IMPERSONATION_USE");
        assertControllerMethods("PlatformAdminManagerController", "ADMIN_");
        assertControllerMethods("PlatformOrganizationManagerController", "ORGANIZATION_");
        assertControllerMethods("PlatformPaymentManagerController", "PAYMENT_");
        assertControllerMethods("PlatformCreditManagerController", "PAYMENT_");
        assertControllerMethods("PlatformFeatureFlagController", "FEATURE_FLAG_");
        assertControllerMethods("PlatformUserManagerController", "USER_");
        assertControllerMethods("PlatformDashboardController", "DASHBOARD_VIEW");
        assertControllerMethods("PlatformPlanManagerController", "PLAN_");
        assertControllerMethods("PlatformBranchManagerController", "ORGANIZATION_VIEW");
        assertControllerMethods("PlatformJobManagerController", "JOB_");
        assertControllerMethods("PlatformSubscriptionManagerController", "SUBSCRIPTION_");
        assertControllerMethods("PlatformAuditLogController", "AUDIT_LOG_VIEW");
        assertControllerMethods("PlatformSystemHealthController", "SYSTEM_VIEW");
        assertControllerMethods("PlatformUsageAnalyticsController", "USAGE_VIEW");
        assertControllerMethods("PlatformNotificationEngineController", "NOTIFICATION_MANAGE");
        assertControllerMethods("PlatformDocsController", "PLATFORM_DOCS_");
    }

    private void assertControllerMethods(String simpleName, String expectedAuthorityPrefix) throws Exception {
        Class<?> controller = Class.forName(CONTROLLER_PACKAGE + simpleName);
        for (Method method : controller.getDeclaredMethods()) {
            PreAuthorize authorization = method.getAnnotation(PreAuthorize.class);
            assertTrue(authorization != null,
                    () -> simpleName + "." + method.getName() + " has no @PreAuthorize annotation");
            assertTrue(authorization.value().contains(expectedAuthorityPrefix),
                    () -> simpleName + "." + method.getName() + " uses unexpected authorization: "
                            + authorization.value());
        }
    }
}
