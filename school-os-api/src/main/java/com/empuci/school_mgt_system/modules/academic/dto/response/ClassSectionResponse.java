package com.empuci.school_mgt_system.modules.academic.dto.response;

import java.util.UUID;

public record ClassSectionResponse(
        UUID id,
        String name,
        Integer capacity,
        Boolean isActive,
        UUID classId,
        String className,
        UUID academicSessionId,
        String academicSessionName,
        UUID classTeacherId,
        String classTeacherName
) {}
