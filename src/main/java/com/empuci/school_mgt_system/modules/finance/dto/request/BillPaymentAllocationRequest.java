package com.empuci.school_mgt_system.modules.finance.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

public record BillPaymentAllocationRequest(
        UUID studentProfileId,
        UUID studentBillId,
        BigDecimal amountToPay
) {}
