package com.empuci.school_mgt_system.modules.grading.dto.response;

import java.util.UUID;

public record ReportCardSignatorySettingsResponse(
        UUID branchId,
        UUID headTeacherUserId,
        String headTeacherName,
        String title,
        String signatureMode,
        UUID signatureAssetId,
        long configurationVersion,
        boolean locked,
        String teacherSignatureMode,
        UUID teacherSignatureAssetId,
        long teacherConfigurationVersion,
        UUID schoolStampAssetId,
        boolean canManageTeacherSignature,
        boolean canManageHeadTeacherSignature
) {}
