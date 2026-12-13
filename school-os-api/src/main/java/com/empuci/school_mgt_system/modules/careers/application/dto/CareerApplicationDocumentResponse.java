package com.empuci.school_mgt_system.modules.careers.application.dto;

import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationDocument;
import java.time.Instant;
import java.util.UUID;

public record CareerApplicationDocumentResponse(
        UUID id, String documentType, String originalFileName, String contentType, Long fileSizeBytes, Instant uploadedAt
) {
    public static CareerApplicationDocumentResponse from(CareerApplicationDocument d) {
        return new CareerApplicationDocumentResponse(d.getId(), d.getDocumentType(), d.getOriginalFileName(), d.getContentType(), d.getFileSizeBytes(), d.getUploadedAt());
    }
}
