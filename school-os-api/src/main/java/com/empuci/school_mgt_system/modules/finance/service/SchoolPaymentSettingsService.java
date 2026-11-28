package com.empuci.school_mgt_system.modules.finance.service;

import com.empuci.school_mgt_system.config.PaystackConfig;
import com.empuci.school_mgt_system.modules.finance.dto.request.SchoolPaymentSettingsRequest;
import com.empuci.school_mgt_system.modules.finance.dto.response.PaymentInstructionsResponse;
import com.empuci.school_mgt_system.modules.finance.dto.response.SchoolPaymentSettingsResponse;
import com.empuci.school_mgt_system.modules.finance.entity.SchoolPaymentSettings;
import com.empuci.school_mgt_system.modules.finance.repository.SchoolPaymentSettingsRepository;
import com.empuci.school_mgt_system.security.SecretCipher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** School-owned payment configuration. Secrets are encrypted and never returned by the API. */
@Service
@RequiredArgsConstructor
public class SchoolPaymentSettingsService {

    private final SchoolPaymentSettingsRepository repository;
    private final SecretCipher cipher;
    private final PaystackConfig paystackConfig;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public SchoolPaymentSettingsResponse get(UUID organizationId) {
        return toResponse(settings(organizationId));
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public SchoolPaymentSettingsResponse save(UUID organizationId, SchoolPaymentSettingsRequest request) {
        SchoolPaymentSettings settings = repository.findByOrganizationId(organizationId)
                .orElseGet(() -> SchoolPaymentSettings.builder()
                        .organizationId(organizationId)
                        .build());

        if (request.manualPaymentEnabled() != null) {
            settings.setManualPaymentEnabled(request.manualPaymentEnabled());
        }
        settings.setBankName(trimToNull(request.bankName()));
        settings.setAccountName(trimToNull(request.accountName()));
        settings.setAccountNumber(trimToNull(request.accountNumber()));
        settings.setPaymentInstructions(trimToNull(request.paymentInstructions()));
        settings.setBankDetails(trimToNull(request.bankDetails()));
        settings.setPaymentProvider(
                request.paymentProvider() == null || request.paymentProvider().isBlank()
                        ? "PAYSTACK" : request.paymentProvider().trim().toUpperCase());
        if (request.paystackSecretKey() != null && !request.paystackSecretKey().isBlank()) {
            settings.setPaystackSecretKey(cipher.encrypt(request.paystackSecretKey().trim()));
        }
        settings.setPaystackPublicKey(trimToNull(request.paystackPublicKey()));

        return toResponse(repository.save(settings));
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public PaymentInstructionsResponse instructions(UUID organizationId) {
        SchoolPaymentSettings settings = settings(organizationId);
        boolean online = "PAYSTACK".equalsIgnoreCase(settings.getPaymentProvider())
                && !paystackSecretKey(organizationId).isBlank();
        return new PaymentInstructionsResponse(
                settings.isManualPaymentEnabled(),
                settings.getBankName(),
                settings.getAccountName(),
                settings.getAccountNumber(),
                settings.getPaymentInstructions(),
                settings.getBankDetails(),
                online);
    }

    /** School key wins; the deployment-wide key remains the bootstrap fallback. */
    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public String paystackSecretKey(UUID organizationId) {
        String stored = settings(organizationId).getPaystackSecretKey();
        String decrypted = stored == null || stored.isBlank() ? null : cipher.decrypt(stored);
        return decrypted == null || decrypted.isBlank()
                ? nullToEmpty(paystackConfig.getSecretKey()) : decrypted;
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public boolean onlineCheckoutEnabled(UUID organizationId) {
        return "PAYSTACK".equalsIgnoreCase(settings(organizationId).getPaymentProvider())
                && !paystackSecretKey(organizationId).isBlank();
    }

    private SchoolPaymentSettings settings(UUID organizationId) {
        return repository.findByOrganizationId(organizationId)
                .orElseGet(() -> SchoolPaymentSettings.builder()
                        .organizationId(organizationId)
                        .build());
    }

    private SchoolPaymentSettingsResponse toResponse(SchoolPaymentSettings settings) {
        boolean configured = settings.getPaystackSecretKey() != null
                && !settings.getPaystackSecretKey().isBlank();
        return new SchoolPaymentSettingsResponse(
                settings.getOrganizationId(),
                settings.isManualPaymentEnabled(),
                settings.getBankName(),
                settings.getAccountName(),
                settings.getAccountNumber(),
                settings.getPaymentInstructions(),
                settings.getPaymentProvider(),
                configured,
                settings.getPaystackPublicKey(),
                settings.getBankDetails());
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
