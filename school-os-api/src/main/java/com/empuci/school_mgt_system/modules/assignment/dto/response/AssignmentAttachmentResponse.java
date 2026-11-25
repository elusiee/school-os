package com.empuci.school_mgt_system.modules.assignment.dto.response;

import java.util.UUID;

public record AssignmentAttachmentResponse(
        UUID assetId,
        String fileName,
        String contentType,
        long sizeBytes
) {}
