package com.empuci.school_mgt_system.security;

import java.util.UUID;

public class BranchContext {
    private static final ThreadLocal<UUID> currentBranchId = new ThreadLocal<>();

    public static void setBranchId(UUID branchId) {
        currentBranchId.set(branchId);
    }

    public static UUID getBranchId() {
        return currentBranchId.get();
    }

    public static void clear() {
        currentBranchId.remove();
    }
}
