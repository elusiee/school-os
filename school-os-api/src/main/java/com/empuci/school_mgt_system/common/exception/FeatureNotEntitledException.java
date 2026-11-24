package com.empuci.school_mgt_system.common.exception;

/**
 * Raised when a plan FLAG resource disables a feature for the school.
 */
public class FeatureNotEntitledException extends RuntimeException {

    public static final String CODE = "FEATURE_NOT_ENTITLED";

    private final String resourceCode;

    public FeatureNotEntitledException(String resourceCode, String message) {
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
