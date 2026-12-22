package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttendanceStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record AssessmentAttendanceRequest(
        @NotNull UUID candidateId,
        @NotNull AssessmentAttendanceStatus status,
        @Size(max = 500) String explanation
) {
}
