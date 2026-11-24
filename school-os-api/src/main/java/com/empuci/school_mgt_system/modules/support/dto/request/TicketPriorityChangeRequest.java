package com.empuci.school_mgt_system.modules.support.dto.request;

import com.empuci.school_mgt_system.modules.support.enums.TicketPriority;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TicketPriorityChangeRequest(
        @NotNull(message = "Priority is required")
        TicketPriority priority,

        @Size(max = 1000, message = "Note must be at most 1000 characters")
        String note
) {}
