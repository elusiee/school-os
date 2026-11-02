package com.empuci.school_mgt_system.modules.identity.dto.response;

import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;

import java.util.UUID;

public record ResourceInfo(
        UUID id,
        ResourceType type,
        UUID resourceId
) {
}
