package com.empuci.school_mgt_system.modules.assignment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ParentAssignmentResponse(
        UUID id,
        String title,
        String description,
        String assignmentType,
        String subjectName,
        String issuerName,
        LocalDate assignedDate,
        LocalDate dueDate,
        BigDecimal allottedMarks,
        String status,
        String completionStatus,
        BigDecimal awardedScore,
        String feedback,
        Instant recordedAt,
        UUID studentProfileId,
        List<AssignmentAttachmentResponse> attachments
) {}
