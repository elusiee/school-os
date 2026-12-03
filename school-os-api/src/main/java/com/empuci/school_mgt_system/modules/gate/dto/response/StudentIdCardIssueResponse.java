package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.time.Instant;
import java.util.UUID;

public record StudentIdCardIssueResponse(
        UUID studentProfileId,
        String token,
        int cardVersion,
        Instant issuedAt,
        String studentName,
        String admissionNumber,
        String branchName,
        String classSectionName,
        String profilePhotoUrl,
        String schoolName,
        String schoolAddress,
        String schoolPhone,
        String schoolEmail,
        UUID schoolLogoAssetId,
        String classTeacherName,
        String teacherSignatureMode,
        UUID teacherSignatureAssetId,
        String headTeacherName,
        String headTeacherTitle,
        String headTeacherSignatureMode,
        UUID headTeacherSignatureAssetId,
        UUID schoolStampAssetId,
        StudentIdCardConfigResponse config
) {}
