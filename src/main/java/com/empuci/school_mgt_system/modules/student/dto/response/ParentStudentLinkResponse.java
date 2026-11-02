package com.empuci.school_mgt_system.modules.student.dto.response;

import java.util.UUID;

public record ParentStudentLinkResponse(
        UUID id,
        UUID parentUserId,
        UUID studentProfileId,
        String relationship,
        boolean isPrimaryContact
) {}
