package com.empuci.school_mgt_system.modules.finance.dto.response;

import com.empuci.school_mgt_system.modules.finance.entity.PaymentMethod;
import com.empuci.school_mgt_system.modules.finance.entity.TransactionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        UUID organizationId,
        String organizationName,
        UUID branchId,
        UUID studentProfileId,
        BigDecimal amount,
        TransactionStatus status,
        PaymentMethod paymentMethod,
        String paymentReference,
        String receiptUrl,
        UUID paidBy,
        Instant createdAt,
        Instant verifiedAt
) {}
