package com.empuci.school_mgt_system.modules.assignment.controller;

import com.empuci.school_mgt_system.modules.assignment.dto.response.ParentAssignmentResponse;
import com.empuci.school_mgt_system.modules.assignment.service.ParentAssignmentService;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/parents")
@RequiredArgsConstructor
public class ParentAssignmentController {

    private final ParentAssignmentService service;
    private final AssetService assetService;

    /** childStudentProfileId is always validated against the guardian link in the service. */
    @GetMapping("/me/assignments")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public List<ParentAssignmentResponse> list(@RequestParam UUID childStudentProfileId) {
        return service.listForChild(childStudentProfileId);
    }

    @GetMapping("/me/assignments/{assignmentId}")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ParentAssignmentResponse get(@RequestParam UUID childStudentProfileId,
                                        @PathVariable UUID assignmentId) {
        return service.getForChild(childStudentProfileId, assignmentId);
    }

    @GetMapping("/me/assignments/{assignmentId}/attachments/{assetId}/content")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    public ResponseEntity<byte[]> attachment(@RequestParam UUID childStudentProfileId,
                                             @PathVariable UUID assignmentId,
                                             @PathVariable UUID assetId) {
        var assignment = service.assignmentForAttachment(childStudentProfileId, assignmentId);
        Asset asset = service.visibleAttachment(assignment, assetId);
        AssetService.AssetContent content = assetService.contentOf(asset);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(content.contentType() == null
                ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(content.contentType()));
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(content.fileName(), StandardCharsets.UTF_8).build());
        return ResponseEntity.ok().headers(headers).body(content.bytes());
    }
}
