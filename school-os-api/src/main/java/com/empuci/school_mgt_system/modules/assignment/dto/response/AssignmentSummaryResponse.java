package com.empuci.school_mgt_system.modules.assignment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AssignmentSummaryResponse(
        UUID id,
        String title,
        String assignmentType,
        String audience,
        String status,
        String subjectName,
        String branchName,
        String createdByName,
        LocalDate assignedDate,
        LocalDate dueDate,
        BigDecimal allottedMarks,
        int recipientCount,
        int submittedCount,
        Instant publishedAt,
        OffsetDateTime createdAt
) {}
