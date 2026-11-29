package com.empuci.school_mgt_system.modules.finance.service;

import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The school's single base currency. Stored in the organization branding config
 * so every school and parent screen reads the same value through useLocale().
 */
@Service
@RequiredArgsConstructor
public class SchoolCurrencyService {

    private static final Map<String, String[]> CURRENCIES = new LinkedHashMap<>();
    static {
        CURRENCIES.put("NGN", new String[]{"₦", "en-NG"});
        CURRENCIES.put("USD", new String[]{"$", "en-US"});
        CURRENCIES.put("GBP", new String[]{"£", "en-GB"});
        CURRENCIES.put("EUR", new String[]{"€", "de-DE"});
        CURRENCIES.put("KES", new String[]{"KSh", "en-KE"});
        CURRENCIES.put("GHS", new String[]{"GH₵", "en-GH"});
        CURRENCIES.put("ZAR", new String[]{"R", "en-ZA"});
        CURRENCIES.put("CAD", new String[]{"CA$", "en-CA"});
    }

    private final OrganizationRepository organizationRepository;

    public record Currency(String code, String symbol, String locale) {}

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public Currency get(UUID organizationId) {
        Map<String, Object> localization = localization(organizationId);
        String code = string(localization.get("currency"), "NGN").toUpperCase(Locale.ROOT);
        String[] meta = CURRENCIES.getOrDefault(code, CURRENCIES.get("NGN"));
        return new Currency(code,
                string(localization.get("currencySymbol"), meta[0]),
                string(localization.get("locale"), meta[1]));
    }

    /** Used by Paystack so the charged currency matches the school's displayed currency. */
    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public String code(UUID organizationId) {
        return get(organizationId).code();
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public Currency save(UUID organizationId, String requestedCode) {
        if (requestedCode == null || requestedCode.isBlank()) {
            throw new IllegalArgumentException("Currency is required.");
        }
        String code = requestedCode.trim().toUpperCase(Locale.ROOT);
        String[] meta = CURRENCIES.get(code);
        if (meta == null) {
            throw new IllegalArgumentException("Unsupported currency: " + code);
        }
        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new IllegalArgumentException("School not found."));

        Map<String, Object> branding = organization.getBrandingConfig() == null
                ? new HashMap<>() : new HashMap<>(organization.getBrandingConfig());
        Object existing = branding.get("localization");
        Map<String, Object> localization = existing instanceof Map<?, ?> map
                ? new HashMap<>(cast(map)) : new HashMap<>();
        localization.put("currency", code);
        localization.put("currencySymbol", meta[0]);
        localization.put("locale", meta[1]);
        branding.put("localization", localization);
        organization.setBrandingConfig(branding);
        organizationRepository.save(organization);

        return new Currency(code, meta[0], meta[1]);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> cast(Map<?, ?> map) {
        return (Map<String, Object>) map;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> localization(UUID organizationId) {
        Organization organization = organizationRepository.findById(organizationId).orElse(null);
        if (organization == null || organization.getBrandingConfig() == null) return Map.of();
        Object value = organization.getBrandingConfig().get("localization");
        return value instanceof Map<?, ?> map ? cast(map) : Map.of();
    }

    private static String string(Object value, String fallback) {
        return value == null || value.toString().isBlank() ? fallback : value.toString();
    }
}
