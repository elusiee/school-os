package com.empuci.school_mgt_system.modules.gate.controller;

import com.empuci.school_mgt_system.modules.gate.dto.request.StudentIdCardConfigRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class StudentIdCardControllerAuthorizationTest {

    @Test
    void schoolWideTemplateMutationRequiresOrganizationScopedPermission() throws NoSuchMethodException {
        PreAuthorize authorization = StudentIdCardController.class
                .getMethod("updateConfig", StudentIdCardConfigRequest.class)
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo(
                "@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')");
    }
}
