package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptResultStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceLeaseStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AssessmentAttemptOperationsResponse(
        UUID attemptId,
        UUID candidateId,
        String candidateName,
        String admissionNumber,
        String assessmentName,
        String sittingLabel,
        String paperName,
        int attemptNumber,
        int attemptsUsed,
        int attemptLimit,
        Integer nextAttemptNumber,
        AssessmentAttemptStatus attemptStatus,
        AssessmentAttemptResultStatus resultStatus,
        AssessmentDeviceLeaseStatus deviceLeaseStatus,
        boolean secureReleaseConfirmed,
        boolean canReset,
        String resetBlockedReason,
        OffsetDateTime deadlineAt
) {
}
