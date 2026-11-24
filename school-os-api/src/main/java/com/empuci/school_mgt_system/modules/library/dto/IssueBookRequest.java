package com.empuci.school_mgt_system.modules.library.dto;

import com.empuci.school_mgt_system.modules.library.entity.BorrowerType;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.UUID;

public record IssueBookRequest(
        @NotNull UUID borrowerId,
        BorrowerType borrowerType,
        @FutureOrPresent LocalDate dueDate
) {}
