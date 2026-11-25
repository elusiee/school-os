package com.empuci.school_mgt_system.modules.assignment.dto.request;

import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Target fields are only interpreted for the matching audience:
 * SCHOOL - none; BRANCH - branchId; CLASS - classId;
 * CLASS_SECTION / CLASS_SECTIONS - classSectionIds;
 * SUBJECT - subjectId and exactly one classSectionIds entry; STUDENTS - studentIds.
 */
public record CreateAssignmentRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 10000) String description,
        @NotNull AssignmentType assignmentType,
        @NotNull AssignmentAudience audience,
        UUID branchId,
        UUID classId,
        List<UUID> classSectionIds,
        UUID subjectId,
        List<UUID> studentIds,
        @NotNull UUID academicSessionId,
        @NotNull LocalDate assignedDate,
        LocalDate dueDate,
        @DecimalMin("0") BigDecimal allottedMarks,
        List<UUID> attachmentAssetIds
) {}
