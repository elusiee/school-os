package com.empuci.school_mgt_system.modules.support.dto.request;

import java.util.UUID;

/** assignedTo = platform admin id; null unassigns the ticket. */
public record TicketAssignmentRequest(UUID assignedTo) {}
