package com.empuci.school_mgt_system.modules.subscriptionbilling.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.empuci.school_mgt_system.modules.admin.entity.Payment;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.CheckoutRequest;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.CheckoutSession;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.PaymentVerification;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.SubscriptionPaymentProvider;
import com.empuci.school_mgt_system.modules.subscriptionbilling.api.WebhookPayload;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.SubscriptionBillingSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Standalone Paystack adapter for subscriptions only.
 *
 * <p>This class does not import or delegate to {@code modules.finance}. It is one
 * implementation behind {@link SubscriptionPaymentProvider}; adding another
 * provider means adding another bean, not changing checkout or settlement code.</p>
 */
@Component
@RequiredArgsConstructor
public class PaystackSubscriptionPaymentProvider implements SubscriptionPaymentProvider {

    public static final String CODE = "PAYSTACK";

    private final RestTemplate restTemplate;
    private final SubscriptionBillingSettingsService settings;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public boolean available() {
        return settings.paystackSecretKey() != null && !settings.paystackSecretKey().isBlank();
    }

    @Override
    public CheckoutSession initiate(CheckoutRequest request) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("email", request.email());
        body.put("amount", toMinorUnits(request.amount()));
        body.put("currency", request.currency());
        body.put("reference", request.reference());
        body.put("metadata", request.metadata());
        if (request.callbackUrl() != null && !request.callbackUrl().isBlank()) {
            body.put("callback_url", request.callbackUrl());
        }

        Map<String, Object> response = post(settings.paystackInitializeUrl(), body);
        if (!booleanValue(response.get("status"))) {
            throw new IllegalStateException("Payment provider rejected checkout initialization.");
        }
        Map<String, Object> data = mapValue(response.get("data"));
        Object checkoutUrl = data.get("authorization_url");
        return new CheckoutSession(
                stringValue(data.get("reference"), request.reference()),
                checkoutUrl == null ? null : checkoutUrl.toString(),
                "PENDING"
        );
    }

    @Override
    public PaymentVerification verify(Payment payment) {
        String url = settings.paystackVerifyUrl();
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("Subscription payment verify URL is not configured.");
        }
        Map<String, Object> response = get(url + payment.getProviderReference());
        Map<String, Object> data = mapValue(response.get("data"));
        String status = stringValue(data.get("status"), "");
        boolean success = booleanValue(response.get("status")) && "success".equalsIgnoreCase(status);
        return new PaymentVerification(
                stringValue(data.get("reference"), payment.getProviderReference()),
                status,
                amountFromMinorUnits(data.get("amount")),
                stringValue(data.get("currency"), payment.getCurrency()),
                success
        );
    }

    @Override
    public boolean isValidWebhookSignature(byte[] rawBody, String signature) {
        if (rawBody == null || rawBody.length == 0 || signature == null || signature.isBlank()) {
            return false;
        }
        String supplied = signature.trim();
        // Current Paystack signing secret: Paystack-Signature: t=<unix seconds>,v1=<kid>:<hex>
        if (supplied.startsWith("t=")) {
            return isValidSignedSecret(rawBody, supplied);
        }
        // Deprecated X-Paystack-Signature: hex HMAC-SHA512 of raw body with the secret key.
        String secret = settings.paystackSecretKey();
        if (secret == null || secret.isBlank()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            String expected = hex(mac.doFinal(rawBody));
            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    supplied.getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception ex) {
            return false;
        }
    }

    /** Verifies the current `whsec_` signing-secret format with a 300-second tolerance. */
    private boolean isValidSignedSecret(byte[] rawBody, String header) {
        String secret = settings.paystackWebhookSecret();
        if (secret == null || secret.isBlank()) {
            return false;
        }
        Long timestamp = null;
        java.util.List<String> signatures = new java.util.ArrayList<>();
        for (String part : header.split(",")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            String key = part.substring(0, eq).trim();
            String value = part.substring(eq + 1).trim();
            if ("t".equals(key) && timestamp == null && value.matches("\\d+")) {
                timestamp = Long.parseLong(value);
            } else if ("v1".equals(key)) {
                int colon = value.indexOf(':');
                if (colon > 0) signatures.add(value.substring(colon + 1).trim());
            }
        }
        if (timestamp == null || signatures.isEmpty()) return false;
        if (Math.abs(System.currentTimeMillis() / 1000L - timestamp) > 300) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
            String expected = hex(mac.doFinal(rawBody));
            for (String supplied : signatures) {
                if (!supplied.matches("[0-9a-f]{128}")) continue;
                if (MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                        supplied.getBytes(StandardCharsets.UTF_8))) return true;
            }
        } catch (Exception ex) {
            return false;
        }
        return false;
    }

    @Override
    public WebhookPayload parseWebhook(byte[] rawBody) {
        try {
            Map<String, Object> payload = objectMapper.readValue(rawBody, Map.class);
            Map<String, Object> data = mapValue(payload.get("data"));
            return new WebhookPayload(
                    stringValue(payload.get("event"), ""),
                    stringValue(data.get("reference"), ""),
                    stringValue(data.get("status"), ""),
                    payload
            );
        } catch (Exception ex) {
            throw new IllegalArgumentException("Malformed subscription webhook payload.", ex);
        }
    }

    private Map<String, Object> post(String url, Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(settings.paystackSecretKey());
        @SuppressWarnings("unchecked")
        Map<String, Object> response = restTemplate.postForEntity(
                url, new HttpEntity<>(body, headers), Map.class).getBody();
        return response == null ? Map.of() : response;
    }

    private Map<String, Object> get(String url) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(settings.paystackSecretKey());
        @SuppressWarnings("unchecked")
        Map<String, Object> response = restTemplate.exchange(
                url, org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(headers), Map.class).getBody();
        return response == null ? Map.of() : response;
    }

    private long toMinorUnits(BigDecimal amount) {
        return amount.multiply(BigDecimal.valueOf(100)).longValueExact();
    }

    private BigDecimal amountFromMinorUnits(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(value.toString()).divide(BigDecimal.valueOf(100));
    }

    private static boolean booleanValue(Object value) {
        return Boolean.TRUE.equals(value) || "true".equalsIgnoreCase(String.valueOf(value));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapValue(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static String stringValue(Object value, String fallback) {
        return value == null ? fallback : value.toString();
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            result.append(String.format("%02x", b & 0xff));
        }
        return result.toString();
    }
}
