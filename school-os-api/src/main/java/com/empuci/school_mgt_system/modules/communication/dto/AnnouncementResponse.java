package com.empuci.school_mgt_system.modules.communication.dto;
import com.empuci.school_mgt_system.modules.communication.entity.AnnouncementStatus;
import java.time.Instant;
import java.util.UUID;
public record AnnouncementResponse(UUID id, UUID branchId, String title, String body, String audienceRole,
                                   AnnouncementStatus status, Instant publishedAt, Instant createdAt) {}
