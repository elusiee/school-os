package com.empuci.school_mgt_system.modules.assignment.dto.response;

import java.util.UUID;

public record AssignmentTargetResponse(
        UUID id,
        String targetType,
        UUID targetId,
        String targetLabel
) {}
