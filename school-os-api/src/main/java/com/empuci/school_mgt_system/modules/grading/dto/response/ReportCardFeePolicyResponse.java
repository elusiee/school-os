package com.empuci.school_mgt_system.modules.grading.dto.response;

import java.time.Instant;
import java.util.UUID;

public record ReportCardFeePolicyResponse(
        UUID organizationId,
        boolean allowPartPaymentAccess,
        boolean allowOwingSchoolFees,
        boolean allowOwingOtherFees,
        boolean configured,
        Instant updatedAt
) {}
