package com.empuci.school_mgt_system.modules.subscriptionbilling.provider;

import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionBillingSettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PaystackSubscriptionPaymentProviderTest {

    private static final String SECRET = "test-key";

    private PaystackSubscriptionPaymentProvider provider;

    @BeforeEach
    void setUp() {
        SubscriptionBillingSettingsService settings = mock(SubscriptionBillingSettingsService.class);
        when(settings.paystackSecretKey()).thenReturn(SECRET);
        when(settings.paystackWebhookSecret()).thenReturn(SECRET);
        when(settings.paystackInitializeUrl()).thenReturn("https://api.paystack.co/transaction/initialize");
        when(settings.paystackVerifyUrl()).thenReturn("https://api.paystack.co/transaction/verify/");
        provider = new PaystackSubscriptionPaymentProvider(new RestTemplate(), settings);
    }

    @Test
    void acceptsValidSignatureAndRejectsBadOnes() throws Exception {
        byte[] body = "{\"event\":\"charge.success\"}".getBytes(StandardCharsets.UTF_8);
        String valid = hmac(body, SECRET);

        assertTrue(provider.isValidWebhookSignature(body, valid));
        assertFalse(provider.isValidWebhookSignature(body, "deadbeef"));
        assertFalse(provider.isValidWebhookSignature(body, ""));
        assertFalse(provider.isValidWebhookSignature(new byte[0], valid));
    }

    @Test
    void acceptsCurrentSigningSecretHeader() throws Exception {
        byte[] body = "{\"event\":\"charge.success\"}".getBytes(StandardCharsets.UTF_8);
        long t = System.currentTimeMillis() / 1000L;
        String sig = hmac((t + ".").getBytes(StandardCharsets.UTF_8), body, SECRET);
        String header = "t=" + t + ",v1=whk_test:" + sig;

        assertTrue(provider.isValidWebhookSignature(body, header));
        assertFalse(provider.isValidWebhookSignature(body, "t=" + (t - 1000) + ",v1=whk_test:" + sig));
        assertFalse(provider.isValidWebhookSignature(body, "t=" + t + ",v1=whk_test:deadbeef"));
    }

    @Test
    void parsesProviderPayloadIntoNeutralEvent() {
        byte[] body = ("{\"event\":\"charge.success\",\"data\":{\"reference\":\"SUB-1\","
                + "\"status\":\"success\",\"amount\":1000,\"currency\":\"NGN\"}}")
                .getBytes(StandardCharsets.UTF_8);

        WebhookPayload payload = provider.parseWebhook(body);

        assertEquals("charge.success", payload.event());
        assertEquals("SUB-1", payload.reference());
        assertEquals("success", payload.status());
        assertNotNull(payload.raw());
    }

    @Test
    void rejectsMalformedPayload() {
        assertThrows(IllegalArgumentException.class,
                () -> provider.parseWebhook("not json".getBytes(StandardCharsets.UTF_8)));
    }

    private String hmac(byte[] body, String secret) throws Exception {
        return hmac(new byte[0], body, secret);
    }

    private String hmac(byte[] prefix, byte[] body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA512");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
        mac.update(prefix);
        StringBuilder result = new StringBuilder();
        for (byte b : mac.doFinal(body)) {
            result.append(String.format("%02x", b & 0xff));
        }
        return result.toString();
    }
}
