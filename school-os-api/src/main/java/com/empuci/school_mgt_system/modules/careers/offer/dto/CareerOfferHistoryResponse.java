package com.empuci.school_mgt_system.modules.careers.offer.dto;

import com.empuci.school_mgt_system.modules.careers.offer.entity.CareerOfferStatusHistory;

import java.time.Instant;
import java.util.UUID;

public record CareerOfferHistoryResponse(
        UUID id,
        String fromStatus,
        String toStatus,
        UUID changedByUserId,
        String note,
        Instant changedAt
) {
    public static CareerOfferHistoryResponse from(CareerOfferStatusHistory h) {
        return new CareerOfferHistoryResponse(
                h.getId(),
                h.getFromStatus(),
                h.getToStatus(),
                h.getChangedByUser() != null ? h.getChangedByUser().getId() : null,
                h.getNote(),
                h.getChangedAt()
        );
    }
}
