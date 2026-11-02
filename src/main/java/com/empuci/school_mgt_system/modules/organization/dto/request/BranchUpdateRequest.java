package com.empuci.school_mgt_system.modules.organization.dto.request;

public record BranchUpdateRequest(
        String name,
        String address,
        String timezone
) {}
