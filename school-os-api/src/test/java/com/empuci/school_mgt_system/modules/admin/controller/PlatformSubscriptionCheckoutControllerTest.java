package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.request.SubscriptionCheckoutRequest;
import com.empuci.school_mgt_system.modules.admin.dto.response.SubscriptionCheckoutResponse;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.admin.service.PlatformAuditLogService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionCheckoutService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionPaymentProviderRegistry;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionBillingSettingsService;
import com.empuci.school_mgt_system.common.portal.PortalUrlBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Checkout failure auditing must never mask the real error or leak raw exception text. */
@ExtendWith(MockitoExtension.class)
class PlatformSubscriptionCheckoutControllerTest {

    @Mock private SubscriptionCheckoutService checkoutService;
    @Mock private SubscriptionPaymentProviderRegistry providerRegistry;
    @Mock private PlatformAuditLogService auditLogService;
    @Mock private PortalUrlBuilder portalUrlBuilder;
    @Mock private SubscriptionBillingSettingsService settings;

    private final UUID adminId = UUID.randomUUID();
    private final AdminAuthenticatedUser principal = new AdminAuthenticatedUser(adminId, "ops@platform.test");

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        when(settings.callbackUrl()).thenReturn("http://localhost:5174/billing/callback");
    }

    @Test
    void successDoesNotWriteASecondControllerLevelAudit() {
        PlatformSubscriptionCheckoutController controller = new PlatformSubscriptionCheckoutController(
                checkoutService, providerRegistry, auditLogService, portalUrlBuilder, settings);
        SubscriptionCheckoutRequest request = request();
        SubscriptionCheckoutResponse response = new SubscriptionCheckoutResponse(
                UUID.randomUUID(), "REF-1", "MANUAL", "PENDING", null, new BigDecimal("10"), "NGN");
        when(checkoutService.checkout(eq(request), eq(adminId), anyString())).thenReturn(response);

        var result = controller.checkout(request, principal);

        assertEquals(HttpStatus.CREATED, result.getStatusCode());
        verify(checkoutService).checkout(eq(request), eq(adminId), anyString());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void failureAuditFailureDoesNotMaskTheOriginalExceptionAndMetadataIsSanitized() {
        PlatformSubscriptionCheckoutController controller = new PlatformSubscriptionCheckoutController(
                checkoutService, providerRegistry, auditLogService, portalUrlBuilder, settings);
        SubscriptionCheckoutRequest request = request();
        IllegalArgumentException original = new IllegalArgumentException("secret=token-ABC provider-key=XYZ");
        when(checkoutService.checkout(eq(request), eq(adminId), anyString())).thenThrow(original);
        doThrow(new RuntimeException("audit storage down")).when(auditLogService)
                .record(any(), any(), any(), anyString(), anyString(), any(), anyString(), any(), any(), anyMap(), eq(false));

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> controller.checkout(request, principal));
        assertEquals(original, thrown);

        ArgumentCaptor<java.util.Map<String, Object>> metadata = ArgumentCaptor.forClass(java.util.Map.class);
        verify(auditLogService).record(eq(adminId), eq(request.organizationId()), isNull(),
                eq("SUBSCRIPTION_CHECKOUT_STARTED"), eq("PAYMENT"), isNull(), anyString(),
                isNull(), isNull(), metadata.capture(), eq(false));
        assertEquals("IllegalArgumentException", metadata.getValue().get("errorCode"));
        assertEquals(1, metadata.getValue().size());
    }

    private SubscriptionCheckoutRequest request() {
        return new SubscriptionCheckoutRequest(UUID.randomUUID(), UUID.randomUUID(), 3, "MANUAL", "billing@test.com");
    }
}
