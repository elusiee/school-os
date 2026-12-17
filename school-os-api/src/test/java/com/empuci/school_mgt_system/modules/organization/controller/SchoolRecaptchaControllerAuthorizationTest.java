package com.empuci.school_mgt_system.modules.organization.controller;

import com.empuci.school_mgt_system.modules.organization.dto.request.SchoolRecaptchaUpdateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class SchoolRecaptchaControllerAuthorizationTest {

    @Test
    void organizationWideRecaptchaMutationRequiresOrganizationScopedPermission() throws NoSuchMethodException {
        PreAuthorize authorization = OrganizationController.class
                .getMethod("updateRecaptchaSettings", SchoolRecaptchaUpdateRequest.class)
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo(
                "@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')");
    }
}
