package com.empuci.school_mgt_system.common.notification;

import com.empuci.school_mgt_system.common.notification.dto.MessageChannel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.*;

/**
 * Sends ONE SMS / WhatsApp message through the tenant's configured gateway,
 * falling back sequentially to other tenant-configured gateways if the primary fails.
 *
 * <p>All settings are looked up dynamically at runtime via TenantContext. If a tenant
 * has not configured a gateway, a delivery exception is thrown immediately.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PhoneGatewayClient {

    private static final List<String> PROVIDERS =
            List.of("TWILIO", "SENDCHAMP", "AFRICAS_TALKING", "TERMII");

    private final RestClient restClient = RestClient.create();
    private final TenantNotificationSettingsService settingsService;

    /**
     * @return the name of the provider that accepted the message
     * @throws IllegalStateException if every provider failed or configurations are absent
     */
    public String send(MessageChannel channel, String rawPhone, String message) {
        if (channel != MessageChannel.SMS && channel != MessageChannel.WHATSAPP) {
            throw new IllegalArgumentException("Phone gateway cannot send channel " + channel);
        }

        String phone = formatNigerianPhoneNumber(rawPhone);
        if (phone.isBlank()) {
            throw new IllegalArgumentException("Phone number is empty");
        }

        // 1. Fetch dynamic settings for the active tenant context
        Map<String, String> smsConfig = settingsService.getSettingsForGroup("SMS");

        String tenantActiveProvider = smsConfig.get("SMS_ACTIVE_PROVIDER");
        String primary = tenantActiveProvider == null ? "TWILIO" : tenantActiveProvider.trim().toUpperCase(Locale.ROOT);

        List<String> order = new ArrayList<>();
        order.add(primary);
        for (String provider : PROVIDERS) {
            if (!provider.equals(primary)) order.add(provider);
        }

        List<String> errors = new ArrayList<>();
        for (String provider : order) {
            try {
                dispatch(provider, channel, phone, message, smsConfig);
                if (!provider.equals(primary)) {
                    log.warn("{} to {} delivered through tenant fallback provider {}", channel, phone, provider);
                }
                return provider;
            } catch (Exception e) {
                errors.add(provider + ": " + e.getMessage());
            }
        }
        throw new IllegalStateException("All tenant gateways failed -> " + String.join(" | ", errors));
    }

    private void dispatch(String provider, MessageChannel channel, String phone, String message, Map<String, String> config) {
        boolean whatsapp = channel == MessageChannel.WHATSAPP;
        switch (provider) {
            case "TWILIO" -> {
                requireConfigured(config.get("TWILIO_BASE_URL"), "Twilio");
                twilio(phone, message, whatsapp, config);
            }
            case "SENDCHAMP" -> {
                requireConfigured(config.get("SENDCHAMP_BASE_URL"), "Sendchamp");
                sendchamp(phone, message, whatsapp, config);
            }
            case "AFRICAS_TALKING" -> {
                requireConfigured(config.get("AT_BASE_URL"), "Africa's Talking");
                africasTalking(phone, message, config);
            }
            case "TERMII" -> {
                requireConfigured(config.get("TERMII_BASE_URL"), "Termii");
                termii(phone, message, whatsapp, config);
            }
            default -> throw new IllegalStateException("Unknown tenant provider config: " + provider);
        }
    }

    private static void requireConfigured(String baseUrl, String name) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException(name + " is not configured by the tenant");
        }
    }

    private void twilio(String phone, String message, boolean whatsapp, Map<String, String> config) {
        String accountSid = config.get("TWILIO_ACCOUNT_SID");
        String authToken = config.get("TWILIO_AUTH_TOKEN");
        String baseUrl = config.get("TWILIO_BASE_URL");
        String whatsappSender = config.get("TWILIO_WHATSAPP_SENDER_ID");
        String smsSender = config.get("TWILIO_SMS_SENDER_ID");

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("To", (whatsapp ? "whatsapp:+" : "+") + phone);
        form.add("From", whatsapp ? whatsappSender : smsSender);
        form.add("Body", message);

        restClient.post()
                .uri(String.format("%s/Accounts/%s/Messages.json", baseUrl, accountSid))
                .headers(h -> h.setBasicAuth(accountSid, authToken))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .toBodilessEntity();
    }

    private void sendchamp(String phone, String message, boolean whatsapp, Map<String, String> config) {
        String baseUrl = config.get("SENDCHAMP_BASE_URL");
        String apiKey = config.get("SENDCHAMP_API_KEY");
        String senderId = config.get("SENDCHAMP_SENDER_ID");

        Map<String, Object> body = new HashMap<>();
        String path;
        if (whatsapp) {
            body.put("recipient", List.of(phone));
            body.put("sender", senderId);
            body.put("message", message);
            body.put("type", "text");
            path = "/whatsapp/message/send";
        } else {
            body.put("to", List.of(phone));
            body.put("message", message);
            body.put("sender_name", senderId);
            body.put("route", "generic");
            path = "/sms/send";
        }

        restClient.post()
                .uri(baseUrl + path)
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    private void africasTalking(String phone, String message, Map<String, String> config) {
        String baseUrl = config.get("AT_BASE_URL");
        String username = config.get("AT_USERNAME");
        String apiKey = config.get("AT_API_KEY");
        String senderId = config.get("AT_SMS_SENDER_ID");

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("username", username);
        form.add("to", "+" + phone);
        form.add("message", message);
        if (senderId != null && !senderId.isBlank() && !"sandbox".equalsIgnoreCase(username)) {
            form.add("from", senderId.trim());
        }

        restClient.post()
                .uri(baseUrl + "/messaging")
                .header("apiKey", apiKey)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .toBodilessEntity();
    }

    private void termii(String phone, String message, boolean whatsapp, Map<String, String> config) {
        String baseUrl = config.get("TERMII_BASE_URL");
        String apiKey = config.get("TERMII_API_KEY");
        String senderId = config.get("TERMII_SENDER_ID");

        Map<String, Object> body = new HashMap<>();
        body.put("api_key", apiKey);
        body.put("to", phone);
        body.put("from", senderId);
        if (whatsapp) {
            body.put("channel", "whatsapp");
            body.put("type", "text");
            body.put("message", Map.of("text", message));
        } else {
            body.put("sms", message);
            body.put("type", "plain");
            body.put("channel", "generic");
        }

        restClient.post()
                .uri(baseUrl + "/api/sms/send")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    /** Standardizes Nigerian handles into E.164 digits: 0803... / 234803... / 803... -> 234803... */
    static String formatNigerianPhoneNumber(String phone) {
        if (phone == null) return "";
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.startsWith("0") && digits.length() == 11) {
            return "234" + digits.substring(1);
        }
        if (digits.startsWith("234") && digits.length() == 13) {
            return digits;
        }
        if (digits.length() == 10) {
            return "234" + digits;
        }
        return digits;
    }
}
