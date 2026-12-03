package com.empuci.school_mgt_system.modules.finance.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record PaystackCheckoutRequest(
        @NotEmpty @Size(max = 100) List<@Valid BillPaymentAllocationRequest> selectedPayments,
        @Email @Size(max = 254) String parentEmail,
        @Size(max = 40) String returnTo,
        UUID termId
) {
    /** Keeps existing callers/tests source-compatible when return context is omitted. */
    public PaystackCheckoutRequest(List<BillPaymentAllocationRequest> selectedPayments, String parentEmail) {
        this(selectedPayments, parentEmail, null, null);
    }
}
