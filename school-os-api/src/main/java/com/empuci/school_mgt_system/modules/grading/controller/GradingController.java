package com.empuci.school_mgt_system.modules.grading.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.grading.dto.*;
import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentConfigCreateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.AssessmentSearchCriteria;
import com.empuci.school_mgt_system.modules.grading.dto.request.ResultOverrideRequest;
import com.empuci.school_mgt_system.modules.grading.dto.request.ScoreOverrideRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.AssessmentConfigResponse;
import com.empuci.school_mgt_system.modules.grading.dto.response.StudentScoreResponse;
import com.empuci.school_mgt_system.modules.grading.service.GradingService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/grading")
@RequiredArgsConstructor
public class GradingController {

    private final GradingService gradingService;
    private final SecurityContextHelper securityHelper;

    /**
     * GET /assessments
     * Merged Dynamic Search Entry point. Exposes flexible multi-filtering schemas
     * across branches, class levels, instructional subjects, sessions, terms, and lock states.
     */
    @GetMapping("/assessments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "assessments", displayName = "assessments")
    public ResponseEntity<Page<AssessmentConfigResponse>> getAssessments(
            AssessmentSearchCriteria criteria, // Spring automatically binds matching query params directly into this DTO record
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(page, size);
        Page<AssessmentConfigResponse> assessments = gradingService.searchAssessmentConfigurations(criteria, pageable);
        return ResponseEntity.ok(assessments);
    }

    @PostMapping("/assessments")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_CONFIG_MANAGE')")
    public ResponseEntity<List<AssessmentConfigResponse>> configureWeights(
            @Valid @RequestBody AssessmentConfigCreateRequest request,
            @RequestHeader(name = "X-Active-Branch", required = false) UUID activeBranchId
    ) {
        ConfigureWeightsResult result = gradingService.configureWeights(activeBranchId, request);
        HttpStatus status = result.created() > 0 ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status)
                .header("X-Configs-Created", String.valueOf(result.created()))
                .header("X-Configs-Updated", String.valueOf(result.updated()))
                .header("X-Configs-Unchanged", String.valueOf(result.unchanged()))
                .body(result.configs());
    }

    @GetMapping("/templates/download")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_UPLOAD')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "score_entry", displayName = "score entry")
    public ResponseEntity<byte[]> downloadTemplate(
            @RequestHeader(name = "X-Active-Branch", required = false) UUID activeBranchId,
            @RequestParam UUID classSectionId,
            @RequestParam UUID assessmentConfigId
    ) throws IOException {
        byte[] excelBytes = gradingService.generateExcelTemplate(activeBranchId, classSectionId, assessmentConfigId);
        String filename = gradingService.templateFilename(classSectionId, assessmentConfigId);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment(filename))
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(excelBytes);
    }

    @PostMapping("/scores/upload")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_UPLOAD')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "score_entry", displayName = "score entry")
    public ResponseEntity<String> uploadExcelScores(
            @RequestHeader(name = "X-Active-Branch", required = false) UUID activeBranchId,
            @RequestParam UUID classSectionId,
            @RequestParam UUID assessmentConfigId,
            @RequestPart("file") MultipartFile file) throws IOException {
        // <-- Real User ID extracted from JWT string
        UUID currentStaffUserId = securityHelper.getAuthenticatedUserId();

        // 2. Pass the real user ID down to the service for the audit log
        String response = gradingService.uploadBulkScores(activeBranchId, classSectionId, assessmentConfigId, file, currentStaffUserId);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/scores/override")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_UPDATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "score_entry", displayName = "score entry")
    public ResponseEntity<StudentScoreResponse> executeScoreOverride(
            @RequestParam UUID studentProfileId,
            @RequestParam UUID assessmentConfigId,
            @Valid @RequestBody ScoreOverrideRequest request,
            @RequestHeader(name = "X-Active-Branch", required = false) UUID activeBranchId
    ) {
        // Resolve admin user ID signature cleanly from security context helper
        UUID adminUserId = securityHelper.getAuthenticatedUserId();

        StudentScoreResponse alteredScore = gradingService.overrideStudentScore(
                activeBranchId, studentProfileId, assessmentConfigId, request, adminUserId);

        return ResponseEntity.ok(alteredScore);
    }

    @GetMapping("/templates/subject/download")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_UPLOAD')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "score_entry", displayName = "score entry")
    public ResponseEntity<byte[]> downloadSubjectTemplate(
            @RequestHeader(name = "X-Active-Branch", required = false) UUID activeBranchId,
            @RequestParam UUID classSectionId,
            @RequestParam UUID subjectId,
            @RequestParam UUID termId
    ) throws IOException {
        byte[] excelBytes = gradingService.generateSubjectExcelTemplate(activeBranchId, classSectionId, subjectId, termId);
        String filename = gradingService.subjectTemplateFilename(classSectionId, subjectId, termId);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment(filename))
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(excelBytes);
    }

    @PostMapping("/scores/subject/upload")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCORE_UPLOAD')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "score_entry", displayName = "score entry")
    public ResponseEntity<String> uploadSubjectExcelScores(
            @RequestHeader(name = "X-Active-Branch", required = false) UUID activeBranchId,
            @RequestParam UUID classSectionId,
            @RequestParam UUID subjectId,
            @RequestParam UUID termId,
            @RequestPart("file") MultipartFile file) throws IOException {
        UUID currentStaffUserId = securityHelper.getAuthenticatedUserId();

        String response = gradingService.uploadSubjectBulkScores(
                activeBranchId, classSectionId, subjectId, termId, file, currentStaffUserId);
        return ResponseEntity.ok(response);
    }

    private static String attachment(String filename) {
        return "attachment; filename*=UTF-8''" + URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
    }

}
