package com.empuci.school_mgt_system.modules.admin.dto.request;

import jakarta.validation.constraints.NotBlank;

/** Reason for declining a pending manual payment. */
public record PlatformPaymentRejectRequest(@NotBlank String reason) {}
