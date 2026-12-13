package com.empuci.school_mgt_system.modules.careers.application.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CareerApplicationSubmitRequest(
        @NotNull UUID vacancyId,
        @Size(max = 10000) String coverLetter,
        @Size(max = 50) String phone,
        UUID profileDocumentId
) {}
