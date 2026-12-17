package com.empuci.school_mgt_system.modules.grading.controller;

import com.empuci.school_mgt_system.modules.grading.dto.request.BranchReportCardSignatoryRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.ReportCardSignatureUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.ReportCardStampUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardResponse;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardSignatorySettingsResponse;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardStampResponse;
import com.empuci.school_mgt_system.modules.grading.service.ReportCardService;
import com.empuci.school_mgt_system.modules.grading.service.ReportCardSignatoryService;
import com.empuci.school_mgt_system.modules.media.dto.response.AssetResponse;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/report-card/signatories")
@RequiredArgsConstructor
@RequiresEntitlement(code = "report_card_generation", displayName = "report card generation")
public class ReportCardSignatoryController {
    private final ReportCardSignatoryService signatories;
    private final ReportCardService reportCards;
    private final AssetService assets;

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ReportCardSignatorySettingsResponse> mySettings() {
        return ResponseEntity.ok(signatories.getMySettings());
    }

    @PutMapping("/me/teacher-signature")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ReportCardSignatorySettingsResponse> updateTeacherSignature(
            @Valid @RequestBody ReportCardSignatureUpdateRequest request) {
        return ResponseEntity.ok(signatories.updateTeacherSignature(request));
    }

    @PostMapping(value = "/me/teacher-signature/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AssetResponse> uploadTeacherSignature(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(signatories.uploadTeacherSignature(file));
    }

    @GetMapping("/branch/{branchId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_VIEW') || isAuthenticated()")
    public ResponseEntity<ReportCardSignatorySettingsResponse> branchSettings(@PathVariable UUID branchId) {
        return ResponseEntity.ok(signatories.getBranchSettings(branchId));
    }

    @PutMapping("/branch/{branchId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<ReportCardSignatorySettingsResponse> assignHeadTeacher(
            @PathVariable UUID branchId,
            @Valid @RequestBody BranchReportCardSignatoryRequest request) {
        return ResponseEntity.ok(signatories.assignHeadTeacher(branchId, request));
    }

    @PutMapping("/branch/{branchId}/signature")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ReportCardSignatorySettingsResponse> updateHeadTeacherSignature(
            @PathVariable UUID branchId,
            @Valid @RequestBody ReportCardSignatureUpdateRequest request) {
        return ResponseEntity.ok(signatories.updateHeadTeacherSignature(branchId, request));
    }

    @PostMapping(value = "/branch/{branchId}/signature/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<AssetResponse> uploadHeadTeacherSignature(
            @PathVariable UUID branchId, @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(signatories.uploadHeadTeacherSignature(branchId, file));
    }

    @PostMapping("/branch/{branchId}/lock")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<ReportCardSignatorySettingsResponse> lock(@PathVariable UUID branchId) {
        return ResponseEntity.ok(signatories.setLocked(branchId, true));
    }

    @PostMapping("/branch/{branchId}/unlock")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<ReportCardSignatorySettingsResponse> unlock(@PathVariable UUID branchId) {
        return ResponseEntity.ok(signatories.setLocked(branchId, false));
    }

    @PutMapping("/stamp")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<ReportCardStampResponse> updateStamp(@Valid @RequestBody ReportCardStampUpdateRequest request) {
        return ResponseEntity.ok(new ReportCardStampResponse(signatories.updateSchoolStamp(request.assetId())));
    }

    @PostMapping(value = "/stamp/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<AssetResponse> uploadStamp(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(signatories.uploadSchoolStamp(file));
    }

    @GetMapping("/students/{studentId}/terms/{termId}/assets/{assetId}")
    @PreAuthorize("@authorizationEvaluator.hasResourcePermission(authentication, 'RESULT_VIEW', T(com.empuci.school_mgt_system.modules.identity.entity.ResourceType).STUDENT, #studentId) || @authorizationEvaluator.canAccessStudentData(#studentId)")
    public ResponseEntity<byte[]> signatoryAsset(
            @PathVariable UUID studentId, @PathVariable UUID termId, @PathVariable UUID assetId) {
        ReportCardResponse card = reportCards.loadReportCard(studentId, termId);
        if (!signatories.isReportCardAssetAvailable(studentId, termId, assetId, TenantContext.getOrganizationId())) {
            throw new AccessDeniedException("This image is not part of the requested report card.");
        }
        var content = assets.contentOf(signatories.requireSnapshotAsset(assetId, TenantContext.getOrganizationId()));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"report-card-image\"")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=300, must-revalidate")
                .eTag("\"" + content.sha256() + "\"")
                .body(content.bytes());
    }

}
