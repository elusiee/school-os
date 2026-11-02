package com.empuci.school_mgt_system.modules.staff.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record StaffResponse(
        UUID id,
        UUID organizationId,
        String email,
        String firstName,
        String lastName,
        String otherNames,
        String phone,
        boolean active,
        List<String> roles,
        OffsetDateTime createdAt
) {}
