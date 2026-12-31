package com.empuci.school_mgt_system.common.modulesettings;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class ModuleSettingsDtos {

    private ModuleSettingsDtos() {}

    public record EffectiveModuleStatus(
            ManagedModule moduleCode,
            String entitlementCode,
            String displayName,
            UUID branchId,
            boolean planEntitled,
            boolean orgEnabled,
            Boolean branchEnabled,
            boolean effectiveEnabled,
            String statusReason,
            Instant updatedAt
    ) {}

    public record ModuleSettingsUpdateRequest(
            @NotNull Boolean enabled,
            @Size(max = 500) String reason,
            Boolean forceWindDown
    ) {}
}
