package com.empuci.school_mgt_system.modules.support.dto.response;

import com.empuci.school_mgt_system.modules.support.enums.SenderType;

import java.time.Instant;
import java.util.UUID;

public record TicketMessageResponse(
        UUID id,
        SenderType senderType,
        PartyResponse sender,
        String message,
        boolean internal,
        Instant createdAt
) {}
