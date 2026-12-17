package com.empuci.school_mgt_system.modules.tenantlifecycle.controller;

import com.empuci.school_mgt_system.modules.admin.entity.TenantExport;
import com.empuci.school_mgt_system.modules.organization.dto.response.OrganizationResponse;
import com.empuci.school_mgt_system.modules.tenantlifecycle.dto.TenantDeletionRequest;
import com.empuci.school_mgt_system.modules.tenantlifecycle.dto.TenantExportResponse;
import com.empuci.school_mgt_system.modules.tenantlifecycle.service.TenantLifecycleService;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Owner-facing export and deletion endpoints. They live under {@code /organizations/me} so a
 * caller can only ever act on the school in their own token.
 */
@RestController
@RequestMapping("/organizations/me")
@RequiredArgsConstructor
public class TenantLifecycleController {

    private final TenantLifecycleService lifecycle;

    @GetMapping("/exports")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_EXPORT')")
    public ResponseEntity<List<TenantExportResponse>> listExports() {
        UUID organizationId = TenantContext.getOrganizationId();
        return ResponseEntity.ok(lifecycle.listExports(organizationId));
    }

    @PostMapping("/exports")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_EXPORT')")
    public ResponseEntity<TenantExportResponse> requestExport(Authentication authentication) {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = TenantContext.getUserId();
        TenantExportResponse response = lifecycle.requestExport(
                organizationId, userId, authentication == null ? null : authentication.getName());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping("/exports/{exportId}/download")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_EXPORT')")
    public ResponseEntity<InputStreamResource> download(@PathVariable UUID exportId,
                                                        Authentication authentication) throws IOException {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = TenantContext.getUserId();
        TenantExport export = lifecycle.requireDownloadable(organizationId, exportId);
        InputStream stream = lifecycle.openDownload(export);
        lifecycle.recordDownload(export, userId, authentication == null ? null : authentication.getName());

        String fileName = export.getOrganizationSlug() + "-data-" + LocalDate.now() + ".zip";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentDisposition(ContentDisposition.attachment().filename(fileName).build());
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(new InputStreamResource(stream));
    }

    @PostMapping("/deletion-request")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_DELETE')")
    public ResponseEntity<OrganizationResponse> requestDeletion(
            @Valid @RequestBody TenantDeletionRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = TenantContext.getUserId();
        OrganizationResponse response = lifecycle.requestDeletion(
                organizationId, userId,
                authentication == null ? null : authentication.getName(),
                request,
                clientIp(httpRequest),
                httpRequest.getHeader("User-Agent"));
        return ResponseEntity.ok(response);
    }

    @PostMapping("/deletion-cancel")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_DELETE')")
    public ResponseEntity<OrganizationResponse> cancelDeletion(Authentication authentication,
                                                               HttpServletRequest httpRequest) {
        UUID organizationId = TenantContext.getOrganizationId();
        UUID userId = TenantContext.getUserId();
        OrganizationResponse response = lifecycle.cancelDeletion(
                organizationId, userId,
                authentication == null ? null : authentication.getName(),
                clientIp(httpRequest),
                httpRequest.getHeader("User-Agent"));
        return ResponseEntity.ok(response);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
