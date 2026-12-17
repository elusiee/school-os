package com.empuci.school_mgt_system.modules.legal.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class LegalControllerSecurityTest {

    @Test
    void acceptanceHistoryRequiresOrganizationScopedPermission() throws NoSuchMethodException {
        PreAuthorize authorization = LegalController.class
                .getMethod("history", org.springframework.data.domain.Pageable.class)
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value())
                .isEqualTo("@authorizationEvaluator.hasOrganizationPermission(authentication, 'LEGAL_VIEW')");
    }
}
