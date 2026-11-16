package com.empuci.school_mgt_system.modules.support.dto.response;

import com.empuci.school_mgt_system.modules.support.enums.TicketCategory;
import com.empuci.school_mgt_system.modules.support.enums.TicketPriority;
import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;

import java.time.Instant;
import java.util.UUID;

/** One row of a ticket list. Contains no message bodies. */
public record TicketSummaryResponse(
        UUID id,
        String ticketNumber,
        String subject,
        TicketCategory category,
        TicketPriority priority,
        TicketStatus status,
        PartyResponse organization,
        PartyResponse branch,
        PartyResponse createdBy,
        PartyResponse assignedTo,
        long messageCount,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt,
        Instant closedAt
) {}
