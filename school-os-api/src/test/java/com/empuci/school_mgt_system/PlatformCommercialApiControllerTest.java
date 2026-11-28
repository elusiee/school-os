package com.empuci.school_mgt_system;

import com.empuci.school_mgt_system.modules.admin.dto.request.EntitlementOverrideRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformInstalmentResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentEventResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionResponse;
import com.empuci.school_mgt_system.modules.admin.entity.PlatformAdmin;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthorizationService;
import com.empuci.school_mgt_system.modules.admin.security.AdminJwtService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformEntitlementOverrideService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformPaymentManagerService;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSubscriptionManagerService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Controller-level coverage for the Stage 5 commercial APIs using the real admin
 * security chain (admin JWT + authority checks). Services are mocked so these
 * tests exercise routing, validation, status mapping and actor threading without
 * mutating platform data.
 */
@SpringBootTest(properties = {
        "app.datasource.school.hikari.maximum-pool-size=5",
        "app.datasource.school.hikari.minimum-idle=1",
        "app.datasource.admin.hikari.maximum-pool-size=2",
        "app.datasource.admin.hikari.minimum-idle=1"
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class PlatformCommercialApiControllerTest {

    private static final String ORIGIN = "http://localhost:5173";
    private static final String ADMIN_BASE = "/api/v1/admin";

    @Autowired private MockMvc mockMvc;
    @Autowired private AdminJwtService adminJwtService;
    @Autowired private JwtService jwtService;

    @MockitoBean private AdminAuthorizationService authorizationService;
    @MockitoBean private PlatformSubscriptionManagerService subscriptionService;
    @MockitoBean private PlatformPaymentManagerService paymentService;
    @MockitoBean private PlatformEntitlementOverrideService overrideService;
    @MockitoBean private PlatformAuditLogService auditLogService;

    private final UUID adminId = UUID.randomUUID();
    private String adminToken;

    @BeforeEach
    void setUp() {
        adminToken = adminJwtService.generateToken(
                PlatformAdmin.builder().id(adminId).email("ops@platform.test").build());
        when(authorizationService.getAdminPermissions(adminId)).thenReturn(Set.of(
                "SUBSCRIPTION_VIEW", "SUBSCRIPTION_MANAGE", "PAYMENT_VIEW", "PAYMENT_MANAGE"));
    }

    @Test
    void subscriptionListFiltersAreForwardedAndTrialIsNotRelabelled() throws Exception {
        UUID organizationId = UUID.randomUUID();
        UUID planId = UUID.randomUUID();
        when(subscriptionService.getAllSubscriptions(organizationId, planId, "TRIAL"))
                .thenReturn(List.of(subscription(organizationId, planId)));

        adminRequest(get(ADMIN_BASE + "/subscriptions")
                        .param("organizationId", organizationId.toString())
                        .param("planId", planId.toString())
                        .param("status", "TRIAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("TRIAL"))
                .andExpect(jsonPath("$[0].billingArrangement").value("MONTHLY_INSTALMENTS"))
                .andExpect(jsonPath("$[0].instalmentCount").value(3))
                .andExpect(jsonPath("$[0].trialStartedAt").exists());

        verify(subscriptionService).getAllSubscriptions(organizationId, planId, "TRIAL");
    }

    @Test
    void organizationWithoutSubscriptionReturns200WithNullBody() throws Exception {
        UUID organizationId = UUID.randomUUID();
        when(subscriptionService.getSubscriptionByOrganizationId(organizationId)).thenReturn(null);

        adminRequest(get(ADMIN_BASE + "/subscriptions/organization/{organizationId}", organizationId))
                .andExpect(status().isOk())
                .andExpect(content().string(""));
    }

    @Test
    void invalidLifecycleTransitionReturns400() throws Exception {
        UUID subscriptionId = UUID.randomUUID();
        doThrow(new IllegalArgumentException("Invalid subscription status transition: CANCELLED -> ACTIVE"))
                .when(subscriptionService).updateSubscriptionStatus(eq(subscriptionId), eq("ACTIVE"), any());

        adminRequest(post(ADMIN_BASE + "/subscriptions/{id}/activate", subscriptionId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid subscription status transition: CANCELLED -> ACTIVE"));
    }

    @Test
    void instalmentListAndDetailAreReadable() throws Exception {
        UUID organizationId = UUID.randomUUID();
        UUID subscriptionId = UUID.randomUUID();
        UUID instalmentId = UUID.randomUUID();
        OffsetDateTime due = OffsetDateTime.now().minusDays(1);
        PlatformInstalmentResponse instalment = new PlatformInstalmentResponse(instalmentId, subscriptionId,
                organizationId, 2, due, BigDecimal.TEN, "NGN", "PENDING", null, null, null, null, true);
        when(subscriptionService.getInstalments(eq(organizationId), eq(subscriptionId), eq("PENDING"), isNull(), isNull()))
                .thenReturn(List.of(instalment));
        when(subscriptionService.getInstalmentById(instalmentId)).thenReturn(instalment);

        adminRequest(get(ADMIN_BASE + "/subscription-instalments")
                        .param("organizationId", organizationId.toString())
                        .param("subscriptionId", subscriptionId.toString())
                        .param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].overdue").value(true))
                .andExpect(jsonPath("$[0].sequence").value(2));

        adminRequest(get(ADMIN_BASE + "/subscription-instalments/{id}", instalmentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(instalmentId.toString()));
    }

    @Test
    void paymentEventResponseNeverContainsSecretPayloadKeys() throws Exception {
        UUID eventId = UUID.randomUUID();
        PlatformPaymentEventResponse event = new PlatformPaymentEventResponse(eventId, "MANUAL", "ref-1",
                "PROCESSED", OffsetDateTime.now(), OffsetDateTime.now(), "verified",
                Map.of("kind", "SUBSCRIPTION", "organizationId", UUID.randomUUID().toString()));
        when(paymentService.getPaymentEvents(any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(event));
        when(paymentService.getPaymentEventById(eventId)).thenReturn(event);

        adminRequest(get(ADMIN_BASE + "/payment-events").param("provider", "MANUAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].safePayload.kind").value("SUBSCRIPTION"))
                .andExpect(jsonPath("$[0].safePayload.secret").doesNotExist())
                .andExpect(jsonPath("$[0].safePayload.signature").doesNotExist());

        adminRequest(get(ADMIN_BASE + "/payment-events/{id}", eventId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processingInfo").value("verified"));
    }

    @Test
    void verificationReferenceMismatchReturns400() throws Exception {
        UUID paymentId = UUID.randomUUID();
        when(paymentService.verifyPaymentManual(eq(paymentId), any(), any()))
                .thenThrow(new IllegalArgumentException(
                        "Verification reference does not match the payment's original reference"));

        adminRequest(post(ADMIN_BASE + "/payments/{id}/verify", paymentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerReference\":\"wrong-ref\",\"notes\":\"reviewed\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Verification reference does not match the payment's original reference"));
    }

    @Test
    void repeatedVerificationReturnsStoredStatusWithoutSecondSettlement() throws Exception {
        UUID paymentId = UUID.randomUUID();
        when(paymentService.verifyPaymentManual(eq(paymentId), any(), any()))
                .thenReturn(payment(paymentId, "SUCCESS", "ref-1"));

        adminRequest(post(ADMIN_BASE + "/payments/{id}/verify", paymentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerReference\":\"ref-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        verify(paymentService, times(1)).verifyPaymentManual(eq(paymentId), any(), any());
    }

    @Test
    void reconciliationInvestigationIsReadOnly() throws Exception {
        when(paymentService.getPaymentReconciliation()).thenReturn(List.of());

        adminRequest(get(ADMIN_BASE + "/payments/reconciliation"))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(paymentService).getPaymentReconciliation();
        verifyNoMoreInteractions(paymentService);
    }

    @Test
    void overrideCreateRequiresReason() throws Exception {
        String body = """
                {"organizationId":"%s","resourceCode":"max_users","value":"250"}
                """.formatted(UUID.randomUUID());

        adminRequest(post(ADMIN_BASE + "/entitlement-overrides")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").value("must not be blank"));

        verifyNoInteractions(overrideService);
    }

    @Test
    void overrideListWorksWithAndWithoutOrganisationParameter() throws Exception {
        UUID organizationId = UUID.randomUUID();
        when(overrideService.list(isNull())).thenReturn(List.of());
        when(overrideService.list(organizationId)).thenReturn(List.of());

        adminRequest(get(ADMIN_BASE + "/entitlement-overrides"))
                .andExpect(status().isOk());
        adminRequest(get(ADMIN_BASE + "/entitlement-overrides")
                        .param("organizationId", organizationId.toString()))
                .andExpect(status().isOk());

        verify(overrideService).list(isNull());
        verify(overrideService).list(organizationId);
    }

    @Test
    void overrideCreateRejectsNullExpiryBeforeReachingTheService() throws Exception {
        String body = """
                {"organizationId":"%s","resourceCode":"max_users","value":"250",
                 "reason":"exam season","expiresAt":null}
                """.formatted(UUID.randomUUID());

        adminRequest(post(ADMIN_BASE + "/entitlement-overrides")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.expiresAt").exists());

        verifyNoInteractions(overrideService);
    }

    @Test
    void overrideListRequiresSubscriptionViewAuthority() throws Exception {
        UUID restrictedAdminId = UUID.randomUUID();
        String token = adminJwtService.generateToken(
                PlatformAdmin.builder().id(restrictedAdminId).email("no-view@platform.test").build());
        when(authorizationService.getAdminPermissions(restrictedAdminId)).thenReturn(Set.of());

        mockMvc.perform(get(ADMIN_BASE + "/entitlement-overrides")
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        verifyNoInteractions(overrideService);
    }

    @Test
    void adminActorIsThreadedIntoAuditBackedMutations() throws Exception {
        UUID subscriptionId = UUID.randomUUID();
        when(subscriptionService.getSubscriptionById(subscriptionId))
                .thenReturn(subscription(UUID.randomUUID(), UUID.randomUUID()));

        adminRequest(get(ADMIN_BASE + "/subscriptions/{id}", subscriptionId))
                .andExpect(status().isOk());

        UUID paymentId = UUID.randomUUID();
        when(paymentService.verifyPaymentManual(eq(paymentId), any(), eq(adminId)))
                .thenReturn(payment(paymentId, "PENDING", "ref-2"));
        adminRequest(post(ADMIN_BASE + "/payments/{id}/verify", paymentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"providerReference\":\"ref-2\"}"))
                .andExpect(status().isOk());

        verify(paymentService).verifyPaymentManual(eq(paymentId), any(), eq(adminId));
    }

    @Test
    void tenantTokenIsRejectedOnAdminEndpoints() throws Exception {
        UUID organizationId = UUID.randomUUID();
        Organization organization = Organization.builder()
                .id(organizationId).slug("test-school").name("Test School").build();
        User user = User.builder().id(UUID.randomUUID()).email("user@school.test")
                .organization(organization).build();
        String tenantToken = jwtService.generateToken(user, organization);

        mockMvc.perform(get(ADMIN_BASE + "/subscriptions")
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + tenantToken))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(subscriptionService);
    }

    @Test
    void adminTokenWithoutAuthorityIsForbidden() throws Exception {
        UUID restrictedAdminId = UUID.randomUUID();
        String token = adminJwtService.generateToken(
                PlatformAdmin.builder().id(restrictedAdminId).email("readonly@platform.test").build());
        when(authorizationService.getAdminPermissions(restrictedAdminId)).thenReturn(Set.of());

        mockMvc.perform(get(ADMIN_BASE + "/subscriptions")
                        .header("Origin", ORIGIN)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        verifyNoInteractions(subscriptionService);
    }

    private org.springframework.test.web.servlet.ResultActions adminRequest(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("Origin", ORIGIN)
                .header("Authorization", "Bearer " + adminToken));
    }

    private PlatformSubscriptionResponse subscription(UUID organizationId, UUID planId) {
        return new PlatformSubscriptionResponse(UUID.randomUUID(), organizationId, planId, "Pro", "TRIAL",
                OffsetDateTime.now(), OffsetDateTime.now().plusDays(30), false, null,
                OffsetDateTime.now().minusDays(1), OffsetDateTime.now().plusDays(29),
                "MONTHLY_INSTALMENTS", 3);
    }

    private PlatformPaymentResponse payment(UUID paymentId, String status, String reference) {
        return new PlatformPaymentResponse(paymentId, UUID.randomUUID(), null, BigDecimal.TEN, "NGN",
                status, "MANUAL", reference, null, null, Map.of(), OffsetDateTime.now());
    }
}
