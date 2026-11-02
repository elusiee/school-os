package com.empuci.school_mgt_system.modules.support.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TicketReopenRequest(
        @NotBlank(message = "Please say why the ticket is being reopened")
        @Size(max = 1000, message = "Reason must be at most 1000 characters")
        String reason
) {}
