package com.empuci.school_mgt_system.modules.academic.assessment.dto.request;

import java.util.List;
import java.util.UUID;

/**
 * Candidate allocation combines class-derived candidates with individual additions and
 * exclusions. Null lists mean "leave this part unchanged".
 */
public record CandidateAllocationRequest(
        List<UUID> classSectionIds,
        List<UUID> addStudentProfileIds,
        List<UUID> excludeStudentProfileIds,
        Boolean recreateClassDerived
) {
}
