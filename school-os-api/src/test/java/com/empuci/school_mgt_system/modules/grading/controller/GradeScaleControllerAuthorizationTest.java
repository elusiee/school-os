package com.empuci.school_mgt_system.modules.grading.controller;

import com.empuci.school_mgt_system.modules.grading.dto.request.GradeScaleRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class GradeScaleControllerAuthorizationTest {

    @Test
    void organizationWideGradeScaleMutationsRequireOrganizationScope() throws NoSuchMethodException {
        assertOrganizationPermission("create", GradeScaleRequest.class);
        assertOrganizationPermission("update", UUID.class, GradeScaleRequest.class);
        assertOrganizationPermission("delete", UUID.class);
    }

    private static void assertOrganizationPermission(String methodName, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        PreAuthorize authorization = GradeScaleController.class
                .getMethod(methodName, parameterTypes)
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value())
                .isEqualTo("@authorizationEvaluator.hasOrganizationPermission(authentication, 'GRADE_SCALE_MANAGE')");
    }
}
