package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ParentRouteBranchExemptionTest {

    @Test
    void branchInterceptorExemptsHostelAndTransportParentRoutesWithoutWeakeningStaffRoutes() throws Exception {
        BranchInterceptor interceptor = new BranchInterceptor(
                mock(SecurityContextHelper.class),
                mock(AuthorizationService.class),
                mock(BranchRepository.class)
        );

        for (String parentPath : new String[]{
                "/demo-school/api/v1/parents/me/hostel",
                "/demo-school/api/v1/parents/me/hostel/children/123",
                "/demo-school/api/v1/parents/me/transport",
                "/demo-school/api/v1/parents/me/transport/children/123"}) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", parentPath);
            MockHttpServletResponse res = new MockHttpServletResponse();
            assertThat(interceptor.preHandle(req, res, new Object()))
                    .as("Expected branch-exempt for %s", parentPath)
                    .isTrue();
        }

        // Staff module-settings route MUST NOT be exempt from authentication/branch checks
        MockHttpServletRequest staffReq = new MockHttpServletRequest("GET", "/demo-school/api/v1/module-settings/branches/123");
        MockHttpServletResponse staffRes = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(staffReq, staffRes, new Object())).isFalse();
        assertThat(staffRes.getStatus()).isEqualTo(401);
    }
}
