package com.empuci.school_mgt_system.modules.gate.dto.response;

import com.empuci.school_mgt_system.modules.gate.service.StudentDismissalPolicyEvaluator;

import java.util.UUID;

public record StudentDismissalConfirmationResponse(
        boolean recorded,
        UUID gateEventId,
        StudentDismissalPolicyEvaluator.Evaluation decision
) {
}
