package com.empuci.school_mgt_system.modules.grading.dto.request;

import java.util.UUID;

public record AssessmentSearchCriteria(
        UUID branchId,
        UUID classId,
        UUID subjectId,
        UUID academicSessionId,
        UUID termId,
        Boolean isLocked
) {}
