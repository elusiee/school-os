package com.empuci.school_mgt_system.modules.finance.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record PaymentAdjustmentRequest(
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        @NotBlank String reason
) {}
