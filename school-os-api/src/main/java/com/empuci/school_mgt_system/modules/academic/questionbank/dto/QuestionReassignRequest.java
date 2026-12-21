package com.empuci.school_mgt_system.modules.academic.questionbank.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record QuestionReassignRequest(@NotNull UUID newOwnerUserId) {}
