package com.empuci.school_mgt_system.modules.identity.dto.response;

import java.util.UUID;

public record OrganizationInfo(
        UUID id,
        String name
) {}
