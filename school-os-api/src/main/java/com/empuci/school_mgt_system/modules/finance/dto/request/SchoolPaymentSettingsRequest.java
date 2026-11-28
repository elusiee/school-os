package com.empuci.school_mgt_system.modules.finance.dto.request;

/** Secret key is only written when a non-blank value is supplied. */
public record SchoolPaymentSettingsRequest(
        Boolean manualPaymentEnabled,
        String bankName,
        String accountName,
        String accountNumber,
        String paymentInstructions,
        String paymentProvider,
        String paystackSecretKey,
        String paystackPublicKey,
        String bankDetails
) {}
