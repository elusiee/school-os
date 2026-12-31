package com.empuci.school_mgt_system.modules.hostel.enums;

public enum BoardingAllocationStatus {
    DRAFT,
    PENDING_GUARDIAN_AUTH,
    PENDING_APPROVAL,
    APPROVED,
    SCHEDULED,
    ACTIVE,
    TRANSFERRED,
    ENDED,
    REJECTED,
    CANCELLED;

    public boolean occupiesBed() {
        return this == APPROVED || this == SCHEDULED || this == ACTIVE;
    }

    public boolean isTerminal() {
        return this == TRANSFERRED || this == ENDED || this == REJECTED || this == CANCELLED;
    }
}
