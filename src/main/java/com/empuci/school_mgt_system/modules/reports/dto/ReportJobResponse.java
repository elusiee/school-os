package com.empuci.school_mgt_system.modules.reports.dto;
import com.empuci.school_mgt_system.modules.reports.entity.ReportJob.ReportStatus;
import java.time.Instant;
import java.util.UUID;
public record ReportJobResponse(UUID id, UUID branchId, String reportType, String parameters,
                                ReportStatus status, Instant createdAt, Instant completedAt) {}
