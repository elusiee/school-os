package com.empuci.school_mgt_system.modules.dashboard.dto;

import java.util.UUID;

public record DashboardSummaryResponse(UUID organizationId, UUID branchId, long users, long students) {}
