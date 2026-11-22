package com.empuci.school_mgt_system.modules.subscriptionbilling.controller;

import com.empuci.school_mgt_system.modules.subscriptionbilling.api.SubscriptionPaymentProvider;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionPaymentProviderRegistry;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionSettlementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SubscriptionWebhookControllerTest {

    @Mock private SubscriptionPaymentProviderRegistry registry;
    @Mock private SubscriptionPaymentProvider provider;
    @Mock private SubscriptionSettlementService settlement;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        when(registry.resolve("TEST")).thenReturn(provider);
        when(provider.code()).thenReturn("TEST");
        when(provider.isValidWebhookSignature(any(byte[].class), any())).thenReturn(true);
        when(provider.parseWebhook(any(byte[].class)))
                .thenReturn(new WebhookPayload("charge.success", "SUB-1", "success", java.util.Map.of()));
        mockMvc = MockMvcBuilders.standaloneSetup(
                new SubscriptionWebhookController(registry, settlement)).build();
    }

    @Test
    void rejectsUnsignedWebhook() throws Exception {
        when(provider.isValidWebhookSignature(any(byte[].class), any())).thenReturn(false);

        mockMvc.perform(post("/api/v1/public/billing/webhooks/TEST")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(settlement);
    }

    @Test
    void settlesSignedWebhook() throws Exception {
        mockMvc.perform(post("/api/v1/public/billing/webhooks/TEST")
                        .header("x-subscription-signature", "valid")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());
        verify(settlement).settle(eq("TEST"), any(WebhookPayload.class));
    }
}
