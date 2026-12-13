package com.empuci.school_mgt_system.modules.admin.service.discovery;

import com.empuci.school_mgt_system.modules.identity.dto.discovery.DiscoveryDtos.*;
import com.empuci.school_mgt_system.security.RecaptchaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.school-discovery.hmac-key=integration-test-hmac-key-0123456789abcdef",
        "app.school-discovery.token-secret=integration-test-token-secret-0123456789abcdef"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class SchoolDiscoveryEndpointIntegrationTest {

    private static final String ORIGIN = "http://localhost:5173";

    @Autowired private MockMvc mvc;
    private final ObjectMapper mapper = new ObjectMapper();

    @MockitoBean private RecaptchaService recaptchaService;
    @MockitoBean private SchoolDiscoveryMailService mailService;
    @MockitoBean private SchoolDiscoveryEligibilityService eligibilityService;

    @BeforeEach
    void setUp() {
        when(recaptchaService.verify(anyString(), eq("school-discovery"), any())).thenReturn(true);
    }

    private String json(Object value) throws Exception {
        return mapper.writeValueAsString(value);
    }

    private String startVerify(String email, String ip) throws Exception {
        mvc.perform(post("/api/v1/auth/school-discovery/start")
                        .header("Origin", ORIGIN).header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StartRequest(email, "captcha"))))
                .andExpect(status().isAccepted());

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(mailService, atLeastOnce()).sendCode(anyString(), code.capture(), eq(10));
        String verificationCode = code.getValue();

        var result = mvc.perform(post("/api/v1/auth/school-discovery/verify")
                        .header("Origin", ORIGIN).header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new VerifyRequest(email, verificationCode))))
                .andExpect(status().isOk())
                .andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).get("discoveryToken").asText();
    }

    @Test
    void startReturnsIdenticalResponseForKnownAndUnknownEmail() throws Exception {
        String known = mvc.perform(post("/api/v1/auth/school-discovery/start")
                        .header("Origin", ORIGIN).header("X-Forwarded-For", "198.51.100.1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StartRequest("known-one@example.com", "captcha"))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        String unknown = mvc.perform(post("/api/v1/auth/school-discovery/start")
                        .header("Origin", ORIGIN).header("X-Forwarded-For", "198.51.100.2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new StartRequest("unknown-one@example.com", "captcha"))))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        assertThat(known).isEqualTo(unknown);
    }

    @Test
    void schoolsRequireDiscoveryTokenHeaderAndReturnSelectionTokens() throws Exception {
        UUID schoolId = UUID.randomUUID();
        when(eligibilityService.findEligible(anyString())).thenReturn(List.of(
                new SchoolDiscoveryEligibilityService.EligibleSchool(
                        schoolId, "Greenfield Academy", "greenfield", "/greenfield/api/v1/auth/branding/logo")));

        String token = startVerify("discovery-two@example.com", "198.51.100.11");

        mvc.perform(post("/api/v1/auth/school-discovery/schools")
                        .header("Origin", ORIGIN).header("X-Forwarded-For", "198.51.100.11")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new SchoolsRequest("discovery-two@example.com"))))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/v1/auth/school-discovery/schools")
                        .header("Origin", ORIGIN).header("X-Forwarded-For", "198.51.100.11")
                        .header("X-Discovery-Token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(new SchoolsRequest("discovery-two@example.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schools[0].schoolSlug").value("greenfield"))
                .andExpect(jsonPath("$.schools[0].schoolId").value(schoolId.toString()))
                .andExpect(jsonPath("$.schools[0].selectionToken").isNotEmpty());
    }

    @Test
    void discoveryTokenCannotAuthenticateNormalApiRequests() throws Exception {
        UUID schoolId = UUID.randomUUID();
        when(eligibilityService.findEligible(anyString())).thenReturn(List.of(
                new SchoolDiscoveryEligibilityService.EligibleSchool(schoolId, "Greenfield", "greenfield", "/logo")));
        String token = startVerify("discovery-three@example.com", "198.51.100.21");

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/greenfield/api/v1/auth/me")
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(401, 403));
    }
}
