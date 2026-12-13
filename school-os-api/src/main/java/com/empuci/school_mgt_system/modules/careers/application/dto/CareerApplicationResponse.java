package com.empuci.school_mgt_system.modules.careers.application.dto;

import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationStatus;
import java.time.Instant;
import java.util.UUID;

public record CareerApplicationResponse(
        UUID id,
        UUID vacancyId,
        String vacancyTitle,
        String schoolName,
        String schoolSlug,
        String branchName,
        CareerApplicationStatus status,
        String coverLetter,
        String phoneSnapshot,
        Instant submittedAt,
        Instant withdrawnAt,
        Instant updatedAt
) {
    public static CareerApplicationResponse from(CareerApplication a) {
        return new CareerApplicationResponse(
                a.getId(),
                a.getVacancy() != null ? a.getVacancy().getId() : null,
                a.getVacancy() != null ? a.getVacancy().getTitle() : null,
                a.getOrganization() != null ? a.getOrganization().getName() : null,
                a.getOrganization() != null ? a.getOrganization().getSlug() : null,
                a.getBranch() != null ? a.getBranch().getName() : null,
                a.getStatus(), a.getCoverLetter(), a.getPhoneSnapshot(),
                a.getSubmittedAt(), a.getWithdrawnAt(), a.getUpdatedAt()
        );
    }
}
