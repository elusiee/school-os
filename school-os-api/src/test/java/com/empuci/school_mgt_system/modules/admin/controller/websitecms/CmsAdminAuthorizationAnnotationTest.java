package com.empuci.school_mgt_system.modules.admin.controller.websitecms;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies every CMS admin handler has an explicit @PreAuthorize annotation.
 * No CMS handler may fall back to chain-only authentication.
 */
class CmsAdminAuthorizationAnnotationTest {

    private static final String CONTROLLER_PACKAGE =
            "com.empuci.school_mgt_system.modules.admin.controller.websitecms.";

    @Test
    void everyCmsAdminHandlerHasExplicitAuthorization() throws Exception {
        assertControllerMethods("CmsAdminController", "CMS_");
    }

    private void assertControllerMethods(String simpleName, String expectedAuthorityPrefix) throws Exception {
        Class<?> controller = Class.forName(CONTROLLER_PACKAGE + simpleName);
        for (Method method : controller.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers())) {
                continue;
            }
            org.springframework.security.access.prepost.PreAuthorize authorization =
                    method.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class);
            assertTrue(authorization != null,
                    () -> simpleName + "." + method.getName() + " has no @PreAuthorize annotation");
            assertTrue(authorization.value().contains(expectedAuthorityPrefix),
                    () -> simpleName + "." + method.getName() + " uses unexpected authorization: "
                            + authorization.value());
        }
    }
}