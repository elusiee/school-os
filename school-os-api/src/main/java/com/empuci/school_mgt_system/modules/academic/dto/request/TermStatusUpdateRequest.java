package com.empuci.school_mgt_system.modules.academic.dto.request;

import com.empuci.school_mgt_system.modules.academic.entity.TermStatus;
import jakarta.validation.constraints.NotNull;

public record TermStatusUpdateRequest(
        @NotNull(message = "Target status is required") TermStatus status
) {}
