package com.empuci.school_mgt_system.modules.communication.dto;
import java.time.Instant;
import java.util.UUID;
public record MessageResponse(UUID id, UUID senderId, UUID recipientId, String audienceRole,
                              String subject, String body, Instant sentAt, boolean read) {}
