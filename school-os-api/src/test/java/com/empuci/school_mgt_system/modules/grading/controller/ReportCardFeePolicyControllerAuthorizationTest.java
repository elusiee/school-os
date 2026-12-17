package com.empuci.school_mgt_system.modules.grading.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class ReportCardFeePolicyControllerAuthorizationTest {

    @Test
    void schoolWidePolicyReadRequiresOwnerOrOrganizationScopedPermission() throws NoSuchMethodException {
        PreAuthorize authorization = ReportCardFeePolicyController.class
                .getMethod("getPolicy")
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo(
                "@authorizationEvaluator.hasSchoolOwnerRole(authentication) || "
                        + "@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_VIEW')");
    }
}
