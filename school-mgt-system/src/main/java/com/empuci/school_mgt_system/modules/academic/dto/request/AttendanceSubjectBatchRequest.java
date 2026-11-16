package com.empuci.school_mgt_system.modules.academic.dto.request;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AttendanceSubjectBatchRequest(
        @NotNull(message = "Class section arm ID is required") UUID classSectionId,
        @NotNull(message = "Subject ID is required") UUID subjectId,
        @NotNull(message = "Tracking date is required") LocalDate date,
        @NotEmpty(message = "Attendance logs array cannot be empty") List<AttendanceEntry> records
) {}