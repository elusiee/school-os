package com.empuci.school_mgt_system.modules.identity.dto.response;

import java.util.List;
import java.util.UUID;

public record AppointmentAccess(
        String source,
        UUID organizationId,
        UUID branchId,
        UUID classSectionId,
        String classSectionName,
        List<String> permissions
) {}
