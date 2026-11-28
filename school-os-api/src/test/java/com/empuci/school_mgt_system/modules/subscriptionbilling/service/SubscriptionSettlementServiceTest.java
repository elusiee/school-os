package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.entity.Plan;
import com.empuci.school_mgt_system.modules.admin.entity.Subscription;
import com.empuci.school_mgt_system.modules.admin.entity.SubscriptionPaymentEvent;
import com.empuci.school_mgt_system.modules.admin.repository.PaymentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.PlanRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionInstalmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionPaymentEventRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.PaymentVerification;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.SubscriptionPaymentProvider;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SubscriptionSettlementServiceTest {

    private static final UUID ORG = UUID.randomUUID();
    private static final UUID PLAN_ID = UUID.randomUUID();
    private static final String REFERENCE = "SUB-REF-1";

    @Mock private PaymentRepository paymentRepository;
    @Mock private PlanRepository planRepository;
    @Mock private SubscriptionRepository subscriptionRepository;
    @Mock private SubscriptionPaymentEventRepository eventRepository;
    @Mock private SubscriptionInstalmentRepository instalmentRepository;
    @Mock private SubscriptionPaymentProviderRegistry registry;
    @Mock private SubscriptionPaymentProvider provider;
    @Mock private PlanEntitlementService entitlementService;

    private SubscriptionSettlementService service;
    private Payment payment;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(registry.resolve("TEST")).thenReturn(provider);
        when(provider.code()).thenReturn("TEST");
        when(eventRepository.findByProviderAndProviderReference("TEST", REFERENCE))
                .thenReturn(Optional.empty());
        payment = Payment.builder()
                .organizationId(ORG)
                .amount(new BigDecimal("10.00"))
                .currency("NGN")
                .status("PENDING")
                .provider("TEST")
                .providerReference(REFERENCE)
                .metadata(Map.of(
                        "kind", "SUBSCRIPTION",
                        "organizationId", ORG.toString(),
                        "planId", PLAN_ID.toString(),
                        "durationMonths", 2))
                .build();
        when(paymentRepository.findByProviderAndProviderReference("TEST", REFERENCE))
                .thenReturn(Optional.of(payment));
        when(planRepository.findById(PLAN_ID)).thenReturn(Optional.of(
                Plan.builder().id(PLAN_ID).name("Pro").build()));
        when(subscriptionRepository.findByOrganizationId(ORG)).thenReturn(List.of());
        when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(invocation -> {
            Subscription subscription = invocation.getArgument(0);
            subscription.setId(UUID.randomUUID());
            return subscription;
        });
        service = new SubscriptionSettlementService(
                paymentRepository, planRepository, subscriptionRepository,
                eventRepository, instalmentRepository, registry, entitlementService);
    }

    @Test
    void successfulVerificationActivatesOneSubscription() {
        when(provider.verify(payment)).thenReturn(new PaymentVerification(
                REFERENCE, "success", new BigDecimal("10.00"), "NGN", true));

        service.settle("TEST", new WebhookPayload("charge.success", REFERENCE, "success", Map.of("id", 1)));

        ArgumentCaptor<Subscription> subscription = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionRepository).save(subscription.capture());
        assertEquals("ACTIVE", subscription.getValue().getStatus());
        assertEquals(PLAN_ID, subscription.getValue().getPlan().getId());
        assertEquals("SUCCESS", payment.getStatus());
        assertNotNull(payment.getSubscription());
        assertNotNull(payment.getPaidAt());
        verify(entitlementService).evict(ORG);

        ArgumentCaptor<SubscriptionPaymentEvent> event = ArgumentCaptor.forClass(SubscriptionPaymentEvent.class);
        verify(eventRepository).save(event.capture());
        assertEquals("SUCCESS", event.getValue().getStatus());
    }

    @Test
    void duplicateEventIsIgnored() {
        when(eventRepository.findByProviderAndProviderReference("TEST", REFERENCE))
                .thenReturn(Optional.of(SubscriptionPaymentEvent.builder().status("SUCCESS").build()));

        service.settle("TEST", new WebhookPayload("charge.success", REFERENCE, "success", Map.of()));

        verifyNoInteractions(paymentRepository, subscriptionRepository, entitlementService);
    }

    @Test
    void amountMismatchMarksPaymentFailed() {
        when(provider.verify(payment)).thenReturn(new PaymentVerification(
                REFERENCE, "success", new BigDecimal("99.00"), "NGN", true));

        service.settle("TEST", new WebhookPayload("charge.success", REFERENCE, "success", Map.of()));

        assertEquals("FAILED", payment.getStatus());
        verify(subscriptionRepository, never()).save(any());
        verify(entitlementService, never()).evict(any());
        ArgumentCaptor<SubscriptionPaymentEvent> event = ArgumentCaptor.forClass(SubscriptionPaymentEvent.class);
        verify(eventRepository).save(event.capture());
        assertEquals("FAILED", event.getValue().getStatus());
    }

    @Test
    void nonSubscriptionPaymentIsIgnored() {
        payment.setMetadata(Map.of("kind", "FEE_PAYMENT"));

        service.settle("TEST", new WebhookPayload("charge.success", REFERENCE, "success", Map.of()));

        verifyNoInteractions(entitlementService);
        verify(subscriptionRepository, never()).save(any());
        ArgumentCaptor<SubscriptionPaymentEvent> event = ArgumentCaptor.forClass(SubscriptionPaymentEvent.class);
        verify(eventRepository).save(event.capture());
        assertEquals("IGNORED", event.getValue().getStatus());
    }
}
