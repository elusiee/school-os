package com.empuci.school_mgt_system.modules.support.dto.response;

import com.empuci.school_mgt_system.modules.support.enums.SenderType;

import java.time.Instant;
import java.util.UUID;

/** Metadata only. Files are fetched through the authorized download endpoints; no storage path is exposed. */
public record TicketAttachmentResponse(
        UUID id,
        UUID messageId,
        String fileName,
        String contentType,
        long fileSize,
        SenderType uploadedByType,
        PartyResponse uploadedBy,
        Instant createdAt
) {}
