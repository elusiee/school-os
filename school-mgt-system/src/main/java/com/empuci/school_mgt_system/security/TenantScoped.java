package com.empuci.school_mgt_system.security;

import java.util.UUID;

/** Marks an entity that belongs to exactly one school (organization). */
public interface TenantScoped {
    UUID getOrganizationId();
    void setOrganizationId(UUID organizationId);
}
