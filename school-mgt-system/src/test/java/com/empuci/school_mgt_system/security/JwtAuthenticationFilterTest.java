package com.empuci.school_mgt_system.security;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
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

class JwtAuthenticationFilterTest {

    private final JwtService jwtService = mock(JwtService.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final JwtAuthenticationFilter filter =
            new JwtAuthenticationFilter(jwtService, authorizationService);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void opaqueTwoFactorChallengeCannotAuthenticateAProtectedRequest() throws Exception {
        String challengeToken = TwoFactorTokens.newChallengeToken();
        when(jwtService.parseClaims(anyString()))
                .thenThrow(new JwtException("Unsupported JWT: not three signed segments"));

        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", "/sunrise/api/v1/users");
        request.addHeader("Authorization", "Bearer " + challengeToken);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(chain.getRequest()).isNotNull();
    }
}
