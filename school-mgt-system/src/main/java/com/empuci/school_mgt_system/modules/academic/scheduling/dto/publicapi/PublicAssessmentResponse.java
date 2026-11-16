package com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi;

import java.time.OffsetDateTime;
import java.util.List;

public record PublicAssessmentResponse(
        String schoolName,
        String branchName,
        String academicSessionName,
        String termName,
        OffsetDateTime generatedAt,
        boolean searchEngineIndexing,
        List<PublicAssessmentEvent> assessments
) {
}
