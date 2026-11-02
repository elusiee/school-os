package com.empuci.school_mgt_system.security;

import jakarta.persistence.PrePersist;

import java.util.UUID;

/**
 * Stamps organization_id on every new TenantScoped row from the JWT tenant,
 * so no service has to remember to set it by hand.
 */
public class TenantEntityListener {

    @PrePersist
    public void stampTenant(Object entity) {
        if (entity instanceof TenantScoped scoped && scoped.getOrganizationId() == null) {
            UUID orgId = TenantContext.getOrganizationId();
            if (orgId == null) {
                throw new IllegalStateException(
                        "Cannot save " + entity.getClass().getSimpleName() + ": no tenant in context");
            }
            scoped.setOrganizationId(orgId);
        }
    }
}
