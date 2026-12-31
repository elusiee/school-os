package com.empuci.school_mgt_system.common.modulesettings;

import java.util.Map;
import java.util.UUID;

/**
 * Plug-in hook implemented by domain modules (Hostel H1+, Transport T1+) so disabling
 * an organisation or branch module is blocked when active records/trips require wind-down
 * first (ADR-02 / D2).
 */
public interface ModuleWindDownChecker {

    ManagedModule module();

    /**
     * Returns non-empty blocker counts (e.g. "activeAllocations" -> 12, "inProgressTrips" -> 2)
     * when disabling the module for the given scope requires wind-down.
     *
     * @param branchId null when checking organisation-wide disablement
     */
    Map<String, Long> activeBlockers(UUID organizationId, UUID branchId);
}
