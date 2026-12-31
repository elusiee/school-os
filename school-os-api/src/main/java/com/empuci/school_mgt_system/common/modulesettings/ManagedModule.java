package com.empuci.school_mgt_system.common.modulesettings;

import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;

import java.util.Locale;

/**
 * Optional operational modules governed by the three-layer activation rule (ADR-01):
 * subscription entitlement AND organisation operational setting AND branch operational setting.
 */
public enum ManagedModule {
    HOSTEL(PlanEntitlementService.HOSTEL, "Hostel management"),
    TRANSPORTATION(PlanEntitlementService.TRANSPORTATION, "Transportation management");

    private final String entitlementCode;
    private final String displayName;

    ManagedModule(String entitlementCode, String displayName) {
        this.entitlementCode = entitlementCode;
        this.displayName = displayName;
    }

    public String entitlementCode() {
        return entitlementCode;
    }

    public String displayName() {
        return displayName;
    }

    public static ManagedModule fromCode(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Module code is required");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        for (ManagedModule module : values()) {
            if (module.name().equals(normalized)
                    || module.entitlementCode.equalsIgnoreCase(raw.trim())) {
                return module;
            }
        }
        throw new IllegalArgumentException("Unsupported module code: " + raw);
    }
}
