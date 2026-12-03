package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.util.List;

public record GateDashboardStatsResponse(
        long eligibleStudents,
        long arrived,
        long notYetArrived,
        long lateArrivals,
        long currentlyOnCampus,
        long departed,
        long earlyDepartures,
        long pickupActivity,
        long exceptionalReleases,
        List<GateCampusEntryResponse> currentlyOnCampusStudents
) {}
