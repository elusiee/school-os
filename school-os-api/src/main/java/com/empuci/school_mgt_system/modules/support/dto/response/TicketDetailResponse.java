package com.empuci.school_mgt_system.modules.support.dto.response;

import com.empuci.school_mgt_system.modules.support.enums.TicketCategory;
import com.empuci.school_mgt_system.modules.support.enums.TicketPriority;
import com.empuci.school_mgt_system.modules.support.enums.TicketStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Full ticket. School viewers get public messages/attachments only and no
 * history; platform viewers get everything (internal notes marked internal=true).
 */
public record TicketDetailResponse(
        UUID id,
        String ticketNumber,
        String subject,
        String description,
        TicketCategory category,
        TicketPriority priority,
        TicketStatus status,
        PartyResponse organization,
        PartyResponse branch,
        PartyResponse createdBy,
        PartyResponse assignedTo,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt,
        Instant closedAt,
        List<TicketMessageResponse> messages,
        List<TicketAttachmentResponse> attachments,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<TicketHistoryResponse> history
) {}
