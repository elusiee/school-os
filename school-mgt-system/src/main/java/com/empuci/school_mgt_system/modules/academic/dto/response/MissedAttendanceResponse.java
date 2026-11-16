package com.empuci.school_mgt_system.modules.academic.dto.response;

import java.time.LocalDate;
import java.util.UUID;

public record MissedAttendanceResponse(
        UUID studentProfileId,
        String admissionNumber,
        String studentName,
        UUID classSectionId,
        String classSectionName,
        LocalDate date,
        String status
) {}