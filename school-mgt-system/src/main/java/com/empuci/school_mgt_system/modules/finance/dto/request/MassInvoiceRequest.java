package com.empuci.school_mgt_system.modules.finance.dto.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record MassInvoiceRequest(
        @NotNull(message = "Target term ID context is required") UUID termId,
        @NotNull(message = "Target academic session ID context is required") UUID academicSessionId
) {}
