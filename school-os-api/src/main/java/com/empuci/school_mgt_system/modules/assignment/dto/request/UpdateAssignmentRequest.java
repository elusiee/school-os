package com.empuci.school_mgt_system.modules.assignment.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Full replacement of a draft's details; the audience and targets may be changed before publishing. */
public record UpdateAssignmentRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 10000) String description,
        @NotNull com.empuci.school_mgt_system.modules.assignment.enums.AssignmentType assignmentType,
        @NotNull com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience audience,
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
