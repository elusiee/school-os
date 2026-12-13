package com.empuci.school_mgt_system.modules.careers.interview.dto;

import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterviewMode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record InterviewRescheduleRequest(
        @NotNull CareerInterviewMode mode,
        @NotNull Instant scheduledStartAt,
        @NotNull Instant scheduledEndAt,
        @NotNull @Size(max = 100) String timezone,
        String location,
        String meetingUrl,
        String meetingDetails,
        String instructionsForCandidate,
        String internalNotes,
        List<UUID> interviewerUserIds,
        String note
) {}
