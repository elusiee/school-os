package com.empuci.school_mgt_system.modules.careers.evaluation.dto;

import java.util.List;
import java.util.UUID;

public record EvaluationSummaryResponse(
        UUID interviewId,
        int assignedCount,
        int submittedCount,
        List<EvaluationResponse> submittedEvaluations,
        EvaluationResponse myEvaluation
) {}
