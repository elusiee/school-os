package com.empuci.school_mgt_system.modules.tenantlifecycle.service;

import com.empuci.school_mgt_system.modules.organization.dto.response.OrganizationResponse;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.entity.OrganizationLifecycleStatus;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.tenantlifecycle.config.TenantLifecycleProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * The only place that changes an organization's lifecycle columns, so the grace window is computed
 * identically no matter whether the owner or a platform administrator started the process.
 */
@Service
@RequiredArgsConstructor
public class OrganizationLifecycleWriter {

    private final OrganizationRepository organizations;
    private final TenantLifecycleProperties properties;

    @Transactional(transactionManager = "schoolTransactionManager", readOnly = true)
    public OrganizationResponse read(UUID organizationId) {
        return organizations.findById(organizationId)
                .map(OrganizationResponse::from)
                .orElseThrow(() -> new IllegalStateException("Organization not found"));
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public OrganizationResponse markPending(UUID organizationId, UUID actorId, String reason) {
        Organization organization = organizations.findByIdWithLock(organizationId)
                .orElseThrow(() -> new IllegalStateException("Organization not found"));

        Instant now = Instant.now();
        organization.setLifecycleStatus(OrganizationLifecycleStatus.PENDING_DELETION);
        organization.setDeletionRequestedAt(now);
        organization.setDeletionScheduledFor(now.plus(properties.getGraceDays(), ChronoUnit.DAYS));
        organization.setDeletionRequestedBy(actorId);
        organization.setDeletionReason(reason);
        organization.setUpdatedAt(now);
        return OrganizationResponse.from(organizations.save(organization));
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public OrganizationResponse markActive(UUID organizationId) {
        Organization organization = organizations.findByIdWithLock(organizationId)
                .orElseThrow(() -> new IllegalStateException("Organization not found"));
        organization.setLifecycleStatus(OrganizationLifecycleStatus.ACTIVE);
        organization.setDeletionRequestedAt(null);
        organization.setDeletionScheduledFor(null);
        organization.setDeletionRequestedBy(null);
        organization.setDeletionReason(null);
        organization.setUpdatedAt(Instant.now());
        return OrganizationResponse.from(organizations.save(organization));
    }
}
