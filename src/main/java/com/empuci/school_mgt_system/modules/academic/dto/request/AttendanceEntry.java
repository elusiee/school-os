package com.empuci.school_mgt_system.modules.academic.dto.request;
import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record AttendanceEntry(
        @NotNull(message = "Student profile ID is required") UUID studentProfileId,
        @NotNull(message = "Attendance status is required") AttendanceStatus status
) {}