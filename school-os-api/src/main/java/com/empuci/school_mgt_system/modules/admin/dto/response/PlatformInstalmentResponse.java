package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Read-only view of an academic-session instalment. Never includes payment credentials. */
public record PlatformInstalmentResponse(
        UUID id,
        UUID subscriptionId,
        UUID organizationId,
        Integer sequence,
        OffsetDateTime dueDate,
        BigDecimal amount,
        String currency,
        String status,
        OffsetDateTime paidAt,
        UUID paymentId,
        String paymentReference,
        String paymentStatus,
        boolean overdue
) {}
