package com.empuci.school_mgt_system.modules.finance.dto.response;

import java.util.UUID;

/** Never carries the stored secret key, only whether one is configured. */
public record SchoolPaymentSettingsResponse(
        UUID organizationId,
        boolean manualPaymentEnabled,
        String bankName,
        String accountName,
        String accountNumber,
        String paymentInstructions,
        String paymentProvider,
        boolean paystackSecretConfigured,
        String paystackPublicKey,
        String bankDetails
) {}
