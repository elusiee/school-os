package com.empuci.school_mgt_system.modules.finance.dto.response;

import com.empuci.school_mgt_system.modules.finance.entity.PaymentMethod;
import com.empuci.school_mgt_system.modules.finance.entity.TransactionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReceiptResponse(
        UUID transactionId,
        String receiptUrl,
        BigDecimal amount,
        List<ReceiptItemResponse> items,
        Instant issuedAt,
        PaymentMethod paymentMethod,
        String paymentReference,
        TransactionStatus status,
        String studentName
) {}