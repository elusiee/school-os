package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AssessmentSummaryResponse(
        UUID id,
        String name,
        String assessmentType,
        String description,
        UUID organizationId,
        UUID branchId,
        UUID academicSessionId,
        String academicSessionName,
        UUID termId,
        String termName,
        LocalDate startDate,
        LocalDate endDate,
        Boolean isActive,
        UUID activeVersionId,
        UUID draftVersionId,
        int versionCount,
        List<ClassSectionRefResponse> classSections,
        OffsetDateTime createdAt
) {
}
