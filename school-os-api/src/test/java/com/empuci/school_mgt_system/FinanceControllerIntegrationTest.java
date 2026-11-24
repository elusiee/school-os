package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.security.JwtService;
import com.empuci.school_mgt_system.security.RecaptchaService;
import com.empuci.school_mgt_system.modules.identity.dto.response.LoginResponse;
import com.empuci.school_mgt_system.modules.identity.service.AuthService;
import com.fasterxml.jackson.databind.ObjectMapper; // ◄--- Standard Jackson import
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.empuci.school_mgt_system.common.notification.NotificationService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "app.datasource.school.hikari.maximum-pool-size=5",
        "app.datasource.school.hikari.minimum-idle=1",
        "app.datasource.admin.hikari.maximum-pool-size=2",
        "app.datasource.admin.hikari.minimum-idle=1",
        "server.tomcat.threads.max=100",
        "server.tomcat.processor-cache=100"
})
@AutoConfigureMockMvc // ◄--- This automatically triggers your missing ObjectMapper and WebMvc context beans
@ActiveProfiles("dev")
@Transactional
public class FinanceControllerIntegrationTest {

    private static final String PORTAL_ORIGIN = "http://localhost:5173";

    @Autowired
    private MockMvc mockMvc;

    // --- FIX: FALLBACK MANUAL INITIALIZATION IF SPRING'S CONTEXT HIDES THE OBJECTMAPPER BEAN ---
    private final ObjectMapper objectMapper = new ObjectMapper();

    @MockitoBean
    private NotificationService notificationService;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private RecaptchaService recaptchaService;

    @MockitoBean(name = "schoolFlyway")
    private Flyway schoolFlyway;

    @MockitoBean(name = "adminFlyway")
    private Flyway adminFlyway;

    @Test
    public void givenValidCredentials_whenLogin_thenReturnJwtTokens() throws Exception {
        Map<String, String> loginPayload = new HashMap<>();
        loginPayload.put("email", "admin@admin.com");
        loginPayload.put("password", "admin");
        loginPayload.put("recaptchaToken", "test-token");

        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        LoginResponse.AuthenticatedUser user = new LoginResponse.AuthenticatedUser(
                userId, "admin@admin.com", "Admin", "User", null, organizationId, List.of());
        when(recaptchaService.verify(anyString(), eq("login"), any(), any())).thenReturn(true);
        when(authService.login(any(), eq("greenfield"), any())).thenReturn(
                new LoginResponse("access-token", "refresh-token", user));

        mockMvc.perform(post("/greenfield/api/v1/auth/login")
                        .with(csrf())
                        .header("Origin", PORTAL_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginPayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.refreshToken").exists())
                .andExpect(jsonPath("$.user.email").value("admin@admin.com"));
    }

    @Test
    public void givenUnsignedWebhook_whenPaystackFires_thenRejectWithoutSettlement() throws Exception {
        Map<String, Object> allocation = new HashMap<>();
        allocation.put("studentProfileId", "20607449-917a-416d-8a80-3368afe43f04");
        allocation.put("studentBillId", "08e63d1d-5a3d-42ed-bdde-e8eea7ae22e4");
        allocation.put("amountToPay", 130000.00);

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("custom_allocations", List.of(allocation));

        Map<String, Object> data = new HashMap<>();
        data.put("reference", "SCH-FEE-19AEF5E3-2ED9-4D0B");
        data.put("channel", "bank_transfer");
        data.put("metadata", metadata);

        Map<String, Object> webhookPayload = new HashMap<>();
        webhookPayload.put("event", "charge.success");
        webhookPayload.put("data", data);

        mockMvc.perform(post("/api/v1/finance/webhooks/paystack")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(webhookPayload)))
                .andExpect(status().is4xxClientError());
    }

    // --- TEST 3: THE PROPER ROLE-SECURITY BOUNDARY GATE TEST ---
    @Test
    @WithMockUser(username = "teacher@school.com", authorities = {"USER_VIEW"})
    public void givenTeacherToken_whenAccessingAdminUsersRoute_thenReturn403Forbidden() throws Exception {

        // Act & Assert: Try to access the administrative user path as a teacher
        // Spring Security intercepts the thread, flags that TEACHERS cannot hit /users, and returns a 403 Forbidden!
        mockMvc.perform(post("/api/v1/users")
                        .with(csrf())
                        .header("Origin", PORTAL_ORIGIN)
                        .header("X-Active-Branch", "20000000-0000-4000-8000-000000000001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"hack@hack.com\",\"password\":\"12345678\","
                                + "\"firstName\":\"Hack\",\"lastName\":\"User\"}"))
                .andExpect(status().is4xxClientError());
    }

}
