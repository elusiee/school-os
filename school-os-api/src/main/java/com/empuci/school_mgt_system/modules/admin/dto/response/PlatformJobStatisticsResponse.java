package com.empuci.school_mgt_system.modules.admin.dto.response;

public record PlatformJobStatisticsResponse(
        long totalJobsCount,
        long pendingCount,
        long runningCount,
        long completedCount,
        long failedCount,
        long deadLetterCount
) {}
