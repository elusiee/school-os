package com.empuci.school_mgt_system.modules.careers.interview.dto;

public record InterviewCancelRequest(
        String internalReason,
        String messageForCandidate
) {}
