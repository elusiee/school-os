package com.empuci.school_mgt_system.modules.finance.dto.request;

import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.UUID;

public record FeeStructureUpdateRequest(
        String name,
        @Positive BigDecimal amount,
        Boolean isMandatory,
        Boolean isActive,
        UUID classId,
        String feeCategory
) {}
