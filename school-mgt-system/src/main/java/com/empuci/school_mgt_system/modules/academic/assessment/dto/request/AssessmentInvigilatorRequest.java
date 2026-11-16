package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.InvigilatorRole;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AssessmentInvigilatorRequest(
        @NotNull UUID userId,
        InvigilatorRole role
) {
}
