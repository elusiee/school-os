package com.empuci.school_mgt_system.modules.library.dto;

import com.empuci.school_mgt_system.modules.library.entity.BookLoan;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record LoanResponse(
        UUID id,
        UUID bookId,
        String bookTitle,
        UUID borrowerId,

        String borrowerName,
        UUID branchId,
        LocalDate dueDate,
        Instant issuedAt,
        Instant returnedAt,
        BookLoan.LoanStatus status
) {}
