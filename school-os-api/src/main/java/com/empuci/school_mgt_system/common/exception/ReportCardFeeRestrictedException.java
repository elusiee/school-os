package com.empuci.school_mgt_system.common.exception;

import com.empuci.school_mgt_system.modules.finance.dto.response.StudentFeeClearanceResponse;
import lombok.Getter;

/** Thrown when a school's fee-clearance policy blocks a parent from viewing a report card. */
@Getter
public class ReportCardFeeRestrictedException extends RuntimeException {

    private final StudentFeeClearanceResponse decision;

    public ReportCardFeeRestrictedException(StudentFeeClearanceResponse decision) {
        super(decision != null && decision.restrictionReason() != null
                ? decision.restrictionReason()
                : "Report card access is temporarily restricted due to outstanding fees.");
        this.decision = decision;
    }
}
