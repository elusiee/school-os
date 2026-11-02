package com.empuci.school_mgt_system.common.exception;

/**
 * The request clashes with existing data, for example a duplicate admission number. Maps to HTTP 409.
 */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
