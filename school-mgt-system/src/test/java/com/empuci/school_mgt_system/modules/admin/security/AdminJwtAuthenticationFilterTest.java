package com.empuci.school_mgt_system.modules.admin.security;

import com.empuci.school_mgt_system.common.twofactor.TwoFactorTokens;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminJwtAuthenticationFilterTest {

    private final AdminJwtService adminJwtService = mock(AdminJwtService.class);
    private final AdminAuthorizationService authorizationService =
            mock(AdminAuthorizationService.class);
    private final AdminJwtAuthenticationFilter filter =
            new AdminJwtAuthenticationFilter(adminJwtService, authorizationService);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void opaqueTwoFactorChallengeCannotAuthenticateAnAdminRequest() throws Exception {
        String challengeToken = TwoFactorTokens.newChallengeToken();
        when(adminJwtService.parseClaims(anyString()))
                .thenThrow(new JwtException("Unsupported JWT: not three signed segments"));

        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", "/api/v1/admin/admins");
        request.addHeader("Authorization", "Bearer " + challengeToken);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }
}
