package com.empuci.school_mgt_system.modules.organization.service;

import com.empuci.school_mgt_system.modules.organization.dto.request.BranchUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.request.OrganizationUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.dto.request.BranchCreateRequest;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.dto.request.AdmissionConfig;
import com.empuci.school_mgt_system.security.TenantContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.CacheManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrganizationService {

    private final BranchRepository branchRepository;
    private final OrganizationRepository organizationRepository;
    private final CacheManager cacheManager;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Cacheable(
            value = "organizations",
            key = "T(com.empuci.school_mgt_system.security.TenantContext).getOrganizationId()"
    )
    @Transactional(readOnly = true)
    public Organization getMyOrganization() {
        UUID orgId = TenantContext.getOrganizationId();
        return organizationRepository.findById(orgId)
                .orElseThrow(() -> new RuntimeException("Active organization context missing"));
    }

    @Transactional
    public Organization updateOrganization(OrganizationUpdateRequest request) {
        Organization org = getMyOrganization();
        if (request.name() != null) org.setName(request.name());
        if (request.slug() != null) org.setSlug(request.slug());
        if (request.email() != null) org.setEmail(request.email());
        if (request.address() != null) org.setAddress(request.address());
        if (request.phone() != null) org.setPhone(request.phone());

        // Process incoming branding payload safely without breaking current admission counters
        if (request.brandingConfig() != null) {
            try {
                log.info("System Ledger: Deserializing stringified branding payload for organization: [{}]", org.getId());
                Map<String, Object> parsedConfigMap = objectMapper.readValue(
                        objectMapper.writeValueAsString(request.brandingConfig()),
                        new TypeReference<>() {}
                );

                // 💡 SAFETY MERGE BLOCK KICKS IN HERE:
                // 1. Fetch whatever branding map currently exists inside the database row right now
                Map<String, Object> existingBranding = org.getBrandingConfig();

                // 2. Extract the live counter values currently running in production
                Object existingNode = existingBranding != null ? existingBranding.get("admissionConfig") : null;
                AdmissionConfig liveConfig = existingNode != null
                        ? objectMapper.convertValue(existingNode, AdmissionConfig.class)
                        : new AdmissionConfig();

                // 3. Extract what the frontend admin sent in this update payload request
                Object incomingNode = parsedConfigMap.get("admissionConfig");
                AdmissionConfig updatedConfig = incomingNode != null
                        ? objectMapper.convertValue(incomingNode, AdmissionConfig.class)
                        : new AdmissionConfig();

                // 4. Force the database's active counter onto the new configuration to protect it from manual overrides
                updatedConfig.setCurrentSequenceCounter(liveConfig.getCurrentSequenceCounter());

                // 5. Re-inject the protected mapping back into the clean payload map before writing to database cell blocks
                Map<String, Object> synchronizedMap = objectMapper.convertValue(updatedConfig, Map.class);
                parsedConfigMap.put("admissionConfig", synchronizedMap);

                // Commit the safe combined map properties out
                org.setBrandingConfig(parsedConfigMap);

            } catch (Exception e) {
                log.error("CRITICAL: Failed to clean incoming branding_config metadata strings mapping pass", e);
            }
        }

        log.info("System Ledger: Overwriting branding metadata config parameters for Tenant: [{}]", org.getId());

        UUID orgId = TenantContext.getOrganizationId();
        afterCommit(() -> {
            Cache orgCache   = cacheManager.getCache("organizations");
            if (orgCache    != null) orgCache.evict(orgId);
        });

        return organizationRepository.save(org);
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
                .orElseThrow(() -> new RuntimeException("Campus resource not found inside your organization domain"));
    }

    @Transactional
    public Branch createBranch(BranchCreateRequest request) {
        UUID orgId = TenantContext.getOrganizationId();

        // If it's the first branch under this tenant, treat it as the default campus
        boolean isFirstBranch = !branchRepository.existsByOrganizationIdAndIsDefault(orgId, true);

        Branch branch = Branch.builder()
                .organization(organizationRepository.findById(orgId)
                        .orElseThrow(() -> new RuntimeException("Active organization context missing")))
                .name(request.name())
                .address(request.address())
                .timezone(request.timezone())
                .isDefault(isFirstBranch)
                .build();

        branch = branchRepository.save(branch);

        // If it's the first branch, register it on the primary organization mapping as well
        if (isFirstBranch) {
            Organization org = getMyOrganization();
            org.setDefaultBranchId(branch.getId());
            org.setHasBranches(true);
            organizationRepository.save(org);
        }

        afterCommit(() -> {
            Cache listCache  = cacheManager.getCache("branch-lists");
            if (listCache   != null) listCache.evict(orgId);
        });

        return branch;
    }

    @Transactional
    public Branch updateBranch(UUID branchId, BranchUpdateRequest request) {
        Branch branch = getBranchById(branchId);
        if (request.name() != null) branch.setName(request.name());
        if (request.address() != null) branch.setAddress(request.address());
        if (request.timezone() != null) branch.setTimezone(request.timezone());

        UUID orgId = TenantContext.getOrganizationId();
        afterCommit(() -> {
            Cache listCache  = cacheManager.getCache("branch-lists");
            Cache branchCache = cacheManager.getCache("branches");
            if (listCache   != null) listCache.evict(orgId);
            if (branchCache != null && branch.getId() != null) {
                branchCache.evict(orgId + ":" + branch.getId());
            }
        });

        return branchRepository.save(branch);
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { action.run(); }
            });
        } else {
            action.run(); // no active tx (e.g. read-only or test without tx)
        }
    }
}
