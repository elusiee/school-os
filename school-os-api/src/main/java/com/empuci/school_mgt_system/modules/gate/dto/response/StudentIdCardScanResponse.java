package com.empuci.school_mgt_system.modules.gate.dto.response;

import java.util.UUID;

public record StudentIdCardScanResponse(
        UUID studentProfileId,
        String firstName,
        String lastName,
        String admissionNumber,
        String branchName,
        String classSectionName,
        String profilePhotoUrl,
        boolean currentlyOnCampus,
        boolean pickupVerificationRequired
) {}
