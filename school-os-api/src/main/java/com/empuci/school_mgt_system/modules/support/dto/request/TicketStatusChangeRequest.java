package com.empuci.school_mgt_system.modules.support.dto.request;

import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TicketStatusChangeRequest(
        @NotNull(message = "Status is required")
        TicketStatus status,

        @Size(max = 1000, message = "Note must be at most 1000 characters")
        String note
) {}
