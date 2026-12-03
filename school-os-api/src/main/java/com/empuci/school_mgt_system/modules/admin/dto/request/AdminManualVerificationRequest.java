package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.Size;

/** Optional operator note recorded in the audit log for manual access recovery. */
public record AdminManualVerificationRequest(
        @Size(max = 500) String note
) {}
