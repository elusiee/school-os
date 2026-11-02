package com.empuci.school_mgt_system.modules.library.dto;

import java.time.Instant;
import java.util.UUID;

public record LibraryReportResponse(UUID branchId, long totalBooks, long totalCopies,
                                    long availableCopies, long activeLoans, long overdueLoans,
                                    Instant generatedAt) {}
