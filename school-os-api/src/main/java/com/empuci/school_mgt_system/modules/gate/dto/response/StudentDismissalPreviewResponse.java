package com.empuci.school_mgt_system.modules.gate.dto.response;

import com.empuci.school_mgt_system.modules.gate.service.StudentDismissalPolicyEvaluator;

import java.util.UUID;

public record StudentDismissalPreviewResponse(
        String qrType,
        UUID studentProfileId,
        String studentName,
        String admissionNumber,
        UUID branchId,
        String branchName,
        String className,
        String classSectionName,
        String profilePhotoUrl,
        int cardVersion,
        boolean currentlyOnCampus,
        StudentDismissalPolicyEvaluator.Evaluation decision
) {
    public static StudentDismissalPreviewResponse invalidCard(
            StudentDismissalPolicyEvaluator.Evaluation decision) {
        return new StudentDismissalPreviewResponse(
                "STUDENT_ID",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                0,
                false,
                decision
        );
    }
}
