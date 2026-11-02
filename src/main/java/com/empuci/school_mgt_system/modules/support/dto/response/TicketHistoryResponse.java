package com.empuci.school_mgt_system.modules.support.dto.response;

import com.empuci.school_mgt_system.modules.support.enums.HistoryAction;
import com.empuci.school_mgt_system.modules.support.enums.SenderType;

import java.time.Instant;
import java.util.UUID;

public record TicketHistoryResponse(
        UUID id,
        HistoryAction action,
        SenderType actorType,
        PartyResponse actor,
        String oldValue,
        String newValue,
        String note,
        Instant createdAt
) {}
