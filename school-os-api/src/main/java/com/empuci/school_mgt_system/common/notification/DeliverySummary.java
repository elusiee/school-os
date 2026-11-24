package com.empuci.school_mgt_system.common.notification;

/** Where a broadcast stands after one worker pass, counted from the delivery ledger. */
public record DeliverySummary(long sent, long failed, long pending) {

    public long total() {
        return sent + failed + pending;
    }

    /** Every delivery has been sent. */
    public boolean fullyDelivered() {
        return total() > 0 && failed == 0 && pending == 0;
    }
}
