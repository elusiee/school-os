package com.empuci.school_mgt_system.modules.assignment.dto.response;

import java.math.BigDecimal;

public record AssignmentStatsResponse(
        long total,
        long submitted,
        long pending,
        int completionPercentage,
        BigDecimal averageAwardedScore
) {}
