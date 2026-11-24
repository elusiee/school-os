package com.empuci.school_mgt_system.modules.academic.dto.response;

import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;

import java.time.LocalDate;
import java.util.UUID;

public record AttendanceRecordResponse(
        UUID id,
        UUID studentProfileId,
        String admissionNumber,
        LocalDate date,
        AttendanceStatus status,
        UUID classSectionId,
        UUID subjectId
) {}
