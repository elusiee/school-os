package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttendanceStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentAttendanceRowResponse(
        UUID candidateId,
        UUID studentProfileId,
        String admissionNumber,
        String candidateName,
        boolean checkedIn,
        AssessmentAttendanceStatus attendanceStatus,
        OffsetDateTime occurredAt,
        String explanation
) {
}
