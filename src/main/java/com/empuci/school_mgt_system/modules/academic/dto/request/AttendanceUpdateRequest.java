package com.empuci.school_mgt_system.modules.academic.dto.request;

import com.empuci.school_mgt_system.modules.academic.entity.AttendanceStatus;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record AttendanceUpdateRequest(
        LocalDate date,
        @NotNull AttendanceStatus status
) {}
