package com.empuci.school_mgt_system.modules.careers.interview.dto;

import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterviewAttendanceOutcome;
import jakarta.validation.constraints.NotNull;

public record InterviewCompleteRequest(
        @NotNull CareerInterviewAttendanceOutcome outcome,
        String note
) {}
