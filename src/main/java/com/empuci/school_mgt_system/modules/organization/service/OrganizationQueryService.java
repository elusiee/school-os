
package com.empuci.school_mgt_system.modules.organization.service;

import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrganizationQueryService {

    private final OrganizationRepository organizationRepository;
    private final BranchRepository branchRepository;

    @Cacheable(
            value = "organizations",
            key = "T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()"
    )
    @Transactional(readOnly = true)
    public Organization getMyOrganization() {
        UUID orgId = TenantContext.getOrganizationId();

        return organizationRepository.findById(orgId)
                .orElseThrow(() ->
                        new RuntimeException("Active organization context missing"));
    }

    @Cacheable(
            value = "branch-lists",
            key = "T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()"
    )
    @Transactional(readOnly = true)
    public List<Branch> getAllBranches() {
        UUID orgId = TenantContext.getOrganizationId();

        return branchRepository.findByOrganizationId(orgId);
    }

    @Cacheable(
            value = "branches",
            key = "T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId() + ':' + #branchId",
            unless = "#result == null"
    )
    @Transactional(readOnly = true)
    public Branch getBranchById(UUID branchId) {
        UUID orgId = TenantContext.getOrganizationId();

        return branchRepository.findByIdAndOrganizationId(branchId, orgId)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Campus resource not found inside your organization domain"));
    }
}
