package com.empuci.school_mgt_system.modules.careers.recruitment.dto;

import com.empuci.school_mgt_system.modules.careers.application.entity.*;
import com.empuci.school_mgt_system.modules.careers.application.dto.CareerApplicationDocumentResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SchoolApplicationDetailResponse(
        UUID id,
        UUID vacancyId,
        String vacancyTitle,
        UUID candidateId,
        String candidateFirstName,
        String candidateLastName,
        String candidateEmail,
        String candidatePhone,
        CareerApplicationStatus status,
        String coverLetter,
        String phoneSnapshot,
        Instant submittedAt,
        Instant withdrawnAt,
        Instant updatedAt,
        List<CareerApplicationDocumentResponse> documents,
        List<StatusHistoryItem> statusHistory
) {
    public record StatusHistoryItem(UUID id, String fromStatus, String toStatus, UUID changedBy, String note, Instant changedAt) {
        public static StatusHistoryItem from(CareerApplicationStatusHistory h) {
            return new StatusHistoryItem(h.getId(), h.getFromStatus(), h.getToStatus(), h.getChangedBy(), h.getNote(), h.getChangedAt());
        }
    }
}
