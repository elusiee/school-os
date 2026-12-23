package com.empuci.school_mgt_system.modules.academic.curriculum.dto.response;

import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressStatus;

import java.time.Instant;
import java.util.UUID;

public record CurriculumProgressHistoryResponse(
        UUID sectionId,
        UUID itemId,
        CurriculumProgressStatus previousStatus,
        CurriculumProgressStatus newStatus,
        String note,
        UUID changedBy,
        Instant createdAt
) {
}
