package com.empuci.school_mgt_system.security;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;

public class TenantContext {
    private static final ThreadLocal<UUID> USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<UUID> ORGANIZATION_ID = new ThreadLocal<>();
    private static final ThreadLocal<Map<UUID, String>> BRANCH_ROLES = new ThreadLocal<>();

    public static void setUserId(UUID userId) { USER_ID.set(userId); }
    public static UUID getUserId() { return USER_ID.get(); }
    public static void setOrganizationId(UUID orgId) { ORGANIZATION_ID.set(orgId); }
    public static UUID getOrganizationId() { return ORGANIZATION_ID.get(); }

    public static void setBranchRoles(Map<UUID, String> roles) { BRANCH_ROLES.set(roles); }
    public static Map<UUID, String> getBranchRoles() {
        Map<UUID, String> roles = BRANCH_ROLES.get();
        return roles == null ? Collections.emptyMap() : roles;
    }

    public static boolean hasRoleAtBranch(UUID branchId, String role) {
        return role.equalsIgnoreCase(getBranchRoles().get(branchId));
    }

    /** MUST be called at the end of every request — see the filter's finally block. */
    public static void clear() {
        USER_ID.remove();
        ORGANIZATION_ID.remove();
        BRANCH_ROLES.remove();
    }
}