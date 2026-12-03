package com.empuci.school_mgt_system.modules.grading.dto.request;

import jakarta.validation.constraints.NotNull;

public record ReportCardFeePolicyUpdateRequest(
        @NotNull(message = "Part-payment access setting is required") Boolean allowPartPaymentAccess,
        @NotNull(message = "Outstanding school-fees access setting is required") Boolean allowOwingSchoolFees,
        @NotNull(message = "Outstanding other-fees access setting is required") Boolean allowOwingOtherFees
) {}
