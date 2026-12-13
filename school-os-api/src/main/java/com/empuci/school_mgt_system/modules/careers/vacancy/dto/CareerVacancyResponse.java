package com.empuci.school_mgt_system.modules.careers.vacancy.dto;

import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancy;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancyStatus;

import java.time.Instant;
import java.util.UUID;

public record CareerVacancyResponse(
        UUID id,
        UUID organizationId,
        String schoolName,
        String schoolSlug,
        UUID branchId,
        String branchName,
        String title,
        String department,
        String jobCategory,
        String employmentType,
        String workMode,
        String location,
        String summary,
        String description,
        String requirements,
        String responsibilities,
        CareerVacancyStatus status,
        Instant publishedAt,
        Instant closesAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static CareerVacancyResponse from(CareerVacancy v) {
        return new CareerVacancyResponse(
                v.getId(),
                v.getOrganization() != null ? v.getOrganization().getId() : null,
                v.getOrganization() != null ? v.getOrganization().getName() : null,
                v.getOrganization() != null ? v.getOrganization().getSlug() : null,
                v.getBranch() != null ? v.getBranch().getId() : null,
                v.getBranch() != null ? v.getBranch().getName() : null,
                v.getTitle(), v.getDepartment(), v.getJobCategory(), v.getEmploymentType(), v.getWorkMode(),
                v.getLocation(), v.getSummary(), v.getDescription(), v.getRequirements(), v.getResponsibilities(),
                v.getStatus(), v.getPublishedAt(), v.getClosesAt(), v.getCreatedAt(), v.getUpdatedAt()
        );
    }
}
