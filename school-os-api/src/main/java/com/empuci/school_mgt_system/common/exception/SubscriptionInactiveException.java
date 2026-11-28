package com.empuci.school_mgt_system.common.exception;

/** Raised when an organisation has no active, unexpired subscription. */
public class SubscriptionInactiveException extends RuntimeException {

    public static final String CODE = "SUBSCRIPTION_INACTIVE";

    public SubscriptionInactiveException(String message) {
        super(message);
    }

    public String code() {
        return CODE;
    }
}
