package com.empuci.school_mgt_system.modules.careers.vacancy.dto;

import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancy;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancyStatus;

import java.time.Instant;
import java.util.UUID;

public record CareerVacancySummaryResponse(
        UUID id,
        String schoolName,
        String schoolSlug,
        String branchName,
        String title,
        String department,
        String jobCategory,
        String employmentType,
        String workMode,
        String location,
        String summary,
        CareerVacancyStatus status,
        Instant publishedAt,
        Instant closesAt
) {
    public static CareerVacancySummaryResponse from(CareerVacancy v) {
        return new CareerVacancySummaryResponse(
                v.getId(),
                v.getOrganization() != null ? v.getOrganization().getName() : null,
                v.getOrganization() != null ? v.getOrganization().getSlug() : null,
                v.getBranch() != null ? v.getBranch().getName() : null,
                v.getTitle(), v.getDepartment(), v.getJobCategory(), v.getEmploymentType(), v.getWorkMode(),
                v.getLocation(), v.getSummary(), v.getStatus(), v.getPublishedAt(), v.getClosesAt()
        );
    }
}
