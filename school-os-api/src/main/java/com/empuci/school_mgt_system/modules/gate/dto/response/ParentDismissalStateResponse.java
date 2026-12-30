package com.empuci.school_mgt_system.modules.gate.dto.response;

import com.empuci.school_mgt_system.modules.gate.service.StudentDismissalPolicyEvaluator;

import java.util.List;
import java.util.UUID;

public record ParentDismissalStateResponse(
        UUID studentProfileId,
        String studentName,
        String className,
        GateDismissalPolicyResponse branchPolicy,
        StudentDismissalDecisionResponse parentDecision,
        StudentDismissalDecisionResponse schoolDecision,
        StudentDismissalSuspensionResponse suspension,
        StudentDismissalPolicyEvaluator.Evaluation effectiveDecision,
        List<StudentDismissalHistoryResponse> history
) {
}
