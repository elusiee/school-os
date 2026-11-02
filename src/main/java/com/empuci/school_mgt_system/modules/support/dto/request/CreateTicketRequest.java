package com.empuci.school_mgt_system.modules.support.dto.request;

import com.empuci.school_mgt_system.modules.support.enums.TicketCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * No organization, creator, status or priority here on purpose: the server
 * derives the first two from the authenticated session and sets the others by policy.
 */
public record CreateTicketRequest(
        @NotBlank(message = "Subject is required")
        @Size(max = 200, message = "Subject must be at most 200 characters")
        String subject,

        @NotBlank(message = "Description is required")
        @Size(max = 10000, message = "Description must be at most 10000 characters")
        String description,

        @NotNull(message = "Category is required")
        TicketCategory category,

        /** Optional. Must belong to the caller's organization and be accessible to the caller. */
        UUID branchId
) {}
