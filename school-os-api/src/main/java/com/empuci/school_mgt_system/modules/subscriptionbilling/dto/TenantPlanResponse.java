package com.empuci.school_mgt_system.modules.subscriptionbilling.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record TenantPlanResponse(
        UUID id,
        String name,
        String code,
        String description,
        BigDecimal price,
        String currency,
        String billingInterval
) {
}
