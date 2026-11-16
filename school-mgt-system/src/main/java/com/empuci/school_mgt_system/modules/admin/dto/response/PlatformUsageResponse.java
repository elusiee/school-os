package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.util.UUID;

public record PlatformUsageResponse(
        UUID organizationId,
        long totalUsersCount,
        long activeUsersCount,
        long totalStudentsCount,
        long totalBranchesCount,
        long auditLogsGeneratedCount,
        long communicationMessagesSentCount,
        long backgroundJobsProcessedCount
) {}
