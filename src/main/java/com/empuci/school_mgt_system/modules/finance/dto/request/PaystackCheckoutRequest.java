package com.empuci.school_mgt_system.modules.finance.dto.request;

import java.util.List;

public record PaystackCheckoutRequest(
        List<BillPaymentAllocationRequest> selectedPayments,
        String parentEmail
) {}