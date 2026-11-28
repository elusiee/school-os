package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.admin.repository.PaymentRepository;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.PaymentVerification;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.SubscriptionPaymentProvider;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubscriptionCallbackVerificationServiceTest {

    private static final UUID ORG = UUID.randomUUID();
    private static final String REFERENCE = "SUB-CALLBACK-TEST";

    @Mock private PaymentRepository paymentRepository;
    @Mock private SubscriptionPaymentProviderRegistry providerRegistry;
    @Mock private SubscriptionSettlementService settlementService;
    @Mock private SubscriptionBillingSettingsService settings;
    @Mock private PlatformAuditLogService auditLogService;
    @Mock private SubscriptionPaymentProvider provider;

    @InjectMocks private SubscriptionCallbackVerificationService service;

    private Payment payment;

    @BeforeEach
    void setUp() {
        payment = Payment.builder()
                .id(UUID.randomUUID())
                .organizationId(ORG)
                .provider("PAYSTACK")
                .providerReference(REFERENCE)
                .status("PENDING")
                .amount(new BigDecimal("1500.00"))
                .currency("NGN")
                .metadata(Map.of("kind", "SUBSCRIPTION"))
                .build();
        when(paymentRepository.findByProviderReference(REFERENCE)).thenReturn(Optional.of(payment));
        org.mockito.Mockito.lenient().when(providerRegistry.resolve("PAYSTACK")).thenReturn(provider);
        org.mockito.Mockito.lenient().when(provider.code()).thenReturn("PAYSTACK");
        org.mockito.Mockito.lenient().when(provider.available()).thenReturn(true);
    }

    @Test
    void verifiedPaymentIsSettled() {
        when(provider.verify(payment)).thenReturn(new PaymentVerification(
                REFERENCE, "success", new BigDecimal("1500.00"), "NGN", true));

        assertEquals(SubscriptionCallbackVerificationService.Result.SETTLED, service.verify(ORG, REFERENCE));

        ArgumentCaptor<WebhookPayload> captor = ArgumentCaptor.forClass(WebhookPayload.class);
        verify(settlementService).settle(eq("PAYSTACK"), captor.capture());
        assertEquals("callback.verify", captor.getValue().event());
        assertEquals(REFERENCE, captor.getValue().reference());
    }

    @Test
    void unverifiedPaymentStaysPendingAndIsNotFailed() {
        when(provider.verify(payment)).thenReturn(new PaymentVerification(
                REFERENCE, "pending", new BigDecimal("1500.00"), "NGN", false));

        assertEquals(SubscriptionCallbackVerificationService.Result.PENDING, service.verify(ORG, REFERENCE));
        assertEquals("PENDING", payment.getStatus());
        verify(settlementService, never()).settle(anyString(), any());
    }

    @Test
    void amountMismatchIsNotSettled() {
        when(provider.verify(payment)).thenReturn(new PaymentVerification(
                REFERENCE, "success", new BigDecimal("999.00"), "NGN", true));

        assertEquals(SubscriptionCallbackVerificationService.Result.PENDING, service.verify(ORG, REFERENCE));
        verify(settlementService, never()).settle(anyString(), any());
    }

    @Test
    void otherSchoolsPaymentIsNotSettled() {
        assertEquals(SubscriptionCallbackVerificationService.Result.NOT_FOUND,
                service.verify(UUID.randomUUID(), REFERENCE));
        verify(providerRegistry, never()).resolve(anyString());
        verify(settlementService, never()).settle(anyString(), any());
    }

    @Test
    void alreadySettledPaymentIsNotReVerified() {
        payment.setStatus("SUCCESS");

        assertEquals(SubscriptionCallbackVerificationService.Result.SETTLED, service.verify(ORG, REFERENCE));
        verify(provider, never()).verify(any());
        verify(settlementService, never()).settle(anyString(), any());
    }

    @Test
    void nonSubscriptionPaymentIsIgnored() {
        payment.setMetadata(Map.of("kind", "FINANCE"));

        assertEquals(SubscriptionCallbackVerificationService.Result.NOT_FOUND, service.verify(ORG, REFERENCE));
        verify(settlementService, never()).settle(anyString(), any());
    }

    @Test
    void adminPathRecordsAudit() {
        when(provider.verify(payment)).thenReturn(new PaymentVerification(
                REFERENCE, "success", new BigDecimal("1500.00"), "NGN", true));
        UUID adminId = UUID.randomUUID();

        assertEquals(SubscriptionCallbackVerificationService.Result.SETTLED, service.verify(null, REFERENCE, adminId));
        verify(auditLogService).record(eq(adminId), any(), any(), eq("PAYMENT_CALLBACK_VERIFIED"),
                eq("PAYMENT"), any(), anyString(), any(), any(), any(), eq(true));
    }
}
