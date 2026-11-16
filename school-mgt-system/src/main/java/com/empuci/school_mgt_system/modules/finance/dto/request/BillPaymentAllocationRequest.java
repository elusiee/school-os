package com.empuci.school_mgt_system.modules.finance.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record BillPaymentAllocationRequest(
        @NotNull UUID studentProfileId,
        @NotNull UUID studentBillId,
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 12, fraction = 2) BigDecimal amountToPay
) {}
