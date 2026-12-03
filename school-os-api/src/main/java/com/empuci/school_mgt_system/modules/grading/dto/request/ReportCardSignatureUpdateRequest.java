package com.empuci.school_mgt_system.modules.grading.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ReportCardSignatureUpdateRequest(
        @NotBlank String signatureMode,
        UUID signatureAssetId,
        @Size(max = 80) String title
) {}
