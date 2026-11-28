package com.empuci.school_mgt_system.modules.assignment.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.assignment.dto.request.CreateAssignmentRequest;
import com.empuci.school_mgt_system.modules.assignment.dto.request.UpdateAssignmentRequest;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentDetailResponse;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentOverviewResponse;
import com.empuci.school_mgt_system.modules.assignment.dto.response.AssignmentSummaryResponse;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentAudience;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentStatus;
import com.empuci.school_mgt_system.modules.assignment.enums.AssignmentType;
import com.empuci.school_mgt_system.modules.assignment.service.AssignmentService;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@RestController
@RequestMapping("/assignments")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "assignments_tracking", displayName = "assignments tracking")
public class AssignmentController {

    private final AssignmentService service;
    private final AssetService assetService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_VIEW')")
    public Page<AssignmentSummaryResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) AssignmentStatus status,
            @RequestParam(required = false) AssignmentType type,
            @RequestParam(required = false) AssignmentAudience audience,
            @RequestParam(required = false) UUID academicSessionId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return service.list(page, size, status, type, audience, academicSessionId, search, includeArchived);
    }

    @GetMapping("/reports/overview")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_VIEW_REPORTS')")
    public AssignmentOverviewResponse overview() {
        return service.overview();
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_CREATE')")
    public ResponseEntity<AssignmentDetailResponse> create(@Valid @RequestBody CreateAssignmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_VIEW')")
    public AssignmentDetailResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_UPDATE')")
    public AssignmentDetailResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateAssignmentRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_PUBLISH')")
    public AssignmentDetailResponse publish(@PathVariable UUID id) {
        return service.publish(id);
    }

    @PostMapping("/{id}/archive")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_ARCHIVE')")
    public ResponseEntity<Void> archive(@PathVariable UUID id) {
        service.archive(id);
        return ResponseEntity.noContent().build();
    }

    /** Authorized download of an assignment attachment. Downloads only; never inline. */
    @GetMapping("/{id}/attachments/{assetId}/content")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSIGNMENT_VIEW')")
    public ResponseEntity<byte[]> attachment(@PathVariable UUID id, @PathVariable UUID assetId) {
        var assignment = service.getAssignmentForAttachment(id);
        Asset asset = service.visibleAttachment(assignment, assetId);
        AssetService.AssetContent content = assetService.contentOf(asset);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(content.contentType() == null
                ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(content.contentType()));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(content.fileName(), StandardCharsets.UTF_8).build());
        if (content.sha256() != null) headers.setETag("\"" + content.sha256() + "\"");
        return ResponseEntity.ok().headers(headers).body(content.bytes());
    }
}
