package com.empuci.school_mgt_system.common.notification;

/**
 * A problem retrying cannot fix (no recipients, bad template variable...).
 * The worker finishes the broadcast as FAILED instead of re-queueing it.
 */
public class AnnouncementDeliveryException extends RuntimeException {
    public AnnouncementDeliveryException(String message) {
        super(message);
    }

    public AnnouncementDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
