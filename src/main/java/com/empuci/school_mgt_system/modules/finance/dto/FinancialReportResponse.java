package com.empuci.school_mgt_system.modules.finance.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record FinancialReportResponse(UUID branchId, long transactionCount,
                                      BigDecimal successfulAmount, BigDecimal adjustedAmount,
                                      Instant generatedAt) {}
