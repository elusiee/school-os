package com.empuci.school_mgt_system.modules.careers.evaluation.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;

import java.lang.reflect.Method;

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
}
