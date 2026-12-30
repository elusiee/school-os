package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.config.WebConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.handler.MappedInterceptor;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TenantInterceptorAssessmentDeviceClientTest {

    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final TenantInterceptor interceptor = new TenantInterceptor(organizationRepository);

    @AfterEach
    void clearTenantContext() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void allowsAnonymousDeviceClientRequestOnlyAfterBindingTheTenantFromItsSlug() throws Exception {
        UUID organizationId = UUID.randomUUID();
        Organization organization = new Organization();
        organization.setId(organizationId);
        when(organizationRepository.findBySlug("school")).thenReturn(Optional.of(organization));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/school/api/v1/public/assessment-device-client/heartbeat");
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("schoolSlug", "school"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean accepted = interceptor.preHandle(request, response, new Object());

        assertThat(accepted).isTrue();
        assertThat(TenantContext.getOrganizationId()).isEqualTo(organizationId);

        interceptor.afterCompletion(request, response, new Object(), null);

        assertThat(TenantContext.getOrganizationId()).isNull();
    }

    @Test
    void webConfigRunsTenantInterceptorForDeviceClientButKeepsOtherAssessmentPathsProtected() {
        BranchInterceptor branchInterceptor = mock(BranchInterceptor.class);
        WebConfig webConfig = new WebConfig(
                interceptor,
                branchInterceptor,
                mock(IdempotencyInterceptor.class),
                mock(RateLimitingInterceptor.class));
        webConfig.setApiVersion("v1");
        ExposedInterceptorRegistry registry = new ExposedInterceptorRegistry();
        webConfig.addInterceptors(registry);

        MappedInterceptor tenantMapping = registry.registeredInterceptors().stream()
                .filter(MappedInterceptor.class::isInstance)
                .map(MappedInterceptor.class::cast)
                .filter(mapped -> mapped.getInterceptor() == interceptor)
                .findFirst()
                .orElseThrow();

        assertThat(tenantMapping.matches(request("/school/api/v1/public/assessment-device-client/enroll"))).isTrue();
        assertThat(tenantMapping.matches(request("/school/api/v1/public/assessment-device-client/heartbeat"))).isTrue();
        assertThat(tenantMapping.matches(request("/school/api/v1/public/assessment-attempts/session/start"))).isTrue();

        MappedInterceptor branchMapping = registry.registeredInterceptors().stream()
                .filter(MappedInterceptor.class::isInstance)
                .map(MappedInterceptor.class::cast)
                .filter(mapped -> mapped.getInterceptor() == branchInterceptor)
                .findFirst()
                .orElseThrow();
        assertThat(branchMapping.matches(request("/school/api/v1/public/assessment-attempts/session/start"))).isFalse();
    }

    @Test
    void allowsAnonymousAssessmentAttemptRequestOnlyAfterBindingTheTenantFromItsSlug() throws Exception {
        UUID organizationId = UUID.randomUUID();
        when(organizationRepository.findBySlug("school"))
                .thenReturn(Optional.of(organization(organizationId)));
        MockHttpServletRequest request = request("/school/api/v1/public/assessment-attempts/resume");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isTrue();
        assertThat(TenantContext.getOrganizationId()).isEqualTo(organizationId);

        interceptor.afterCompletion(request, response, new Object(), null);
        assertThat(TenantContext.getOrganizationId()).isNull();
    }

    @Test
    void anonymousNonDeviceAssessmentRequestStillRequiresAuthentication() throws Exception {
        when(organizationRepository.findBySlug("school"))
                .thenReturn(Optional.of(organization(UUID.randomUUID())));
        MockHttpServletRequest request = request("/school/api/v1/assessments/assessment-1/versions");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThat(interceptor.preHandle(request, response, new Object())).isFalse();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(TenantContext.getOrganizationId()).isNull();
    }

    private MockHttpServletRequest request(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(uri);
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("schoolSlug", "school"));
        ServletRequestPathUtils.parseAndCache(request);
        return request;
    }

    private Organization organization(UUID id) {
        Organization organization = new Organization();
        organization.setId(id);
        return organization;
    }

    private static class ExposedInterceptorRegistry extends InterceptorRegistry {
        List<Object> registeredInterceptors() {
            return super.getInterceptors();
        }
    }
}
