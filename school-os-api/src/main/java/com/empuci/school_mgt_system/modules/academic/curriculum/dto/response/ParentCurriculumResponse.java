package com.empuci.school_mgt_system.modules.academic.curriculum.dto.response;

import java.util.List;

public record ParentCurriculumResponse(
        String studentName,
        String academicSessionName,
        String termName,
        String className,
        String sectionName,
        List<ParentCurriculumSchemeResponse> schemes
) {
}
