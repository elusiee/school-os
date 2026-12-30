package com.empuci.school_mgt_system.modules.gate.dto.request;

import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public record SchoolDismissalUpdateRequest(
        @NotNull StudentDismissalDecisionStatus status,
        LocalDate effectiveStartDate,
        LocalDate effectiveEndDate,
        List<@Valid DismissalTimeWindowRequest> windows,
        @NotBlank String reason
) {
    @AssertTrue(message = "The effective end date must not be before the start date")
    public boolean hasValidDates() {
        return effectiveStartDate == null || effectiveEndDate == null
                || !effectiveStartDate.isAfter(effectiveEndDate);
    }

    @AssertTrue(message = "An enabled dismissal authorization needs at least one permitted time window")
    public boolean hasWindowsWhenEnabled() {
        return status != StudentDismissalDecisionStatus.ENABLED || (windows != null && !windows.isEmpty());
    }
}
