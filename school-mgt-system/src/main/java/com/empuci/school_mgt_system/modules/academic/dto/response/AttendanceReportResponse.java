package com.empuci.school_mgt_system.modules.academic.dto.response;

import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AttendanceReportResponse(
        LocalDate from,
        LocalDate to,
        long present,
        long absent,
        long late,
        long excused,
        List<AttendanceLine> records
) {
    public record AttendanceLine(UUID id, UUID studentId, LocalDate date,
                                 AttendanceStatus status, UUID subjectId) {}
}
