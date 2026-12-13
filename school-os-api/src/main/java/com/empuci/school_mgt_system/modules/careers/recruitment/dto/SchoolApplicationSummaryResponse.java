package com.empuci.school_mgt_system.modules.careers.recruitment.dto;

import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationStatus;
import java.time.Instant;
import java.util.UUID;

public record SchoolApplicationSummaryResponse(
        UUID id,
        UUID vacancyId,
        String vacancyTitle,
        UUID candidateId,
        String candidateName,
        String candidateEmail,
        CareerApplicationStatus status,
        Instant submittedAt,
        Instant updatedAt
) {
    public static SchoolApplicationSummaryResponse from(CareerApplication a) {
        String name = ((a.getCandidate().getFirstName() == null ? "" : a.getCandidate().getFirstName()) + " " +
                (a.getCandidate().getLastName() == null ? "" : a.getCandidate().getLastName())).trim();
        return new SchoolApplicationSummaryResponse(
                a.getId(),
                a.getVacancy().getId(),
                a.getVacancy().getTitle(),
                a.getCandidate().getId(),
                name,
                a.getCandidate().getEmailNormalized(),
                a.getStatus(),
                a.getSubmittedAt(),
                a.getUpdatedAt()
        );
    }
}
