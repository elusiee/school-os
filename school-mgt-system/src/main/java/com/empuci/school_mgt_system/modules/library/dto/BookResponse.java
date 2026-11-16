package com.empuci.school_mgt_system.modules.library.dto;

import java.time.Instant;
import java.util.UUID;

public record BookResponse(UUID id, UUID branchId, String title, String author, String isbn,
                           String category, Integer publishedYear, Integer totalCopies,
                           Integer availableCopies, boolean archived, Instant createdAt, Instant updatedAt) {}
