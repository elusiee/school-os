package com.empuci.school_mgt_system.modules.media.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.media.dto.request.SetLogoRequest;
import com.empuci.school_mgt_system.modules.media.dto.response.BrandingResponse;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * The school's own logo. Reading it needs no special permission (every signed-in member of the
 * school sees the logo in the app); choosing or removing it needs BRANDING_MANAGE.
 * Becomes /{schoolSlug}/api/v1/branding.
 */
@RestController
@RequestMapping("/branding")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "branding", displayName = "branding")
public class BrandingController {

    private final AssetService assetService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<BrandingResponse> branding() {
        return ResponseEntity.ok(assetService.branding());
    }

    /** The logo image, ready for an image view. 404 when no logo is set. */
    @GetMapping("/logo")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> logo(
            @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch
    ) {
        return AssetHttp.content(assetService.logoContent(), true, ifNoneMatch);
    }

    @PutMapping("/logo")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'BRANDING_MANAGE')")
    public ResponseEntity<BrandingResponse> setLogo(@Valid @RequestBody SetLogoRequest request) {
        return ResponseEntity.ok(assetService.setLogo(request.assetId()));
    }

    @DeleteMapping("/logo")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'BRANDING_MANAGE')")
    public ResponseEntity<Void> clearLogo() {
        assetService.clearLogo();
        return ResponseEntity.noContent().build();
    }
}
