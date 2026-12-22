package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TenantInterceptorAssessmentDeviceClientTest {

    private final OrganizationRepository organizationRepository = mock(OrganizationRepository.class);
    private final TenantInterceptor interceptor = new TenantInterceptor(organizationRepository);

    @AfterEach
    void clearTenantContext() {
        TenantContext.clear();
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
}
