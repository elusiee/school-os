package com.empuci.school_mgt_system.modules.academic.dto.response;

import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;
import java.util.UUID;

/** A 200/201 response is issued only after the attendance row and receipt are in one transaction. */
public record AttendanceSyncResponse(
        UUID operationId, UUID recordId, long revision, AttendanceStatus status,
        String outcome
) {}
