package com.empuci.school_mgt_system.modules.support.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Platform reply. internal=true makes it a private note that school users never see. */
public record AdminTicketReplyRequest(
        @NotBlank(message = "Message is required")
        @Size(max = 10000, message = "Message must be at most 10000 characters")
        String message,

        boolean internal
) {}
