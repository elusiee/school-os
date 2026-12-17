package com.empuci.school_mgt_system.modules.reportcarddesigner.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class ReportCardAssignmentControllerSecurityTest {

    @Test
    void assignmentListingRequiresOrganizationScopedPermission() throws NoSuchMethodException {
        PreAuthorize authorization = ReportCardAssignmentController.class
                .getMethod("list")
                .getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo(
                "@authorizationEvaluator.hasOrganizationPermission(authentication, 'REPORT_CARD_TEMPLATE_VIEW')"
                        + " || @authorizationEvaluator.hasOrganizationPermission(authentication, 'RESULT_VIEW')");
    }
}
