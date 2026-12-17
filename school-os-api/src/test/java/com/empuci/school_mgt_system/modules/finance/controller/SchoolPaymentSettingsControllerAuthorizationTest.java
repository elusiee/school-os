package com.empuci.school_mgt_system.modules.finance.controller;

import com.empuci.school_mgt_system.modules.finance.dto.request.SchoolCurrencyRequest;
import com.empuci.school_mgt_system.modules.finance.dto.request.SchoolPaymentSettingsRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class SchoolPaymentSettingsControllerAuthorizationTest {

    @Test
    void schoolWideSettingsRequireOrganizationScopedPermission() throws NoSuchMethodException {
        assertOrganizationPermission("get", "SCHOOL_SETTINGS_UPDATE");
        assertOrganizationPermission("save", "SCHOOL_SETTINGS_UPDATE", SchoolPaymentSettingsRequest.class);
        assertOrganizationPermission("currency", "SCHOOL_SETTINGS_UPDATE");
        assertOrganizationPermission("saveCurrency", "SCHOOL_SETTINGS_UPDATE", SchoolCurrencyRequest.class);
    }

    private static void assertOrganizationPermission(String methodName, String permission, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        PreAuthorize authorization = SchoolPaymentSettingsController.class
                .getMethod(methodName, parameterTypes)
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value())
                .isEqualTo("@authorizationEvaluator.hasOrganizationPermission(authentication, '" + permission + "')");
    }
}
