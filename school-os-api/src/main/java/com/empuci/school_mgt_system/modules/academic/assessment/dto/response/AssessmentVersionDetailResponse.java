package com.empuci.school_mgt_system.modules.academic.assessment.dto.response;

import java.util.List;

public record AssessmentVersionDetailResponse(
        AssessmentVersionResponse version,
        List<AssessmentSessionResponse> sessions,
        AssessmentPaperSnapshotResponse paperSnapshot
) {
}
