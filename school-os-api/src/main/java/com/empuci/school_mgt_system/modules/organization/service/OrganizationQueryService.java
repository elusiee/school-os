package com.empuci.school_mgt_system.modules.organization.service;

import com.empuci.school_mgt_system.modules.identity.dto.response.SchoolPreloaderConfigResponse;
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
import java.util.Locale;
import java.util.Map;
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

    /**
     * Public, strictly slug-scoped lookup returning ONLY non-sensitive preloader branding
     * for the requested school. Never crosses tenant boundaries and returns null for unknown slugs.
     */
    @Cacheable(
            value = "schoolPreloaderBySlug",
            key = "#normalizedSlug",
            unless = "#result == null"
    )
    @Transactional(readOnly = true)
    public SchoolPreloaderConfigResponse getPublicPreloaderBySlug(String normalizedSlug) {
        if (normalizedSlug == null || normalizedSlug.isBlank()) {
            return null;
        }
        Organization org = organizationRepository.findBySlug(normalizedSlug.trim().toLowerCase(Locale.ROOT))
                .orElse(null);
        if (org == null) {
            return null;
        }
        Map<String, Object> branding = org.getBrandingConfig();
        Map<String, Object> preloaderMap = asMap(branding != null ? branding.get("preloader") : null);
        Map<String, Object> assetsMap = asMap(branding != null ? branding.get("assets") : null);
        Map<String, Object> schoolMap = asMap(branding != null ? branding.get("school") : null);
        Map<String, Object> themeMap = asMap(branding != null ? branding.get("theme") : null);

        String mode = asUpper(preloaderMap != null ? preloaderMap.get("mode") : null);
        if (mode == null || (!mode.equals("CUSTOM") && !mode.equals("DISABLED") && !mode.equals("INHERIT"))) {
            mode = "INHERIT";
        }
        String name = asTrimmedString(preloaderMap != null ? preloaderMap.get("name") : null);
        String tagline = asTrimmedString(preloaderMap != null ? preloaderMap.get("tagline") : null);
        String variant = asUpper(preloaderMap != null ? preloaderMap.get("variant") : null);
        String accentColor = asTrimmedString(preloaderMap != null ? preloaderMap.get("accentColor") : null);
        if ((accentColor == null || accentColor.isBlank()) && "CUSTOM".equals(mode) && themeMap != null) {
            accentColor = asTrimmedString(themeMap.get("primaryColor"));
        }
        Boolean showSchoolLogo = preloaderMap != null ? asBoolean(preloaderMap.get("showSchoolLogo")) : null;
        Boolean showProgressBar = preloaderMap != null ? asBoolean(preloaderMap.get("showProgressBar")) : null;
        Boolean transitionOnRouteChange = preloaderMap != null ? asBoolean(preloaderMap.get("transitionOnRouteChange")) : null;

        String schoolLogo = ("CUSTOM".equals(mode) && Boolean.TRUE.equals(showSchoolLogo) && assetsMap != null)
                ? asTrimmedString(assetsMap.get("logo"))
                : null;
        String schoolName = asTrimmedString(schoolMap != null ? schoolMap.get("name") : null);
        if (schoolName == null || schoolName.isBlank()) {
            schoolName = org.getName();
        }

        return new SchoolPreloaderConfigResponse(
                mode,
                name,
                tagline,
                variant,
                accentColor,
                showSchoolLogo,
                showProgressBar,
                transitionOnRouteChange,
                schoolLogo,
                "CUSTOM".equals(mode) ? schoolName : null
        );
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    private static String asTrimmedString(Object value) {
        if (!(value instanceof String s)) return null;
        String trimmed = s.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String asUpper(Object value) {
        String s = asTrimmedString(value);
        return s != null ? s.toUpperCase(Locale.ROOT) : null;
    }

    private static Boolean asBoolean(Object value) {
        return value instanceof Boolean b ? b : null;
    }
}
