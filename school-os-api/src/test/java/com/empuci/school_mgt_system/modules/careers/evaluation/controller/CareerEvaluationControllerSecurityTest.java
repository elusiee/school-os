package com.empuci.school_mgt_system.modules.careers.evaluation.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CareerEvaluationControllerSecurityTest {

    @Test
    void summaryEndpointAllowsOnlyEvalViewAndEvalSubmit() throws Exception {
        Method method = CareerEvaluationController.class.getMethod("summary", java.util.UUID.class);
        GetMapping gm = method.getAnnotation(GetMapping.class);
        assertNotNull(gm);
        PreAuthorize pre = method.getAnnotation(PreAuthorize.class);
        assertNotNull(pre, "summary must have @PreAuthorize");
        String expr = pre.value();
        assertTrue(expr.contains("'CAREER_EVALUATION_VIEW'"), expr);
        assertTrue(expr.contains("'CAREER_EVALUATION_SUBMIT'"), expr);
        assertFalse(expr.contains("CAREER_INTERVIEW_MANAGE"), "summary must not allow CAREER_INTERVIEW_MANAGE alone");
    }

    @Test
    void templateManagementEndpointsRequireOrganizationScopedPermission() throws Exception {
        List<Method> methods = List.of(
                CareerEvaluationController.class.getMethod("listTemplates"),
                CareerEvaluationController.class.getMethod("createTemplate",
                        com.empuci.school_mgt_system.modules.careers.evaluation.dto.EvaluationTemplateCreateRequest.class),
                CareerEvaluationController.class.getMethod("createVersion", java.util.UUID.class,
                        com.empuci.school_mgt_system.modules.careers.evaluation.dto.EvaluationTemplateVersionCreateRequest.class)
        );
        for (Method method : methods) {
            PreAuthorize authorization = method.getAnnotation(PreAuthorize.class);
            assertNotNull(authorization);
            assertEquals("@authorizationEvaluator.hasOrganizationPermission(authentication, 'CAREER_EVALUATION_TEMPLATE_MANAGE')",
                    authorization.value());
        }
    }

    @Test
    void interviewTemplateAssignmentUsesBranchAwarePermission() throws Exception {
        Method method = CareerEvaluationController.class.getMethod("assignTemplate", java.util.UUID.class,
                com.empuci.school_mgt_system.modules.careers.evaluation.dto.EvaluationAssignmentRequest.class);
        PreAuthorize authorization = method.getAnnotation(PreAuthorize.class);

        assertNotNull(authorization);
        assertEquals("@authorizationEvaluator.hasPermission(authentication, 'CAREER_EVALUATION_TEMPLATE_MANAGE')",
                authorization.value());
    }
}
