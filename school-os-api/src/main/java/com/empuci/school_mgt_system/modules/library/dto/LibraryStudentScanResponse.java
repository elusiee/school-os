package com.empuci.school_mgt_system.modules.library.dto;

import java.util.UUID;

public record LibraryStudentScanResponse(
        UUID studentProfileId,
        String firstName,
        String lastName,
        String admissionNumber,
        String classSectionName
) {}
