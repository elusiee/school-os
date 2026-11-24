package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.util.UUID;

public record AssessmentInvigilatorResponse(
        UUID id,
        UUID userId,
        String name,
        String role
) {
}
