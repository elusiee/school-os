package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import java.util.List;
import java.util.UUID;

public record QuestionImportConfirmResponse(
        UUID batchId,
        int createdCount,
        int skippedCount,
        List<UUID> createdQuestionIds
) {}
