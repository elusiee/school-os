package com.empuci.school_mgt_system.modules.assignment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AssignmentDetailResponse(
        UUID id,
        String title,
        String description,
        String assignmentType,
        String audience,
        String status,
        UUID academicSessionId,
        String academicSessionName,
        UUID subjectId,
        String subjectName,
        UUID branchId,
        String branchName,
        String createdByName,
        LocalDate assignedDate,
        LocalDate dueDate,
        BigDecimal allottedMarks,
        Instant publishedAt,
        int recipientCount,
        List<AssignmentTargetResponse> targets,
        List<AssignmentAttachmentResponse> attachments
) {}
