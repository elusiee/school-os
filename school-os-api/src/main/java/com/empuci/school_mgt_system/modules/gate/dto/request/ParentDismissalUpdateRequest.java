package com.empuci.school_mgt_system.modules.gate.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.List;

public record ParentDismissalUpdateRequest(
        @NotNull Boolean enabled,
        LocalDate effectiveStartDate,
        LocalDate effectiveEndDate,
        List<@Valid DismissalTimeWindowRequest> windows
) {
    @AssertTrue(message = "The effective end date must not be before the start date")
    public boolean hasValidDates() {
        return effectiveStartDate == null || effectiveEndDate == null
                || !effectiveStartDate.isAfter(effectiveEndDate);
    }

    @AssertTrue(message = "An enabled dismissal authorization needs at least one permitted time window")
    public boolean hasWindowsWhenEnabled() {
        return !Boolean.TRUE.equals(enabled) || (windows != null && !windows.isEmpty());
    }
}
