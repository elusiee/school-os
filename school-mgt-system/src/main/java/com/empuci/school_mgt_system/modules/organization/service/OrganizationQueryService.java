package com.empuci.school_mgt_system.modules.organization.service;

import com.empuci.school_mgt_system.modules.organization.dto.response.BranchResponse;
import com.empuci.school_mgt_system.modules.organization.dto.response.OrganizationResponse;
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

/**
 * Read-only, cache-backed organization lookups.
 *
 * Responses are mapped to immutable DTOs while the read transaction is still
 * open, so callers (and the cache) never hold a detached JPA entity.
 */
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
    public OrganizationResponse getMyOrganization() {
        UUID orgId = TenantContext.getOrganizationId();

        Organization organization = organizationRepository.findById(orgId)
                .orElseThrow(() ->
                        new RuntimeException("Active organization context missing"));
        return OrganizationResponse.from(organization);
    }

    /**
     * Branch metadata is school-level reference data. It is deliberately scoped
     * by organization rather than by the caller's active branch: BRANCH_VIEW is
     * a SCHOOL-module permission held by branch-scoped principals, and
     * BranchResponse excludes student/staff records. Cross-organization reads
     * remain denied by the organization filter.
     */
    @Cacheable(
            value = "branch-lists",
            key = "T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()"
    )
    @Transactional(readOnly = true)
    public List<BranchResponse> getAllBranches() {
        UUID orgId = TenantContext.getOrganizationId();

        return branchRepository.findByOrganizationId(orgId)
                .stream()
                .map(BranchResponse::from)
                .toList();
    }

    @Cacheable(
            value = "branches",
            key = "T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId() + ':' + #branchId",
            unless = "#result == null"
    )
    @Transactional(readOnly = true)
    public BranchResponse getBranchById(UUID branchId) {
        UUID orgId = TenantContext.getOrganizationId();

        Branch branch = branchRepository.findByIdAndOrganizationId(branchId, orgId)
                .orElseThrow(() ->
                        new RuntimeException(
                                "Campus resource not found inside your organization domain"));
        return BranchResponse.from(branch);
    }
}
