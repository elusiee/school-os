package com.empuci.school_mgt_system.modules.websitecms.publicapi.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record PublicPlanDto(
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
        String supportLevel,
        boolean trialEligible,
        java.util.Map<String, BigDecimal> prices,
        Integer academicSessionMonths,
        String billingArrangement
) {}
