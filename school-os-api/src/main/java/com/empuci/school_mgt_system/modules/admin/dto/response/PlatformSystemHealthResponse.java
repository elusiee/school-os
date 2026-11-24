package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.util.Map;

public record PlatformSystemHealthResponse(
        String overallStatus,
        long timestamp,
        PlatformHealthMetricItem platformDatabase,
        PlatformHealthMetricItem schoolDatabase,
        PlatformHealthMetricItem diskStorage,
        PlatformHealthMetricItem memoryUsage,
        Map<String, Object> systemCpuLoad
) {}
