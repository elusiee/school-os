package com.empuci.school_mgt_system.modules.gate.dto.response;

import com.empuci.school_mgt_system.modules.gate.service.StudentDismissalPolicyEvaluator;

import java.util.List;
import java.util.UUID;

public record StudentDismissalStateResponse(
        UUID studentProfileId,
        String studentName,
        String admissionNumber,
        UUID branchId,
        String branchName,
        String className,
        String classSectionName,
        String profilePhotoUrl,
        StudentDismissalDecisionResponse parentDecision,
        StudentDismissalDecisionResponse schoolDecision,
        StudentDismissalSuspensionResponse suspension,
        StudentDismissalPolicyEvaluator.Evaluation effectiveDecision,
        List<StudentDismissalHistoryResponse> history
) {
}
