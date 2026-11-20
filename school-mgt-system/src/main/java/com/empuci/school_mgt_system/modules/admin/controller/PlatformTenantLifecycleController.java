package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.entity.TenantExport;
import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.organization.dto.response.OrganizationResponse;
import com.empuci.school_mgt_system.modules.tenantlifecycle.dto.*;
import com.empuci.school_mgt_system.modules.tenantlifecycle.service.PlatformTenantLifecycleService;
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
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Platform-console endpoints for exporting, scheduling, purging and restoring a single school.
 *
 * <p>Each destructive operation has its own permission code so a support role can be given
 * "export and restore" without the power to wipe a tenant. The password (and second factor when
 * enrolled) is verified inside the service, not here.</p>
 */
@RestController
@RequestMapping("/organizations")
@RequiredArgsConstructor
public class PlatformTenantLifecycleController {

    private final PlatformTenantLifecycleService lifecycle;

    // --- Archives for one school ---

    @GetMapping("/{organizationId}/exports")
    @PreAuthorize("hasAuthority('ORGANIZATION_EXPORT')")
    public ResponseEntity<List<TenantExportResponse>> listExports(@PathVariable UUID organizationId) {
        return ResponseEntity.ok(lifecycle.listExports(organizationId));
    }

    @PostMapping("/{organizationId}/exports")
    @PreAuthorize("hasAuthority('ORGANIZATION_EXPORT')")
    public ResponseEntity<TenantExportResponse> requestExport(
            @PathVariable UUID organizationId,
            @AuthenticationPrincipal AdminAuthenticatedUser admin) {
        TenantExportResponse response = lifecycle.requestExport(
                organizationId, admin.adminId(), admin.email());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(response);
    }

    @GetMapping("/{organizationId}/exports/{exportId}/download")
    @PreAuthorize("hasAuthority('ORGANIZATION_EXPORT')")
    public ResponseEntity<InputStreamResource> download(@PathVariable UUID organizationId,
                                                        @PathVariable UUID exportId,
                                                        @AuthenticationPrincipal AdminAuthenticatedUser admin)
            throws IOException {
        TenantExport export = lifecycle.requireDownloadable(exportId);
        if (!export.getOrganizationId().equals(organizationId)) {
            return ResponseEntity.notFound().build();
        }
        InputStream stream = lifecycle.openDownload(export);
        lifecycle.recordDownload(export, admin.adminId());

        String fileName = export.getOrganizationSlug() + "-data-" + LocalDate.now() + ".zip";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentDisposition(ContentDisposition.attachment().filename(fileName).build());
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(new InputStreamResource(stream));
    }

    // --- Scheduling and cancelling deletion ---

    @PostMapping("/{organizationId}/deletion-request")
    @PreAuthorize("hasAuthority('ORGANIZATION_DELETE')")
    public ResponseEntity<OrganizationResponse> requestDeletion(
            @PathVariable UUID organizationId,
            @Valid @RequestBody TenantDeletionRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            HttpServletRequest httpRequest) {
        OrganizationResponse response = lifecycle.requestDeletion(
                organizationId, admin.adminId(), admin.email(), request,
                clientIp(httpRequest), httpRequest.getHeader("User-Agent"));
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{organizationId}/deletion-cancel")
    @PreAuthorize("hasAuthority('ORGANIZATION_RESTORE')")
    public ResponseEntity<OrganizationResponse> cancelDeletion(
            @PathVariable UUID organizationId,
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            HttpServletRequest httpRequest) {
        OrganizationResponse response = lifecycle.cancelDeletion(
                organizationId, admin.adminId(), admin.email(),
                clientIp(httpRequest), httpRequest.getHeader("User-Agent"));
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{organizationId}/purge")
    @PreAuthorize("hasAuthority('ORGANIZATION_PURGE')")
    public ResponseEntity<TenantPurgeResponse> forcePurge(
            @PathVariable UUID organizationId,
            @Valid @RequestBody TenantDeletionRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            HttpServletRequest httpRequest) {
        TenantPurgeResponse response = TenantPurgeResponse.from(lifecycle.forcePurge(
                organizationId, admin.adminId(), admin.email(), request,
                clientIp(httpRequest), httpRequest.getHeader("User-Agent")));
        return ResponseEntity.ok(response);
    }

    // --- Restorable archives (survive the school) ---

    @GetMapping("/archives")
    @PreAuthorize("hasAuthority('ORGANIZATION_RESTORE')")
    public ResponseEntity<List<TenantArchiveResponse>> listArchives() {
        return ResponseEntity.ok(lifecycle.listArchives());
    }

    @PostMapping("/archives/{exportId}/restore")
    @PreAuthorize("hasAuthority('ORGANIZATION_RESTORE')")
    public ResponseEntity<TenantRestoreResponse> restore(
            @PathVariable UUID exportId,
            @Valid @RequestBody TenantRestoreRequest request,
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            HttpServletRequest httpRequest) {
        TenantRestoreResponse response = TenantRestoreResponse.from(lifecycle.restore(
                exportId, request, admin.adminId(), admin.email(),
                clientIp(httpRequest), httpRequest.getHeader("User-Agent")));
        return ResponseEntity.ok(response);
    }

    /**
     * Restores a ZIP that was downloaded earlier. The confirmation slug and the credentials are
     * form fields next to the file so a plain HTML form can drive it as well as the console.
     */
    @PostMapping(value = "/archives/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('ORGANIZATION_RESTORE')")
    public ResponseEntity<TenantRestoreResponse> importArchive(
            @RequestPart("file") MultipartFile file,
            @RequestParam("confirmSlug") String confirmSlug,
            @RequestParam("password") String password,
            @RequestParam(value = "code", required = false) String code,
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            HttpServletRequest httpRequest) throws IOException {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().build();
        }
        Path temp = Files.createTempFile("tenant-import-", ".zip");
        try {
            file.transferTo(temp);
            TenantRestoreResponse response = TenantRestoreResponse.from(lifecycle.importArchive(
                    temp, confirmSlug, password, code, admin.adminId(), admin.email(),
                    clientIp(httpRequest), httpRequest.getHeader("User-Agent")));
            return ResponseEntity.ok(response);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /** Destroys the restorable copy. The tombstone and audit trail remain. */
    @DeleteMapping("/archives/{exportId}")
    @PreAuthorize("hasAuthority('ORGANIZATION_PURGE')")
    public ResponseEntity<Void> deleteArchive(@PathVariable UUID exportId,
                                              @AuthenticationPrincipal AdminAuthenticatedUser admin,
                                              HttpServletRequest httpRequest) {
        lifecycle.deleteArchive(exportId, admin.adminId(),
                clientIp(httpRequest), httpRequest.getHeader("User-Agent"));
        return ResponseEntity.noContent().build();
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
