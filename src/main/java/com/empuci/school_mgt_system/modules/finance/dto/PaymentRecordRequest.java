package com.empuci.school_mgt_system.modules.finance.dto;

import com.empuci.school_mgt_system.modules.finance.entity.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record PaymentRecordRequest(
        @NotNull UUID studentProfileId,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        @NotNull PaymentMethod paymentMethod,
        String paymentReference,
        String note
) {}
