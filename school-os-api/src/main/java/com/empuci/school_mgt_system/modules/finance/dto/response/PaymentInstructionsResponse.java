package com.empuci.school_mgt_system.modules.finance.dto.response;

/** Parent-safe view: bank details for manual transfers, plus online availability. */
public record PaymentInstructionsResponse(
        boolean manualPaymentEnabled,
        String bankName,
        String accountName,
        String accountNumber,
        String paymentInstructions,
        String bankDetails,
        boolean onlineCheckoutEnabled
) {}
