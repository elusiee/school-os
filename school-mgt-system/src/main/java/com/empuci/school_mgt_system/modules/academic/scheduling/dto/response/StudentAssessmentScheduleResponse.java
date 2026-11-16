package com.empuci.school_mgt_system.modules.academic.scheduling.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSessionResponse;

import java.util.List;
import java.util.UUID;

public record StudentAssessmentScheduleResponse(
        UUID studentProfileId,
        String studentName,
        List<AssessmentSessionResponse> sessions
) {
}
