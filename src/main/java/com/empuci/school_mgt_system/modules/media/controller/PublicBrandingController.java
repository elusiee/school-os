package com.empuci.school_mgt_system.modules.media.controller;

import com.empuci.school_mgt_system.modules.media.service.AssetService.AssetContent;
import com.empuci.school_mgt_system.modules.media.service.PublicBrandingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * GET /{schoolSlug}/api/v1/auth/branding/logo : NO sign-in needed, for the login screen.
 *
 * It sits under /auth/ on purpose: that path is already skipped by the tenant and branch interceptors
 * (there is no token yet), and SecurityConfig permits exactly this one GET. Rate limiting still applies.
 * Usable straight from an image tag:  &lt;img src="https://api.example.com/greenfield/api/v1/auth/branding/logo"&gt;
 */
@RestController
@RequestMapping("/auth/branding")
@RequiredArgsConstructor
public class PublicBrandingController {

    private static final String CONTENT_SECURITY_POLICY = "Content-Security-Policy";

    private final PublicBrandingService publicBrandingService;

    @GetMapping("/logo")
    public ResponseEntity<byte[]> logo(
            @PathVariable("schoolSlug") String schoolSlug,
            @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch
    ) {
        AssetContent logo = publicBrandingService.logoForSlug(schoolSlug);

        String etag = "\"" + logo.sha256() + "\"";
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(logo.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(logo.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header(CONTENT_SECURITY_POLICY, "default-src 'none'; sandbox")
                .header("Cross-Origin-Resource-Policy", "cross-origin")
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=300, must-revalidate")
                .eTag(etag)
                .body(logo.bytes());
    }
}
