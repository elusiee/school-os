package com.empuci.school_mgt_system.modules.support.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** School-facing reply. There is no "internal" flag: school users cannot write internal notes. */
public record TicketReplyRequest(
        @NotBlank(message = "Message is required")
        @Size(max = 10000, message = "Message must be at most 10000 characters")
        String message
) {}
