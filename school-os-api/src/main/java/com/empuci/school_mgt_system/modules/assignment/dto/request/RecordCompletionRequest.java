package com.empuci.school_mgt_system.modules.assignment.dto.request;

import com.empuci.school_mgt_system.modules.assignment.enums.TrackingStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Status and marks are independent: a submitted assignment need not have a score, and a score
 * may be recorded later without changing the status.
 */
public record RecordCompletionRequest(
        @NotNull TrackingStatus status,
        @DecimalMin("0") BigDecimal awardedScore,
        @Size(max = 4000) String feedback
) {}
