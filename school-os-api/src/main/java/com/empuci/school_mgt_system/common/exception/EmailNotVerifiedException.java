package com.empuci.school_mgt_system.common.exception;

/**
 * Raised when a school owner tries to sign in before confirming their address.
 * Only users issued a school-registration verification token are affected.
 */
public class EmailNotVerifiedException extends RuntimeException {

    public static final String CODE = "EMAIL_NOT_VERIFIED";

    public EmailNotVerifiedException() {
        super("Please confirm your school email address before signing in.");
    }

    public String code() {
        return CODE;
    }
}
