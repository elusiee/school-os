package com.empuci.school_mgt_system.modules.dashboard.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Organization-wide operational overview for the grantable dashboard permission. */
public record OrganizationDashboardResponse(
        UUID organizationId,
        String organizationName,
        long users,
        long students,
        long branches,
        long classes,
        long classSections,
        long subjects,
        long activeTerms,
        long archivedUsers,
        long archivedStudents,
        SessionSummary currentSession,
        List<BranchDistribution> studentsByBranch,
        List<TermSummary> recentTerms,
        List<String> alerts
) {
    public record SessionSummary(UUID id, String name, LocalDate startDate, LocalDate endDate, String activeTerm) {}

    public record BranchDistribution(UUID id, String name, long students, boolean isDefault) {}

    public record TermSummary(UUID id, String name, String status, String sessionName, LocalDate startDate, LocalDate endDate) {}
}
