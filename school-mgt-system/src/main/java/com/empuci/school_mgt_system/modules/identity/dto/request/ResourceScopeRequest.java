package com.empuci.school_mgt_system.modules.identity.dto.request;

import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ResourceScopeRequest(
        @NotNull ResourceType resourceType,
        @NotNull UUID resourceId
) {}