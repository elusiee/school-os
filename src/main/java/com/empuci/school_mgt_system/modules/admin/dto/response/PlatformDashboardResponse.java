package com.empuci.school_mgt_system.modules.admin.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PlatformDashboardResponse {

    // Organization Metrics
    private long totalOrganizations;
    private long activeOrganizations;
    private long suspendedOrganizations;
    private long newRegistrationsThisMonth;

    // Cross-Tenant Consolidated Usage Metrics
    private long totalUsers;
    private long activeUsers;
    private long totalStudents;
    private long totalBranches;

    // Financial Telemetry
    private BigDecimal totalRevenueMtd;
    private long pendingPaymentsCount;
    private long failedPaymentsCount;

    // Infrastructure Operations & System Resilience
    private long failedJobsCount;
    private long runningJobsCount;
    private Map<String, String> systemHealth;
}
