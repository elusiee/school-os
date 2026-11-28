package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.dto.request.SubscriptionCheckoutRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.SubscriptionCheckoutResponse;
import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.repository.PaymentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.CheckoutRequest;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.CheckoutSession;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.SubscriptionPaymentProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SubscriptionCheckoutServiceTest {

    private static final UUID ORG = UUID.randomUUID();
    private static final UUID PLAN_ID = UUID.randomUUID();

    @Mock private PaymentRepository paymentRepository;
    @Mock private PlanRepository planRepository;
    @Mock private SubscriptionPaymentProviderRegistry providerRegistry;
    @Mock private SubscriptionPaymentProvider provider;
    @Mock private SubscriptionBillingSettingsService settings;
    @Mock private PlatformAuditLogService auditLogService;

    private SubscriptionCheckoutService service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(planRepository.findById(PLAN_ID)).thenReturn(Optional.of(Plan.builder()
                .id(PLAN_ID)
                .name("Pro")
                .price(new BigDecimal("10.00"))
                .currency("NGN")
                .isActive(true)
                .build()));
        when(provider.code()).thenReturn("TEST");
        when(providerRegistry.resolve(any())).thenReturn(provider);
        when(settings.currency()).thenReturn("NGN");
        when(settings.callbackUrl()).thenReturn("https://admin.test/callback");
        when(settings.returnUrl()).thenReturn("https://admin.test/return");
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> {
            Payment payment = invocation.getArgument(0);
            payment.setId(UUID.randomUUID());
            return payment;
        });
        service = new SubscriptionCheckoutService(
                paymentRepository, planRepository, providerRegistry, settings, auditLogService);
    }

    @Test
    void checkoutCreatesPendingPaymentWithSubscriptionMetadata() {
        when(provider.initiate(any(CheckoutRequest.class)))
                .thenReturn(new CheckoutSession("SUB-REF-1", "https://pay.test/session", "PENDING"));

        SubscriptionCheckoutResponse response = service.checkout(
                new SubscriptionCheckoutRequest(ORG, PLAN_ID, 3, "TEST", "billing@test.com"));

        assertEquals("PENDING", response.status());
        assertEquals("https://pay.test/session", response.checkoutUrl());
        assertEquals(new BigDecimal("30.00"), response.amount());
        assertEquals("NGN", response.currency());

        ArgumentCaptor<CheckoutRequest> request = ArgumentCaptor.forClass(CheckoutRequest.class);
        verify(provider).initiate(request.capture());
        assertEquals(new BigDecimal("30.00"), request.getValue().amount());
        assertEquals("billing@test.com", request.getValue().email());
        assertEquals("SUBSCRIPTION", request.getValue().metadata().get("kind"));
        assertEquals(PLAN_ID.toString(), request.getValue().metadata().get("planId"));
        assertEquals(3, request.getValue().metadata().get("durationMonths"));

        ArgumentCaptor<Payment> payment = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(payment.capture());
        assertEquals("PENDING", payment.getValue().getStatus());
        assertEquals("TEST", payment.getValue().getProvider());
        assertEquals("SUB-REF-1", payment.getValue().getProviderReference());
        assertEquals("https://pay.test/session", payment.getValue().getMetadata().get("checkoutUrl"));
    }

    @Test
    void checkoutWritesItsSuccessAuditInsideTheMutation() {
        UUID actor = UUID.randomUUID();
        when(provider.initiate(any(CheckoutRequest.class)))
                .thenReturn(new CheckoutSession("SUB-REF-2", null, "PENDING"));

        SubscriptionCheckoutResponse response = service.checkout(
                new SubscriptionCheckoutRequest(ORG, PLAN_ID, 1, "TEST", null), actor);

        verify(auditLogService).record(eq(actor), eq(ORG), isNull(), eq("SUBSCRIPTION_CHECKOUT_STARTED"),
                eq("PAYMENT"), eq(response.paymentId()), anyString(), isNull(), isNull(),
                argThat(metadata -> metadata.containsKey("organizationId")
                        && metadata.containsKey("planId")
                        && metadata.containsKey("durationMonths")), eq(true));
    }

    @Test
    void auditFailurePropagatesSoCheckoutCannotCommitWithoutItsAudit() {
        when(provider.initiate(any(CheckoutRequest.class)))
                .thenReturn(new CheckoutSession("SUB-REF-3", null, "PENDING"));
        doThrow(new IllegalStateException("audit unavailable")).when(auditLogService)
                .record(any(), any(), any(), anyString(), anyString(), any(), anyString(), any(), any(), anyMap(), eq(true));

        assertThrows(IllegalStateException.class, () -> service.checkout(
                new SubscriptionCheckoutRequest(ORG, PLAN_ID, 1, "TEST", null)));
        // The exception escapes the @Transactional method, so Spring rolls the
        // payment insert back instead of leaving an unaudited checkout behind.
    }

    @Test
    void rejectsInactivePlan() {
        when(planRepository.findById(PLAN_ID)).thenReturn(Optional.of(Plan.builder()
                .id(PLAN_ID).name("Legacy").isActive(false).build()));

        assertThrows(IllegalArgumentException.class, () -> service.checkout(
                new SubscriptionCheckoutRequest(ORG, PLAN_ID, 1, "TEST", null)));
        verifyNoInteractions(provider);
    }
}
