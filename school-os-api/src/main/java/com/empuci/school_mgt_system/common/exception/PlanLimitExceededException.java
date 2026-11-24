package com.empuci.school_mgt_system.common.exception;

/**
 * Raised when a plan LIMIT resource would be exceeded by a write.
 */
public class PlanLimitExceededException extends RuntimeException {

    public static final String CODE = "PLAN_LIMIT_REACHED";

    private final String resourceCode;

    public PlanLimitExceededException(String resourceCode, String message) {
        super(message);
        this.resourceCode = resourceCode;
    }

    public String code() {
        return CODE;
    }

    public String resourceCode() {
        return resourceCode;
    }
}
