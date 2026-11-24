package com.empuci.school_mgt_system.modules.finance.dto.response;
import java.math.BigDecimal;

public record ReceiptItemResponse(
        String feeName,
        BigDecimal amountAllocated
) {}
