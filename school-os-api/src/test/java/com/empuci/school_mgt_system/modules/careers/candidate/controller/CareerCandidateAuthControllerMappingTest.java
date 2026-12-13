package com.empuci.school_mgt_system.modules.careers.candidate.controller;

import com.empuci.school_mgt_system.modules.careers.candidate.dto.request.CareerCandidateRegisterRequest;
import com.empuci.school_mgt_system.modules.careers.candidate.dto.response.CareerCandidateMessageResponse;
import com.empuci.school_mgt_system.modules.careers.candidate.service.CareerCandidateAuthService;
import com.empuci.school_mgt_system.security.ratelimit.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CareerCandidateAuthControllerMappingTest {

    @Test
    void registerEndpointIsMappedWithoutSchoolSlug() throws Exception {
        CareerCandidateAuthService authService = mock(CareerCandidateAuthService.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        when(clientIpResolver.resolve(any(HttpServletRequest.class))).thenReturn("203.0.113.10");
        when(authService.register(any(CareerCandidateRegisterRequest.class), eq("203.0.113.10")))
                .thenReturn(new CareerCandidateMessageResponse("ok"));

        MockMvc mvc = MockMvcBuilders.standaloneSetup(new CareerCandidateAuthController(authService, clientIpResolver)).build();

        mvc.perform(post("/api/v1/careers/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"a@b.com","password":"Passw0rd!123","firstName":"A","lastName":"B"}
                                """))
                .andExpect(status().isCreated());

        verify(clientIpResolver).resolve(any(HttpServletRequest.class));
        verify(authService).register(any(CareerCandidateRegisterRequest.class), eq("203.0.113.10"));
    }
}
