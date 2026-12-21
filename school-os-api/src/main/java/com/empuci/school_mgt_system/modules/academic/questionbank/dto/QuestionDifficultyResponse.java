package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import java.util.UUID;

public record QuestionDifficultyResponse(UUID id, String label, boolean standard) {}
