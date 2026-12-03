package com.empuci.school_mgt_system.modules.finance.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record StudentBillResponse(
        UUID id,
        UUID studentProfileId,
        String admissionNumber,
        String studentName,
        UUID feeStructureId,
        String feeName,
        String feeCategory,
        BigDecimal totalAmount,
        BigDecimal amountPaid,
        BigDecimal balanceDue,
        String status
) {}
