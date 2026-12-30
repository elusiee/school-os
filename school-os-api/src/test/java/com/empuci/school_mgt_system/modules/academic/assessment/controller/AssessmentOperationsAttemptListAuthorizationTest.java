package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentOperationsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(AssessmentOperationsAttemptListAuthorizationTest.TestConfig.class)
class AssessmentOperationsAttemptListAuthorizationTest {

    private static final UUID ASSESSMENT_ID = UUID.randomUUID();
    private static final UUID SESSION_ID = UUID.randomUUID();

    @Autowired private AssessmentOperationsController controller;
    @Autowired private AssessmentOperationsService operationsService;

    @BeforeEach
    void clearMockInvocations() {
        clearInvocations(operationsService);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void permitsResultMarkerToViewAttemptsWithoutResetAuthority() {
        authenticateWith("ASSESSMENT_MARK_SUBMIT");
        when(operationsService.attempts(ASSESSMENT_ID, SESSION_ID)).thenReturn(List.of());

        var response = controller.attempts(ASSESSMENT_ID, SESSION_ID);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(operationsService).attempts(ASSESSMENT_ID, SESSION_ID);
    }

    @Test
    void deniesAttemptListWhenCallerHasNoAssessmentOperationPermission() {
        authenticateWith();

        assertThatThrownBy(() -> controller.attempts(ASSESSMENT_ID, SESSION_ID))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(operationsService);
    }

    private void authenticateWith(String... permissions) {
        List<SimpleGrantedAuthority> authorities = Arrays.stream(permissions)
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
    @Import(AssessmentOperationsController.class)
    static class TestConfig {
        @Bean
        AssessmentOperationsService operationsService() {
            return mock(AssessmentOperationsService.class);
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
