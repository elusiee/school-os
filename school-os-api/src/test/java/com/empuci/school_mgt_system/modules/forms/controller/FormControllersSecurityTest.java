package com.empuci.school_mgt_system.modules.forms.controller;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Structural guard: a new endpoint added to these controllers without a permission check fails the build.
 * Modelled on PlatformAuthorizationAnnotationTest.
 */
class FormControllersSecurityTest {

    private static final List<Class<?>> CONTROLLERS = List.of(
            FormController.class, FormSubmissionController.class, CustomFieldDefinitionController.class);

    private static boolean isEndpoint(Method m) {
        return m.isAnnotationPresent(GetMapping.class) || m.isAnnotationPresent(PostMapping.class)
                || m.isAnnotationPresent(PutMapping.class) || m.isAnnotationPresent(DeleteMapping.class);
    }

    @Test
    void everyEndpointHasAPermissionCheck() {
        int checked = 0;
        for (Class<?> controller : CONTROLLERS) {
            for (Method method : controller.getDeclaredMethods()) {
                if (!isEndpoint(method)) {
                    continue;
                }
                PreAuthorize pre = method.getAnnotation(PreAuthorize.class);
                assertNotNull(pre, controller.getSimpleName() + "." + method.getName() + " has no @PreAuthorize");
                assertTrue(pre.value().contains("@authorizationEvaluator."),
                        controller.getSimpleName() + "." + method.getName() + " must use the authorization evaluator");
                assertTrue(pre.value().contains("'FORM_") || pre.value().contains("'USER_")
                                || pre.value().contains("'STAFF_") || pre.value().contains("'STUDENT_"),
                        controller.getSimpleName() + "." + method.getName() + " must name a permission code");
                checked++;
            }
        }
        assertEquals(20, checked);
    }

    @Test
    void schemaChangesRequireOrganizationScope() {
        for (Method method : FormController.class.getDeclaredMethods()) {
            if (!isEndpoint(method)) {
                continue;
            }
            boolean write = method.isAnnotationPresent(PostMapping.class) || method.isAnnotationPresent(PutMapping.class)
                    || method.isAnnotationPresent(DeleteMapping.class);
            String expression = method.getAnnotation(PreAuthorize.class).value();
            boolean submitOnly = expression.contains("'FORM_SUBMIT'");
            if (write && !submitOnly) {
                assertTrue(expression.contains("hasOrganizationPermission"),
                        method.getName() + " changes school-wide forms, so it needs organization scope");
            }
        }
    }

    @Test
    void submissionReadsAndExportsUseTheirOwnPermissions() {
        for (Method method : FormSubmissionController.class.getDeclaredMethods()) {
            if (!isEndpoint(method)) {
                continue;
            }
            String expression = method.getAnnotation(PreAuthorize.class).value();
            switch (method.getName()) {
                case "export" -> assertTrue(expression.contains("'FORM_SUBMISSION_EXPORT'"));
                case "submit" -> assertTrue(expression.contains("'FORM_SUBMIT'"));
                default -> {
                    assertTrue(expression.contains("'FORM_SUBMISSION_VIEW'"), method.getName());
                    assertFalse(expression.contains("EXPORT"));
                }
            }
        }
    }
}
