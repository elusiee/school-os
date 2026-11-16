package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.security.AdminAuthenticatedUser;
import com.empuci.school_mgt_system.modules.legal.dto.LegalDtos.*;
import com.empuci.school_mgt_system.modules.legal.enums.RequestStatus;
import com.empuci.school_mgt_system.modules.legal.service.DataSubjectRequestService;
import com.empuci.school_mgt_system.modules.legal.service.LegalAcceptanceService;
import com.empuci.school_mgt_system.modules.legal.service.LegalDocumentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Platform legal desk: /api/v1/admin/legal/... (admin JWT; PLATFORM_LEGAL_* and PLATFORM_PRIVACY_MANAGE).
 * Drafting and publishing are separate permissions so a second person can approve what goes live.
 */
@RestController
@RequestMapping("/legal")
@RequiredArgsConstructor
public class PlatformLegalController {

    private final LegalDocumentService documentService;
    private final LegalAcceptanceService acceptanceService;
    private final DataSubjectRequestService requestService;

    // ------------------------------------------------------------------ documents

    @GetMapping("/documents")
    @PreAuthorize("hasAuthority('PLATFORM_LEGAL_VIEW')")
    public ResponseEntity<List<DocumentSummaryResponse>> documents() {
        return ResponseEntity.ok(documentService.listDocuments());
    }

    @GetMapping("/documents/{documentId}")
    @PreAuthorize("hasAuthority('PLATFORM_LEGAL_VIEW')")
    public ResponseEntity<DocumentDetailResponse> document(@PathVariable UUID documentId) {
        return ResponseEntity.ok(documentService.getDocument(documentId));
    }

    /** Add ANY legal document or formality: terms, policies, consent forms, school-specific agreements. */
    @PostMapping("/documents")
    @PreAuthorize("hasAuthority('PLATFORM_LEGAL_MANAGE')")
    public ResponseEntity<DocumentDetailResponse> createDocument(
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            @Valid @RequestBody CreateDocumentRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(documentService.createDocument(admin.adminId(), request));
    }

    @PostMapping("/documents/{documentId}/versions")
    @PreAuthorize("hasAuthority('PLATFORM_LEGAL_MANAGE')")
    public ResponseEntity<VersionResponse> createVersion(
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            @PathVariable UUID documentId,
            @Valid @RequestBody CreateVersionRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(documentService.createVersion(admin.adminId(), documentId, request));
    }

    @PutMapping("/versions/{versionId}")
    @PreAuthorize("hasAuthority('PLATFORM_LEGAL_MANAGE')")
    public ResponseEntity<VersionResponse> updateDraft(
            @PathVariable UUID versionId,
            @Valid @RequestBody UpdateVersionRequest request
    ) {
        return ResponseEntity.ok(documentService.updateDraft(versionId, request));
    }

    /** What the text will look like if published now, and the placeholders still missing. */
    @GetMapping("/versions/{versionId}/preview")
    @PreAuthorize("hasAuthority('PLATFORM_LEGAL_VIEW')")
    public ResponseEntity<PreviewResponse> preview(@PathVariable UUID versionId) {
        return ResponseEntity.ok(documentService.preview(versionId));
    }

    /** Makes the draft live and immutable. Refused while any {{placeholder}} is unset. */
    @PostMapping("/versions/{versionId}/publish")
    @PreAuthorize("hasAuthority('PLATFORM_LEGAL_PUBLISH')")
    public ResponseEntity<VersionResponse> publish(
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            @PathVariable UUID versionId,
            @Valid @RequestBody(required = false) PublishRequest request
    ) {
        return ResponseEntity.ok(documentService.publish(admin.adminId(), versionId, request));
    }

    // ------------------------------------------------------------------ settings (the {{placeholder}} values)

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('PLATFORM_LEGAL_VIEW')")
    public ResponseEntity<List<SettingResponse>> settings() {
        return ResponseEntity.ok(documentService.settings());
    }

    @PutMapping("/settings/{key}")
    @PreAuthorize("hasAuthority('PLATFORM_LEGAL_MANAGE')")
    public ResponseEntity<SettingResponse> updateSetting(
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            @PathVariable String key,
            @Valid @RequestBody UpdateSettingRequest request
    ) {
        return ResponseEntity.ok(documentService.updateSetting(admin.adminId(), key, request.value()));
    }

    // ------------------------------------------------------------------ acceptances

    @GetMapping("/acceptances")
    @PreAuthorize("hasAuthority('PLATFORM_LEGAL_VIEW')")
    public ResponseEntity<Page<AcceptanceResponse>> acceptances(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) String documentKey,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(acceptanceService.search(organizationId, documentKey,
                PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100))));
    }

    // ------------------------------------------------------------------ data-subject requests

    @GetMapping("/data-requests")
    @PreAuthorize("hasAuthority('PLATFORM_PRIVACY_MANAGE')")
    public ResponseEntity<Page<DataRequestResponse>> dataRequests(
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(required = false, defaultValue = "false") boolean overdue,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ResponseEntity.ok(requestService.list(status, overdue,
                PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100))));
    }

    @GetMapping("/data-requests/{requestId}")
    @PreAuthorize("hasAuthority('PLATFORM_PRIVACY_MANAGE')")
    public ResponseEntity<DataRequestResponse> dataRequest(@PathVariable UUID requestId) {
        return ResponseEntity.ok(requestService.get(requestId));
    }

    @PatchMapping("/data-requests/{requestId}")
    @PreAuthorize("hasAuthority('PLATFORM_PRIVACY_MANAGE')")
    public ResponseEntity<DataRequestResponse> updateDataRequest(
            @AuthenticationPrincipal AdminAuthenticatedUser admin,
            @PathVariable UUID requestId,
            @Valid @RequestBody UpdateRequestRequest request
    ) {
        return ResponseEntity.ok(requestService.update(admin.adminId(), requestId, request));
    }
}
