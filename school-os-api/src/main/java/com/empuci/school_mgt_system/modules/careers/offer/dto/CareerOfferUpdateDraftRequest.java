package com.empuci.school_mgt_system.modules.careers.offer.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CareerOfferUpdateDraftRequest(
        @NotBlank String roleTitleSnapshot,
        @NotBlank String employmentType,
        @NotNull @DecimalMin(value = "0.0", inclusive = true) BigDecimal compensationAmount,
        @NotBlank @Size(max = 10) String currency,
        @NotBlank String paymentFrequency,
        @NotNull LocalDate proposedStartDate,
        @NotNull LocalDate expiryDate,
        @NotBlank String candidateTerms,
        String internalNotes
) {}
