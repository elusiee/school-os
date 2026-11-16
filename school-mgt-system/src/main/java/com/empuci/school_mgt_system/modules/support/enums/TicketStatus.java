package com.empuci.school_mgt_system.modules.support.enums;

public enum TicketStatus {
    OPEN,
    IN_PROGRESS,
    WAITING_FOR_CUSTOMER,
    WAITING_FOR_SUPPORT,
    RESOLVED,
    CLOSED;

    /** CLOSED tickets accept no replies or uploads until they are reopened. */
    public boolean isClosed() {
        return this == CLOSED;
    }

    /** RESOLVED and CLOSED tickets can be reopened by the customer. */
    public boolean isReopenable() {
        return this == RESOLVED || this == CLOSED;
    }
}
