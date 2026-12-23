package com.empuci.school_mgt_system.modules.academic.curriculum.dto.response;

import com.empuci.school_mgt_system.modules.academic.curriculum.entity.CurriculumProgressStatus;

import java.time.Instant;
import java.util.UUID;

public record CurriculumProgressResponse(
        UUID itemId,
        UUID sectionId,
        CurriculumProgressStatus status,
        String note,
        long version,
        UUID updatedBy,
        Instant updatedAt
) {
}
