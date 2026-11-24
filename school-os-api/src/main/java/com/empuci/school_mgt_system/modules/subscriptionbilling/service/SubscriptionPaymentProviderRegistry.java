package com.empuci.school_mgt_system.modules.subscriptionbilling.service;

import com.empuci.school_mgt_system.modules.subscriptionbilling.api.SubscriptionPaymentProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Resolves providers by stable code. New providers are discovered automatically
 * from Spring beans; checkout and settlement code only sees the interface.
 */
@Service
@RequiredArgsConstructor
public class SubscriptionPaymentProviderRegistry {

    private final List<SubscriptionPaymentProvider> providers;
    private final SubscriptionBillingSettingsService settings;

    public SubscriptionPaymentProvider resolve(String code) {
        if (code == null || code.isBlank()) {
            return resolveDefault();
        }
        SubscriptionPaymentProvider provider = providersByName().get(code.trim().toUpperCase(Locale.ROOT));
        if (provider == null) {
            throw new IllegalArgumentException("Unknown subscription payment provider: " + code);
        }
        return provider;
    }

    public SubscriptionPaymentProvider resolveDefault() {
        String configured = settings.defaultProvider();
        SubscriptionPaymentProvider provider = providersByName().get(
                configured == null ? "" : configured.trim().toUpperCase(Locale.ROOT));
        if (provider == null || !provider.available()) {
            provider = providersByName().get("MANUAL");
        }
        if (provider == null) {
            throw new IllegalStateException("No subscription payment provider is available.");
        }
        return provider;
    }

    public Map<String, String> availableProviders() {
        return providers.stream()
                .filter(SubscriptionPaymentProvider::available)
                .collect(Collectors.toMap(
                        SubscriptionPaymentProvider::code,
                        SubscriptionPaymentProvider::code,
                        (a, b) -> a,
                        java.util.TreeMap::new));
    }

    private Map<String, SubscriptionPaymentProvider> providersByName() {
        return providers.stream().collect(Collectors.toMap(
                provider -> provider.code().toUpperCase(Locale.ROOT),
                Function.identity(),
                (a, b) -> a));
    }
}
