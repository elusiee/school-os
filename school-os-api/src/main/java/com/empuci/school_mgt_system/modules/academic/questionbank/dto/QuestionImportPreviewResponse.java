package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import java.util.List;
import java.util.UUID;

public record QuestionImportPreviewResponse(
        UUID batchId,
        String fileSha256,
        int validRows,
        int invalidRows,
        List<Row> rows
) {
    public record Row(
            int rowNumber,
            boolean valid,
            String questionType,
            String promptText,
            List<String> errors,
            List<DuplicateCandidate> possibleDuplicates
    ) {}

    public record DuplicateCandidate(
            UUID questionId,
            int versionNumber,
            double similarity,
            boolean exactMatch,
            String promptText
    ) {}
}
