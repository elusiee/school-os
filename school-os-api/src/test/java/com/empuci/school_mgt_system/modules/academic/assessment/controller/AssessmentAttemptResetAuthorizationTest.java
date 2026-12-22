package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptResetRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentAttemptService;
import com.empuci.school_mgt_system.modules.grading.service.CbtScoreTransferService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(AssessmentAttemptResetAuthorizationTest.TestConfig.class)
class AssessmentAttemptResetAuthorizationTest {

    private static final UUID ATTEMPT_ID = UUID.randomUUID();

    @Autowired private AssessmentResultController controller;
    @Autowired private AssessmentAttemptService attemptService;

    @BeforeEach
    void clearMockInvocations() {
        clearInvocations(attemptService);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void deniesResetWhenTheStaffUserLacksTheDedicatedPermission() {
        authenticateWith();

        assertThatThrownBy(() -> controller.reset(
                ATTEMPT_ID, new AssessmentAttemptResetRequest("Authorized retake")))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(attemptService);
    }

    @Test
    void allowsResetWhenTheStaffUserHasTheDedicatedPermission() {
        authenticateWith("ASSESSMENT_ATTEMPT_RESET");

        var response = controller.reset(
                ATTEMPT_ID, new AssessmentAttemptResetRequest("Authorized retake"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(attemptService).resetAttempt(ATTEMPT_ID, "Authorized retake");
    }

    private void authenticateWith(String... permissions) {
        List<SimpleGrantedAuthority> authorities = java.util.Arrays.stream(permissions)
                .map(SimpleGrantedAuthority::new)
                .toList();
        Authentication authentication = new UsernamePasswordAuthenticationToken(
                "assessment-staff", "not-a-secret", authorities);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity
    @Import(AssessmentResultController.class)
    static class TestConfig {
        @Bean
        AssessmentAttemptService attemptService() {
            return mock(AssessmentAttemptService.class);
        }

        @Bean
        CbtScoreTransferService transferService() {
            return mock(CbtScoreTransferService.class);
        }

        @Bean(name = "authorizationEvaluator")
        TestPermissionEvaluator authorizationEvaluator() {
            return new TestPermissionEvaluator();
        }
    }

    static class TestPermissionEvaluator {
        public boolean hasPermission(Authentication authentication, String permission) {
            return authentication != null && authentication.isAuthenticated()
                    && authentication.getAuthorities().stream()
                    .anyMatch(authority -> permission.equals(authority.getAuthority()));
        }
    }
}
