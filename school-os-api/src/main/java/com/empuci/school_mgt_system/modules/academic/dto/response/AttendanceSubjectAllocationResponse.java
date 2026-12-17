package com.empuci.school_mgt_system.modules.academic.dto.response;

import java.util.UUID;

public record AttendanceSubjectAllocationResponse(
        UUID classSectionId,
        String classSectionName,
        UUID subjectId,
        String subjectName,
        UUID teacherId
) {}
