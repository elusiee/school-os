package com.empuci.school_mgt_system.modules.grading.dto;
import java.math.BigDecimal;
import java.util.UUID;

public record ScoreLine(
        UUID id,
        String itemName,
        BigDecimal scoreEarned,
        BigDecimal maxScore,
        BigDecimal weightPercentage
) {}