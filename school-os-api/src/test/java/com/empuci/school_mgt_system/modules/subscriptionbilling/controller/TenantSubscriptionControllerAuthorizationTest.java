package com.empuci.school_mgt_system.modules.subscriptionbilling.controller;

import com.empuci.school_mgt_system.modules.subscriptionbilling.dto.TenantCheckoutRequest;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class TenantSubscriptionControllerAuthorizationTest {

    @Test
    void paymentHistoryRequiresOrganizationScopedSettingsView() throws NoSuchMethodException {
        PreAuthorize authorization = TenantSubscriptionController.class
                .getMethod("payments")
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value())
                .isEqualTo("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_VIEW')");
    }

    @Test
    void paymentVerificationRequiresOrganizationScopedSettingsUpdate() throws NoSuchMethodException {
        PreAuthorize authorization = TenantSubscriptionController.class
                .getMethod("verifyPayment", String.class)
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value())
                .isEqualTo("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')");
    }

    @Test
    void checkoutRequiresOrganizationScopedSettingsPermission() throws NoSuchMethodException {
        PreAuthorize authorization = TenantSubscriptionController.class
                .getMethod("checkout", TenantCheckoutRequest.class)
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value())
                .isEqualTo("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')");
    }
}
