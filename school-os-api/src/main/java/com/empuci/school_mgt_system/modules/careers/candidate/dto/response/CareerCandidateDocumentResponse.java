package com.empuci.school_mgt_system.modules.careers.candidate.dto.response;

import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateDocument;

import java.time.Instant;
import java.util.UUID;

public record CareerCandidateDocumentResponse(
        UUID id,
        String documentType,
        String originalFileName,
        String contentType,
        long fileSizeBytes,
        Instant uploadedAt
) {
    public static CareerCandidateDocumentResponse from(CareerCandidateDocument d) {
        return new CareerCandidateDocumentResponse(d.getId(), d.getDocumentType(), d.getOriginalFileName(),
                d.getContentType(), d.getFileSizeBytes(), d.getUploadedAt());
    }
}
