package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.math.BigDecimal;
import java.util.Map;

public record PlatformRevenueStatisticsResponse(
        BigDecimal totalRevenueLifetime,
        BigDecimal revenueThisMonth,
        long successfulPaymentsCount,
        long pendingPaymentsCount,
        long refundedPaymentsCount,
        Map<String, BigDecimal> revenueByCurrency
) {}
