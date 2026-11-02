package com.empuci.school_mgt_system.modules.academic.dto.response;

import com.empuci.school_mgt_system.modules.academic.entity.AttendanceRecord;
import java.util.List;
import java.util.UUID;

public record AttendanceSummaryResponse(
        UUID studentProfileId,
        long presentCount,
        long absentCount,
        long lateCount,
        long excusedCount,
        List<AttendanceRecordResponse> records
) {}
