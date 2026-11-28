package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record PlatformPlanResponse(
        UUID id,
        String name,
        String code,
        String description,
        BigDecimal price,
        String currency,
        String billingInterval,
        Integer maxUsers,
        Integer maxBranches,
        Integer maxStudents,
        Long storageLimitMb,
        Integer aiCredits,
        boolean isActive,
        boolean isPublic,
        String supportLevel,
        boolean trialEligible,
        Map<String, BigDecimal> prices,
        Integer academicSessionMonths,
        String billingArrangement,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {}
