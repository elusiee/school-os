package com.empuci.school_mgt_system.modules.finance.service;

import com.empuci.school_mgt_system.config.PaystackConfig;
import com.empuci.school_mgt_system.modules.finance.dto.response.TransactionInitResponse;
import com.empuci.school_mgt_system.modules.finance.entity.Transaction;
import com.empuci.school_mgt_system.modules.finance.model.PaymentGatewayStrategy;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.core.ParameterizedTypeReference;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaystackGatewayStrategy implements PaymentGatewayStrategy {

    private final PaystackConfig paystackConfig;
    private final SchoolPaymentSettingsService paymentSettings;
    private final SchoolCurrencyService currencyService;
    private final RestTemplate restTemplate = new RestTemplate();
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper =
            new com.fasterxml.jackson.databind.ObjectMapper();

    private static final String INITIALIZE_URL = "https://api.paystack.co/transaction/initialize";
    private static final String VERIFY_URL = "https://api.paystack.co/transaction/verify/";

    @Override
    public boolean supports(String gatewayName) {
        return "PAYSTACK".equalsIgnoreCase(gatewayName);
    }

    @Override
    public TransactionInitResponse initializeCheckout(Transaction transaction, User payer, long amountInKobo) {
        return initializeCheckout(transaction, payer, amountInKobo, null);
    }

    @Override
    public TransactionInitResponse initializeCheckout(
            Transaction transaction, User payer, long amountInKobo, String callbackUrl) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(secretKey(transaction.getOrganization() == null
                ? null : transaction.getOrganization().getId()));
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("email", payer.getEmail());
        body.put("amount", amountInKobo);
        body.put("currency", currencyCode(transaction.getOrganization() == null
                ? null : transaction.getOrganization().getId()));
        body.put("reference", transaction.getPaymentReference());
        if (callbackUrl != null && !callbackUrl.isBlank()) {
            body.put("callback_url", callbackUrl);
        }
        body.put("metadata", Map.of("transaction_id", transaction.getId().toString()));

        HttpEntity<Map<String, Object>> entity =
                new HttpEntity<>(body, headers);

        try {
            Map<?, ?> response = restTemplate.postForObject(INITIALIZE_URL, entity, Map.class);
            if (response == null || !Boolean.TRUE.equals(response.get("status"))) {
                throw new IllegalStateException("Paystack rejected checkout initialization");
            }

            Object dataObject = response.get("data");

            if (!(dataObject instanceof Map<?, ?> data)) {
                throw new IllegalStateException(
                        "Paystack returned an invalid initialization response"
                );
            }

            Object urlObject = data.get("authorization_url");

            if (!(urlObject instanceof String authorizationUrl)
                    || authorizationUrl.isBlank()) {
                throw new IllegalStateException(
                        "Paystack response did not contain an authorization URL"
                );
            }

            return new TransactionInitResponse(
                    transaction.getId(),
                    authorizationUrl,
                    transaction.getAmount(),
                    transaction.getPaymentReference()
            );
        } catch (HttpClientErrorException e) {
            String providerMessage = e.getResponseBodyAsString();
            try {
                Map<?, ?> parsed = objectMapper.readValue(providerMessage, Map.class);
                Object message = parsed.get("message");
                if (message != null) providerMessage = message.toString();
            } catch (Exception ignored) {
                // keep the raw provider body when it is not JSON
            }
            if (providerMessage.length() > 200) providerMessage = providerMessage.substring(0, 200);
            throw new org.springframework.web.server.ResponseStatusException(
                    e.getStatusCode(), "Paystack rejected checkout: " + providerMessage, e);
        } catch (RestClientException e) {
            throw new RuntimeException("Paystack provider API endpoint connectivity failed: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean isValidSignature(byte[] rawBody, String signature) {
        if (rawBody == null || signature == null || signature.isBlank()) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(secretKey(TenantContext.getOrganizationId()).getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            String expected = HexFormat.of().formatHex(mac.doFinal(rawBody));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), signature.getBytes(StandardCharsets.US_ASCII));
        } catch (Exception ex) {
            log.error("Unable to validate Paystack signature", ex);
            return false;
        }
    }

    @Override
    public boolean verifyTransactionSettlement(String paymentReference, Transaction pendingTx) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(secretKey(pendingTx.getOrganization() == null
                ? null : pendingTx.getOrganization().getId()));

        try {
            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    VERIFY_URL + paymentReference,
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    new ParameterizedTypeReference<>() {}
            );

            Map<String, Object> verification = response.getBody();
            if (verification == null || !Boolean.TRUE.equals(verification.get("status"))) {
                return false;
            }

            Object dataObject = verification.get("data");

            if (!(dataObject instanceof Map<?, ?> verifiedData)) {
                return false;
            }

            BigDecimal expectedKoboAmount = pendingTx.getAmount().multiply(new BigDecimal("100"));
            BigDecimal rawAmount = new BigDecimal(String.valueOf(verifiedData.get("amount")));

            return "success".equalsIgnoreCase(String.valueOf(verifiedData.get("status")))
                    && paymentReference.equals(verifiedData.get("reference"))
                    && currencyCode(pendingTx.getOrganization() == null
                        ? null : pendingTx.getOrganization().getId())
                        .equalsIgnoreCase(String.valueOf(verifiedData.get("currency")))
                    && rawAmount.compareTo(expectedKoboAmount) == 0;
        } catch (Exception e) {
            log.error("Error executing background transaction lookup step with Paystack for ref: {}", paymentReference, e);
            return false;
        }
    }

    private String currencyCode(UUID organizationId) {
        return organizationId == null ? "NGN" : currencyService.code(organizationId);
    }

    /** School-owned credentials take precedence over the deployment-wide fallback key. */
    private String secretKey(UUID organizationId) {
        if (organizationId != null) {
            String schoolKey = paymentSettings.paystackSecretKey(organizationId);
            if (schoolKey != null && !schoolKey.isBlank()) return schoolKey;
        }
        return paystackConfig.getSecretKey() == null ? "" : paystackConfig.getSecretKey();
    }
}
