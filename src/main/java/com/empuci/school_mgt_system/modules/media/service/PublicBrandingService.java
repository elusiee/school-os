package com.empuci.school_mgt_system.modules.media.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.entity.OrganizationBranding;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService.AssetContent;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;

/**
 * The school logo for the (signed-out) login screen.
 *
 * This is the ONLY unauthenticated read of school data in the media module, and it is deliberately narrow:
 *  - it serves one thing, the picture the school chose as its logo (never a list, never any other asset);
 *  - the school is found from the URL slug; the logo asset is then loaded WITH that school's id;
 *  - the answer for "no such school", "no logo" and "feature off" is the same 404;
 *  - only png / jpeg / webp (no SVG, so no script can ride along).
 */
@Service
@RequiredArgsConstructor
public class PublicBrandingService {

    private static final Set<String> LOGO_TYPES = Set.of("image/png", "image/jpeg", "image/webp");

    private final OrganizationRepository organizationRepository;
    private final OrganizationBrandingRepository brandingRepository;
    private final AssetRepository assetRepository;
    private final AssetStorage storage;

    @Value("${app.assets.public-logo-enabled:true}")
    private boolean enabled;

    @Transactional(readOnly = true)
    public AssetContent logoForSlug(String schoolSlug) {
        if (!enabled || schoolSlug == null) {
            throw notFound();
        }
        String slug = schoolSlug.trim().toLowerCase(Locale.ROOT);
        if (!slug.matches("[a-z0-9]+(?:-[a-z0-9]+)*")) {
            throw notFound();
        }

        Organization organization = organizationRepository.findBySlug(slug).orElseThrow(PublicBrandingService::notFound);

        OrganizationBranding branding = brandingRepository.findById(organization.getId())
                .orElseThrow(PublicBrandingService::notFound);
        if (branding.getLogoAssetId() == null) {
            throw notFound();
        }

        Asset logo = assetRepository.findByIdAndOrganizationId(branding.getLogoAssetId(), organization.getId())
                .filter(a -> LOGO_TYPES.contains(a.getContentType()))
                .orElseThrow(PublicBrandingService::notFound);

        return new AssetContent(logo.getOriginalFilename(), logo.getContentType(),
                storage.read(logo.getStorageKey()), logo.getSha256(), true);
    }

    private static ResourceNotFoundException notFound() {
        return new ResourceNotFoundException("Logo not found");
    }
}
