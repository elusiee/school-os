package com.empuci.school_mgt_system.modules.careers.offer.dto;

import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOffer;
import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOfferStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record CareerOfferResponse(
        UUID id,
        UUID applicationId,
        UUID vacancyId,
        String vacancyTitle,
        CareerOfferStatus status,
        String roleTitleSnapshot,
        String employmentType,
        BigDecimal compensationAmount,
        String currency,
        String paymentFrequency,
        LocalDate proposedStartDate,
        LocalDate expiryDate,
        String candidateTerms,
        String internalNotes,
        Instant sentAt,
        Instant respondedAt,
        Instant acceptedAt,
        Instant declinedAt,
        Instant revokedAt,
        Instant expiryProcessedAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static CareerOfferResponse from(CareerOffer o, boolean includeInternal) {
        return new CareerOfferResponse(
                o.getId(),
                o.getApplication().getId(),
                o.getVacancy().getId(),
                o.getVacancy().getTitle(),
                o.getStatus(),
                o.getRoleTitleSnapshot(),
                o.getEmploymentType(),
                o.getCompensationAmount(),
                o.getCurrency(),
                o.getPaymentFrequency(),
                o.getProposedStartDate(),
                o.getExpiryDate(),
                o.getCandidateTerms(),
                includeInternal ? o.getInternalNotes() : null,
                o.getSentAt(),
                o.getRespondedAt(),
                o.getAcceptedAt(),
                o.getDeclinedAt(),
                o.getRevokedAt(),
                o.getExpiryProcessedAt(),
                o.getCreatedAt(),
                o.getUpdatedAt()
        );
    }
}
