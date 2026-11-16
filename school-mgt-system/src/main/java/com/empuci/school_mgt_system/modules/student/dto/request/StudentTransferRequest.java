
package com.empuci.school_mgt_system.modules.student.dto.request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record StudentTransferRequest(
        @NotNull(message = "Target class section ID arm is required") UUID newClassSectionId
) {}
