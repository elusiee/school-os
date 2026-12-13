package com.empuci.school_mgt_system.modules.organization.service;

import com.empuci.school_mgt_system.modules.organization.dto.request.BrandingConfig;
import com.empuci.school_mgt_system.modules.organization.dto.request.BranchCreateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.request.BranchUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.request.OrganizationUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.response.BranchResponse;
import com.empuci.school_mgt_system.modules.organization.dto.response.OrganizationResponse;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.modules.student.dto.request.AdmissionConfig;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.modules.student.service.AdmissionConfigValidator;
import com.empuci.school_mgt_system.modules.student.service.AdmissionNumberFormat;
import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.security.TenantContext;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrganizationService {

    private final BranchRepository branchRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationQueryService organizationQueryService;
    private final CacheManager cacheManager;
    private final AdmissionNumberFormat admissionNumberFormat;
    private final AdmissionConfigValidator admissionConfigValidator;
    private final PlanEntitlementService planEntitlementService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public OrganizationResponse getMyOrganization() {
        return organizationQueryService.getMyOrganization();
    }

    @Transactional
    public OrganizationResponse updateOrganization(OrganizationUpdateRequest request) {
        Organization org = organizationRepository.findById(TenantContext.getOrganizationId())
                .orElseThrow(() -> new RuntimeException("Active organization context missing"));

        // ---- 1. Scalar fields ---------------------------------------------------
        if (request.name() != null)    org.setName(request.name());
        if (request.email() != null)   org.setEmail(request.email());
        if (request.address() != null) org.setAddress(request.address());
        if (request.phone() != null)   org.setPhone(request.phone());

        // ---- 2. Branding config: typed, null-safe, counter-protected -------------
        if (request.brandingConfig() != null) {
            BrandingConfig existing = readExistingBranding(org);
            BrandingConfig merged   = mergeBranding(existing, request.brandingConfig());
            // Only validate when admission settings are actually part of this request.
            // Unrelated branding edits must not fail because of an old stored format.
            if (request.brandingConfig().admissionConfig() != null) {
                admissionConfigValidator.validate(merged.admissionConfig(), org.getId());
            }
            org.setBrandingConfig(objectMapper.convertValue(
                    merged,
                    new TypeReference<Map<String, Object>>() {}
            ));
        }

        // ---- 3. Cache invalidation after commit ----------------------------------
        UUID orgId = org.getId();
        String orgSlug = org.getSlug() != null ? org.getSlug().trim().toLowerCase(java.util.Locale.ROOT) : null;
        afterCommit(() -> {
            Cache orgCache = cacheManager.getCache("organizations");
            if (orgCache != null) orgCache.evict(orgId);
            if (orgSlug != null) {
                Cache preloaderCache = cacheManager.getCache("schoolPreloaderBySlug");
                if (preloaderCache != null) preloaderCache.evict(orgSlug);
            }
        });

        log.info("System Ledger: Organization [{}] updated by tenant admin", orgId);
        return OrganizationResponse.from(organizationRepository.save(org));
    }

    // ============================================================================
    // Branding helpers
    // ============================================================================

    private BrandingConfig readExistingBranding(Organization org) {
        Map<String, Object> raw = org.getBrandingConfig();
        if (raw == null || raw.isEmpty()) return null;
        try {
            return objectMapper.convertValue(raw, BrandingConfig.class);
        } catch (IllegalArgumentException e) {
            log.warn("Existing branding_config for org [{}] cannot be parsed into typed DTO; " +
                            "treating as empty for merge. Raw keys: {}",
                    org.getId(), raw.keySet(), e);
            return null;
        }
    }

    private BrandingConfig mergeBranding(BrandingConfig existing, BrandingConfig incoming) {
        if (existing == null) return incoming;
        if (incoming == null) return existing;

        return new BrandingConfig(
                mergeTheme(existing.theme(), incoming.theme()),
                incoming.assets()      != null ? incoming.assets()      : existing.assets(),
                mergeLayout(existing.layout(), incoming.layout()),
                mergePortal(existing.portal(), incoming.portal()),
                incoming.school()      != null ? incoming.school()      : existing.school(),
                incoming.documents()   != null ? incoming.documents()   : existing.documents(),
                incoming.typography()  != null ? incoming.typography()  : existing.typography(),
                mergeLocalization(existing.localization(), incoming.localization()),
                mergeAdmissionConfig(existing.admissionConfig(), incoming.admissionConfig()),
                mergePreloader(existing.preloader(), incoming.preloader())
        );
    }

    private BrandingConfig.PreloaderConfig mergePreloader(BrandingConfig.PreloaderConfig a,
                                                          BrandingConfig.PreloaderConfig b) {
        if (a == null) return b;
        if (b == null) return a;
        return new BrandingConfig.PreloaderConfig(
                b.mode()                    != null ? b.mode()                    : a.mode(),
                b.name()                    != null ? b.name()                    : a.name(),
                b.tagline()                 != null ? b.tagline()                 : a.tagline(),
                b.variant()                 != null ? b.variant()                 : a.variant(),
                b.accentColor()             != null ? b.accentColor()             : a.accentColor(),
                b.showSchoolLogo()          != null ? b.showSchoolLogo()          : a.showSchoolLogo(),
                b.showProgressBar()         != null ? b.showProgressBar()         : a.showProgressBar(),
                b.transitionOnRouteChange() != null ? b.transitionOnRouteChange() : a.transitionOnRouteChange()
        );
    }

    private BrandingConfig.ThemeConfig mergeTheme(BrandingConfig.ThemeConfig a, BrandingConfig.ThemeConfig b) {
        if (a == null) return b;
        if (b == null) return a;
        return new BrandingConfig.ThemeConfig(
                b.accentColor()     != null ? b.accentColor()     : a.accentColor(),
                b.primaryColor()    != null ? b.primaryColor()    : a.primaryColor(),
                b.sidebarColor()    != null ? b.sidebarColor()    : a.sidebarColor(),
                b.secondaryColor()  != null ? b.secondaryColor()  : a.secondaryColor(),
                b.backgroundColor() != null ? b.backgroundColor() : a.backgroundColor()
        );
    }

    private BrandingConfig.LayoutConfig mergeLayout(BrandingConfig.LayoutConfig a, BrandingConfig.LayoutConfig b) {
        if (a == null) return b;
        if (b == null) return a;
        BrandingConfig.SidebarConfig sa = a.sidebar();
        BrandingConfig.SidebarConfig sb = b.sidebar();
        BrandingConfig.SidebarConfig mergedSidebar;
        if (sa == null)      mergedSidebar = sb;
        else if (sb == null) mergedSidebar = sa;
        else mergedSidebar = new BrandingConfig.SidebarConfig(
                    sb.position()    != null ? sb.position()    : sa.position(),
                    sb.collapsible() != null ? sb.collapsible() : sa.collapsible()
            );
        return new BrandingConfig.LayoutConfig(mergedSidebar);
    }

    private BrandingConfig.PortalConfig mergePortal(BrandingConfig.PortalConfig a, BrandingConfig.PortalConfig b) {
        if (a == null) return b;
        if (b == null) return a;
        return new BrandingConfig.PortalConfig(
                b.showSchoolBranding() != null ? b.showSchoolBranding() : a.showSchoolBranding()
        );
    }

    private BrandingConfig.LocalizationConfig mergeLocalization(BrandingConfig.LocalizationConfig a,
                                                                BrandingConfig.LocalizationConfig b) {
        if (a == null) return b;
        if (b == null) return a;
        return new BrandingConfig.LocalizationConfig(
                b.locale()         != null ? b.locale()         : a.locale(),
                b.currency()       != null ? b.currency()       : a.currency(),
                b.timezone()       != null ? b.timezone()       : a.timezone(),
                b.dateFormat()     != null ? b.dateFormat()     : a.dateFormat(),
                b.timeFormat()     != null ? b.timeFormat()     : a.timeFormat(),
                b.currencySymbol() != null ? b.currencySymbol() : a.currencySymbol()
        );
    }

    /**
     * Merge behaviour for AdmissionConfig, which uses PRIMITIVE fields
     * (boolean, int) rather than boxed types.
     *
     * Nullable String fields (format, prefix, separator, sequenceReset) —
     *   take incoming if present, else existing.
     *
     * Primitive fields split into two categories:
     *   - USER-CONFIGURABLE (enabled, paddingLength) — take from incoming.
     *     Caveat: because primitives can't distinguish "not sent" from "sent as
     *     false/0", a PATCH that includes admissionConfig without these fields
     *     will reset them to their Jackson defaults (true / 4). This matches
     *     the pre-existing behaviour; the frontend sends the full object.
     *
     *   - SYSTEM-MANAGED (currentSequenceCounter, lastSequenceYear) — ALWAYS
     *     taken from existing (DB). A client must never be able to rewind or
     *     fast-forward the admission-number sequence by submitting the counter.
     */
    private AdmissionConfig mergeAdmissionConfig(AdmissionConfig a, AdmissionConfig b) {
        if (a == null) return b;
        if (b == null) return a;

        AdmissionConfig merged = new AdmissionConfig();

        merged.setFormat(b.getFormat() != null
                ? b.getFormat() : a.getFormat());

        merged.setAdmissionNumberPrefix(b.getAdmissionNumberPrefix() != null
                ? b.getAdmissionNumberPrefix() : a.getAdmissionNumberPrefix());

        merged.setAdmissionNumberSeparator(b.getAdmissionNumberSeparator() != null
                ? b.getAdmissionNumberSeparator() : a.getAdmissionNumberSeparator());

        merged.setSequenceReset(b.getSequenceReset() != null
                ? b.getSequenceReset() : a.getSequenceReset());

        // User-configurable primitives — from incoming
        merged.setEnabled(b.isEnabled());
        merged.setPaddingLength(b.getPaddingLength());

        // System-managed primitives — ALWAYS from DB
        merged.setCurrentSequenceCounter(a.getCurrentSequenceCounter());
        merged.setLastSequenceYear(a.getLastSequenceYear());

        return merged;
    }

    // ============================================================================
    // Branch management (unchanged)
    // ============================================================================

    public List<BranchResponse> getAllBranches() {
        return organizationQueryService.getAllBranches();
    }

    public BranchResponse getBranchById(UUID branchId) {
        return organizationQueryService.getBranchById(branchId);
    }

    @Transactional
    public BranchResponse createBranch(BranchCreateRequest request) {
        UUID orgId = TenantContext.getOrganizationId();
        organizationRepository.findByIdWithLock(orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
        boolean isFirstBranch = !branchRepository.existsByOrganizationIdAndIsDefault(orgId, true);
        // The default branch is always allowed so a new school can start.
        if (!isFirstBranch) {
            planEntitlementService.assertWithinLimit(
                    orgId,
                    PlanEntitlementService.MAX_BRANCHES,
                    branchRepository.findByOrganizationId(orgId).size(),
                    1,
                    "branches"
            );
        }

        String code = normalizeBranchCode(request.code());
        if (code != null && branchRepository.existsByOrganizationIdAndCode(orgId, code)) {
            throw new ConflictException(
                    "Branch code " + code + " is already used by another campus in this school.");
        }

        Branch branch = Branch.builder()
                .organization(organizationRepository.findById(orgId)
                        .orElseThrow(() -> new RuntimeException("Active organization context missing")))
                .name(request.name())
                .code(code)
                .address(request.address())
                .timezone(request.timezone())
                .isDefault(isFirstBranch)
                .build();

        branch = branchRepository.save(branch);

        if (isFirstBranch) {
            Organization org = organizationRepository.findById(orgId)
                    .orElseThrow(() -> new RuntimeException("Active organization context missing"));
            org.setDefaultBranchId(branch.getId());
            org.setHasBranches(true);
            organizationRepository.save(org);
        }

        addBranchListCacheEviction(orgId);

        return BranchResponse.from(branch);
    }

    @Transactional
    public BranchResponse updateBranch(UUID branchId, BranchUpdateRequest request) {
        UUID orgId = TenantContext.getOrganizationId();
        Branch branch = branchRepository.findByIdAndOrganizationId(branchId, orgId)
                .orElseThrow(() -> new RuntimeException(
                        "Campus resource not found inside your organization domain"));
        if (request.getName() != null)     branch.setName(request.getName());
        if (request.getAddress() != null)  branch.setAddress(request.getAddress());
        if (request.getTimezone() != null) branch.setTimezone(request.getTimezone());

        // codeProvided separates "field omitted" (leave unchanged) from "explicit null" (clear).
        if (request.isCodeProvided()) {
            String code = normalizeBranchCode(request.getCode());
            if (code == null) {
                if (requiresBranchCode(orgId)) {
                    throw new ConflictException(
                            "This school's admission number format uses {BRANCH}. "
                                    + "Give this campus another code instead of clearing it.");
                }
                branch.setCode(null);
            } else {
                if (branchRepository.existsByOrganizationIdAndCodeAndIdNot(orgId, code, branchId)) {
                    throw new ConflictException(
                            "Branch code " + code + " is already used by another campus in this school.");
                }
                branch.setCode(code);
            }
        }

        afterCommit(() -> {
            Cache listCache   = cacheManager.getCache("branch-lists");
            Cache branchCache = cacheManager.getCache("branches");
            if (listCache != null) listCache.evict(orgId);
            if (branchCache != null && branch.getId() != null) {
                branchCache.evict(orgId + ":" + branch.getId());
            }
        });

        return BranchResponse.from(branchRepository.save(branch));
    }

    /** Makes a branch the organization's main branch, clearing any previous default. */
    @Transactional
    public BranchResponse setDefaultBranch(UUID branchId) {
        UUID orgId = TenantContext.getOrganizationId();
        Organization org = organizationRepository.findByIdWithLock(orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
        Branch target = branchRepository.findByIdAndOrganizationId(branchId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Campus not found"));
        if (Boolean.TRUE.equals(target.getIsArchived())) {
            throw new ConflictException("An archived campus cannot be the main branch.");
        }
        // Bulk update first: JPA flush ordering could otherwise violate the
        // one-default-per-organization partial unique index.
        branchRepository.clearOtherDefaultBranches(orgId, branchId);
        target.setIsDefault(true);
        branchRepository.save(target);
        org.setDefaultBranchId(branchId);
        org.setHasBranches(true);
        organizationRepository.save(org);
        addBranchListCacheEviction(orgId, branchId);
        return BranchResponse.from(target);
    }

    /** Soft-archives a campus. The main branch must be changed first. */
    @Transactional
    public void archiveBranch(UUID branchId) {
        UUID orgId = TenantContext.getOrganizationId();
        Branch branch = branchRepository.findByIdAndOrganizationId(branchId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Campus not found"));
        if (Boolean.TRUE.equals(branch.getIsDefault())) {
            throw new ConflictException("Set another campus as main before archiving this one.");
        }
        branch.setIsArchived(true);
        branch.setIsDefault(false);
        branchRepository.save(branch);
        addBranchListCacheEviction(orgId, branchId);
    }

    @Transactional
    public BranchResponse restoreBranch(UUID branchId) {
        UUID orgId = TenantContext.getOrganizationId();
        Branch branch = branchRepository.findByIdAndOrganizationId(branchId, orgId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Campus not found"));
        if (!Boolean.TRUE.equals(branch.getIsArchived())) {
            throw new ConflictException("This campus is not archived.");
        }
        branch.setIsArchived(false);
        Branch saved = branchRepository.save(branch);
        addBranchListCacheEviction(orgId, branchId);
        return BranchResponse.from(saved);
    }

    // ============================================================================
    // Transaction helper (unchanged)
    // ============================================================================

    private String normalizeBranchCode(String raw) {
        String code = AdmissionNumberFormat.normalizeBranchCode(raw);
        if (code == null) return null;
        if (!AdmissionNumberFormat.isValidBranchCode(code)) {
            throw new IllegalArgumentException(AdmissionNumberFormat.BRANCH_CODE_RULE_MESSAGE);
        }
        return code;
    }

    private boolean requiresBranchCode(UUID organizationId) {
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new RuntimeException("Active organization context missing"));
        Map<String, Object> branding = org.getBrandingConfig();
        Object raw = branding == null ? null : branding.get("admissionConfig");
        if (raw == null) return false;
        AdmissionConfig config = objectMapper.convertValue(raw, AdmissionConfig.class);
        return config.isEnabled() && admissionNumberFormat.usesBranch(config);
    }

    private void addBranchListCacheEviction(UUID organizationId, UUID... branchIds) {
        afterCommit(() -> {
            Cache listCache = cacheManager.getCache("branch-lists");
            if (listCache != null) listCache.evict(organizationId);
            Cache branchCache = cacheManager.getCache("branches");
            if (branchCache != null) {
                for (UUID branchId : branchIds) {
                    branchCache.evict(organizationId + ":" + branchId);
                }
            }
        });
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { action.run(); }
            });
        } else {
            action.run();
        }
    }
}