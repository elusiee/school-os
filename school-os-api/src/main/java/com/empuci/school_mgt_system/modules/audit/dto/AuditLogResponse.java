package com.empuci.school_mgt_system.modules.audit.dto;

import java.time.Instant;
import java.util.UUID;

public record AuditLogResponse(UUID id, UUID branchId, UUID actorId, String action,
                               String entityType, UUID entityId, String details, Instant createdAt) {}
