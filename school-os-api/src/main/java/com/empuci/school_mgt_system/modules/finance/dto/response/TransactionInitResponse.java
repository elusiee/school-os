package com.empuci.school_mgt_system.modules.finance.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record TransactionInitResponse(
        UUID transactionId,
        String checkoutUrl,
        BigDecimal amount,
        String reference
) {}
