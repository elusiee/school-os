package com.empuci.school_mgt_system.common.notification.dto;

public record AttachmentPayload(
        String fileName,      // e.g., "JSS1_Report_Card.pdf"
        String base64Content, // Raw base64 encoded byte stream string parameters
        String contentType    // e.g., "application/pdf"
) {}
