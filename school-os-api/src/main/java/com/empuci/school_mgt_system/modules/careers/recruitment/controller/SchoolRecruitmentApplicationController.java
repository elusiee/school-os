package com.empuci.school_mgt_system.modules.careers.recruitment.controller;

import com.empuci.school_mgt_system.modules.careers.application.dto.CareerApplicationPageResponse;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationDocument;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplicationStatus;
import com.empuci.school_mgt_system.modules.careers.recruitment.dto.*;
import com.empuci.school_mgt_system.modules.careers.recruitment.service.SchoolRecruitmentApplicationService;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/careers/recruitment/applications")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.RECRUITMENT, displayName = "recruitment and careers")
public class SchoolRecruitmentApplicationController {

    private final SchoolRecruitmentApplicationService service;
    private final AssetStorage assetStorage;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_APPLICATION_VIEW')")
    public ResponseEntity<CareerApplicationPageResponse<SchoolApplicationSummaryResponse>> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) CareerApplicationStatus status,
            @RequestParam(required = false) UUID vacancyId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.list(q, status, vacancyId, page, size));
    }

    @GetMapping("/{applicationId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_APPLICATION_VIEW')")
    public ResponseEntity<SchoolApplicationDetailResponse> get(@PathVariable UUID applicationId) {
        return ResponseEntity.ok(service.get(applicationId));
    }

    @PostMapping("/{applicationId}/status")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_APPLICATION_MANAGE')")
    public ResponseEntity<SchoolApplicationDetailResponse> updateStatus(@PathVariable UUID applicationId,
                                                                        @Valid @RequestBody SchoolApplicationStatusUpdateRequest request) {
        return ResponseEntity.ok(service.updateStatus(applicationId, request));
    }

    @GetMapping("/{applicationId}/notes")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_APPLICATION_VIEW')")
    public ResponseEntity<List<SchoolApplicationNoteResponse>> notes(@PathVariable UUID applicationId) {
        return ResponseEntity.ok(service.listNotes(applicationId));
    }

    @PostMapping("/{applicationId}/notes")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_APPLICATION_MANAGE')")
    public ResponseEntity<SchoolApplicationNoteResponse> addNote(@PathVariable UUID applicationId,
                                                                 @Valid @RequestBody SchoolApplicationNoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addNote(applicationId, request));
    }

    @GetMapping("/{applicationId}/reviews")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_APPLICATION_VIEW')")
    public ResponseEntity<List<SchoolApplicationReviewResponse>> reviews(@PathVariable UUID applicationId) {
        return ResponseEntity.ok(service.listReviews(applicationId));
    }

    @PostMapping("/{applicationId}/reviews")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_APPLICATION_MANAGE')")
    public ResponseEntity<SchoolApplicationReviewResponse> addReview(@PathVariable UUID applicationId,
                                                                     @Valid @RequestBody SchoolApplicationReviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addReview(applicationId, request));
    }

    @GetMapping("/{applicationId}/documents/{documentId}/download")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_APPLICATION_VIEW')")
    public ResponseEntity<byte[]> downloadDocument(@PathVariable UUID applicationId, @PathVariable UUID documentId) {
        CareerApplicationDocument doc = service.getDocumentForDownload(applicationId, documentId);
        byte[] bytes = assetStorage.read(doc.getStorageKey());
        ContentDisposition disposition = ContentDisposition.attachment().filename(doc.getOriginalFileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(doc.getContentType()))
                .contentLength(bytes.length)
                .body(bytes);
    }
}
