package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record PlatformSubscriptionCreateRequest(
        @NotNull UUID organizationId,
        @NotNull UUID planId,
        Integer durationMonths
) {}
