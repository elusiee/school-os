package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.PlatformPaymentVerifyRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentEventResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentReconciliationResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformPaymentResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.entity.SubscriptionPaymentEvent;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionPaymentEventRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionSettlementService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlatformPaymentManagerServiceTest {

    @Mock private EntityManager adminEntityManager;
    @Mock private SubscriptionSettlementService settlementService;
    @Mock private PlatformAuditLogService auditLogService;
    @Mock private SubscriptionPaymentEventRepository eventRepository;
    @InjectMocks private PlatformPaymentManagerService service;

    private final UUID paymentId = UUID.randomUUID();
    private final UUID organizationId = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();

    @BeforeEach
    void injectFieldDependencies() {
        // The service uses constructor injection for the EntityManager and field
        // injection for collaborators; Mockito only fills constructor arguments.
        ReflectionTestUtils.setField(service, "auditLogService", auditLogService);
        ReflectionTestUtils.setField(service, "eventRepository", eventRepository);
    }

    @Test
    void verificationRejectsMismatchedReferenceWithoutSettling() {
        Payment payment = payment("PENDING", "original-reference", null);
        when(adminEntityManager.find(Payment.class, paymentId)).thenReturn(payment);

        assertThatThrownBy(() -> service.verifyPaymentManual(paymentId,
                new PlatformPaymentVerifyRequest("different-reference", "note"), actor))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Verification reference does not match the payment's original reference");

        assertThat(payment.getProviderReference()).isEqualTo("original-reference");
        verifyNoInteractions(settlementService);
        verify(auditLogService).record(eq(actor), eq(organizationId), isNull(),
                eq("PAYMENT_VERIFICATION_FAILED"), eq("PAYMENT"), eq(paymentId),
                anyString(), isNull(), isNull(), anyMap(), eq(false));
    }

    @Test
    void verificationIsIdempotentForSuccessfulPayments() {
        Payment payment = payment("SUCCESS", "ref-1", null);
        when(adminEntityManager.find(Payment.class, paymentId)).thenReturn(payment);

        PlatformPaymentResponse result = service.verifyPaymentManual(paymentId,
                new PlatformPaymentVerifyRequest("ref-1", "duplicate call"), actor);

        assertThat(result.status()).isEqualTo("SUCCESS");
        verifyNoInteractions(settlementService);
        verify(auditLogService).record(eq(actor), eq(organizationId), isNull(),
                eq("PAYMENT_VERIFIED"), eq("PAYMENT"), eq(paymentId),
                anyString(), isNull(), isNull(), anyMap(), eq(true));
    }

    @Test
    void verificationSetsBlankReferenceOnceAndReturnsRealStatusAfterSettlement() {
        Payment payment = payment("PENDING", null,
                Map.of("kind", "SUBSCRIPTION", "planId", UUID.randomUUID().toString(), "durationMonths", 1));
        when(adminEntityManager.find(Payment.class, paymentId)).thenReturn(payment);
        when(adminEntityManager.merge(any(Payment.class))).thenReturn(payment);

        // Settlement is idempotent by (provider, reference) and may leave the ledger
        // PENDING; the response must report that real status, never a fake SUCCESS.
        PlatformPaymentResponse result = service.verifyPaymentManual(paymentId,
                new PlatformPaymentVerifyRequest("verified-ref", "operator note"), actor);

        assertThat(payment.getProviderReference()).isEqualTo("verified-ref");
        assertThat(result.providerReference()).isEqualTo("verified-ref");
        assertThat(result.status()).isEqualTo("PENDING");
        verify(settlementService).settle(eq("MANUAL"), any(WebhookPayload.class));
    }

    @Test
    void verificationSettlesWithThePaymentsRealProvider() {
        Payment payment = payment("PENDING", "paystack-ref",
                Map.of("kind", "SUBSCRIPTION", "planId", UUID.randomUUID().toString(), "durationMonths", 12));
        payment.setProvider("PAYSTACK");
        when(adminEntityManager.find(Payment.class, paymentId)).thenReturn(payment);
        when(adminEntityManager.merge(any(Payment.class))).thenReturn(payment);

        service.verifyPaymentManual(paymentId, new PlatformPaymentVerifyRequest("paystack-ref", "manual retry"), actor);

        verify(settlementService).settle(eq("PAYSTACK"), any(WebhookPayload.class));
        verify(settlementService, never()).settle(eq("MANUAL"), any(WebhookPayload.class));
    }

    @Test
    void eventPayloadIsStrictlySanitized() {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("kind", "SUBSCRIPTION");
        payload.put("organizationId", organizationId.toString());
        payload.put("planId", UUID.randomUUID().toString());
        payload.put("durationMonths", 12);
        payload.put("billingArrangement", "MONTHLY_INSTALMENTS");
        payload.put("instalmentNumber", 2);
        payload.put("message", "verified");
        payload.put("subscriptionId", UUID.randomUUID().toString());
        payload.put("secret", "webhook-secret");
        payload.put("key", "api-key");
        payload.put("token", "bearer-token");
        payload.put("signature", "hmac");
        payload.put("authorization", "Basic secret");
        payload.put("nested", Map.of("token", "nested-secret"));

        Map<String, Object> safe = PlatformPaymentManagerService.sanitizePayload(payload);

        assertThat(safe).containsOnlyKeys("kind", "organizationId", "planId", "durationMonths",
                "billingArrangement", "instalmentNumber", "message", "subscriptionId");
        assertThat(safe.values()).noneMatch(value -> value instanceof Map || value instanceof List);
        assertThat(String.valueOf(safe)).doesNotContain("webhook-secret", "api-key", "bearer-token",
                "hmac", "Basic secret", "nested-secret");
    }

    @Test
    void eventListFiltersByOrganizationAndProcessedFlag() {
        SubscriptionPaymentEvent processed = event("PROCESSED", "ref-1", true,
                Map.of("organizationId", organizationId.toString(), "kind", "SUBSCRIPTION"));
        SubscriptionPaymentEvent pending = event("PENDING", "ref-2", false,
                Map.of("organizationId", UUID.randomUUID().toString(), "secret", "do-not-leak"));
        when(eventRepository.findAll()).thenReturn(List.of(processed, pending));

        List<PlatformPaymentEventResponse> result = service.getPaymentEvents(
                null, null, null, organizationId, true, null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).providerReference()).isEqualTo("ref-1");
        assertThat(result.get(0).safePayload()).containsOnlyKeys("organizationId", "kind");
        assertThat(service.getPaymentEvents("MANUAL", null, "PROCESSED", null, true, null))
                .extracting(PlatformPaymentEventResponse::id).containsExactly(processed.getId());
    }

    @Test
    @SuppressWarnings("unchecked")
    void reconciliationReportsPendingPaymentsWithSafeReasonAndNoReplay() {
        Payment payment = payment("PENDING", "ref-1", Map.of("secret", "hidden"));
        TypedQuery<Payment> query = mock(TypedQuery.class);
        when(adminEntityManager.createQuery(anyString(), eq(Payment.class))).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of(payment));
        when(eventRepository.findByProviderAndProviderReferenceOrderByCreatedAtDesc("MANUAL", "ref-1"))
                .thenReturn(List.of(event("SUCCESS", "ref-1", true,
                        Map.of("secret", "hidden", "message", "ok"))));

        List<PlatformPaymentReconciliationResponse> result = service.getPaymentReconciliation();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).paymentStatus()).isEqualTo("PENDING");
        assertThat(result.get(0).latestEventStatus()).isEqualTo("SUCCESS");
        assertThat(result.get(0).reason()).contains("still PENDING");
        assertThat(String.valueOf(result.get(0))).doesNotContain("hidden");
    }

    private Payment payment(String status, String reference, Map<String, Object> metadata) {
        return Payment.builder()
                .id(paymentId)
                .organizationId(organizationId)
                .amount(new BigDecimal("100.00"))
                .currency("NGN")
                .status(status)
                .provider("MANUAL")
                .providerReference(reference)
                .metadata(metadata)
                .createdAt(OffsetDateTime.now())
                .build();
    }

    private SubscriptionPaymentEvent event(String status, String reference, boolean processed,
                                            Map<String, Object> payload) {
        return SubscriptionPaymentEvent.builder()
                .id(UUID.randomUUID())
                .provider("MANUAL")
                .providerReference(reference)
                .status(status)
                .payload(payload)
                .processedAt(processed ? OffsetDateTime.now() : null)
                .createdAt(OffsetDateTime.now())
                .build();
    }
}
