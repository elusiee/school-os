package com.empuci.school_mgt_system.common.notification;

/** This worker no longer owns the broadcast (lease expired and another worker took it). */
public class AnnouncementClaimLostException extends RuntimeException {
    public AnnouncementClaimLostException(String message) {
        super(message);
    }
}
