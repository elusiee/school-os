package com.empuci.school_mgt_system.modules.identity.dto.request;

public record UserUpdateRequest(
        String firstName,
        String lastName,
        String otherNames,
        String phone,
        String email,
        Boolean isActive
) {}
