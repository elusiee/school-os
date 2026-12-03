package com.empuci.school_mgt_system.modules.finance.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.UUID;

public record FeeStructureRequest(
        UUID classId, // Pass null for school-wide flat levies
        @NotNull(message = "Academic session parameter link is required") UUID academicSessionId,
        @NotBlank(message = "Fee descriptive catalog item name is required") String name,
        @NotNull(message = "Fee valuation amount is required") @Positive(message = "Amount must be a positive number") BigDecimal amount,
        Boolean isMandatory,
        String feeCategory
) {}
