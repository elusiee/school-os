package com.empuci.school_mgt_system.modules.student.dto.response;

import java.util.UUID;

public record LinkedChildResponse(
        UUID studentProfileId,
        String firstName,
        String lastName,
        String admissionNumber,
        UUID branchId,
        String branchName,
        String classSectionName,
        String relationship,
        Boolean isPrimaryContact
) {}