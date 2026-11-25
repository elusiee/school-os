package com.empuci.school_mgt_system.modules.assignment.dto.response;

public record AssignmentOverviewResponse(
        long total,
        long drafts,
        long published,
        long archived,
        long recipients,
        long submitted,
        long pending
) {}
