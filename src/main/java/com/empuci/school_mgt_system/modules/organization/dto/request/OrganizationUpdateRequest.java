package com.empuci.school_mgt_system.modules.organization.dto.request;

import java.util.Map;

public record OrganizationUpdateRequest(
        String name,
        String slug,
        String address,
        String phone,
        String email,
        Map<String, Object> brandingConfig
) {}
