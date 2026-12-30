package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.util.UUID;

public record StudentIdCardPresentationResponse(
        int cardVersion,
        String studentName,
        String admissionNumber,
        String branchName,
        String classSectionName,
        String schoolName,
        UUID schoolLogoAssetId,
        StudentIdCardConfigResponse config
) {}
