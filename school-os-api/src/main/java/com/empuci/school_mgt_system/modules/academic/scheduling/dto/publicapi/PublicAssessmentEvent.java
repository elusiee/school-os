package com.empuci.school_mgt_system.modules.academic.scheduling.dto.publicapi;

import java.time.LocalDate;
import java.util.List;

public record PublicAssessmentEvent(
        String name,
        String assessmentType,
        LocalDate startDate,
        LocalDate endDate,
        List<PublicAssessmentSession> sessions
) {
}
