package com.empuci.school_mgt_system.modules.academic.assessment.controller;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentPaperRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentPaperResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentPaperSnapshotResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentPaperValidationResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentPaperPdfService;
import com.empuci.school_mgt_system.modules.academic.assessment.service.AssessmentPaperService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/assessments/{assessmentId}/versions/{versionId}/paper")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.CBT_ASSESSMENTS, displayName = "CBT and assessment devices")
public class AssessmentPaperController {

    private final AssessmentPaperService paperService;
    private final AssessmentPaperPdfService pdfService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW') && "
            + "@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_VIEW')")
    public AssessmentPaperResponse get(
            @PathVariable UUID assessmentId, @PathVariable UUID versionId) {
        return paperService.get(assessmentId, versionId);
    }

    @PutMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_UPDATE') && "
            + "@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_VIEW')")
    public AssessmentPaperResponse save(
            @PathVariable UUID assessmentId,
            @PathVariable UUID versionId,
            @Valid @RequestBody AssessmentPaperRequest request) {
        return paperService.save(assessmentId, versionId, request);
    }

    @PostMapping("/validate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_UPDATE') && "
            + "@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_VIEW')")
    public AssessmentPaperValidationResponse validate(
            @PathVariable UUID assessmentId,
            @PathVariable UUID versionId,
            @Valid @RequestBody AssessmentPaperRequest request) {
        return paperService.validate(assessmentId, versionId, request);
    }

    @PostMapping("/preview")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW') && "
            + "@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_VIEW')")
    public AssessmentPaperResponse preview(
            @PathVariable UUID assessmentId,
            @PathVariable UUID versionId,
            @Valid @RequestBody AssessmentPaperRequest request) {
        return paperService.preview(assessmentId, versionId, request);
    }

    @GetMapping("/snapshot")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public AssessmentPaperSnapshotResponse snapshot(
            @PathVariable UUID assessmentId, @PathVariable UUID versionId) {
        paperService.renderPaper(assessmentId, versionId, null, false);
        return paperService.snapshotSummary(versionId);
    }

    @GetMapping(value = "/question-paper.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW')")
    public ResponseEntity<byte[]> questionPaper(
            @PathVariable UUID assessmentId,
            @PathVariable UUID versionId,
            @RequestParam(required = false) UUID candidateId) {
        byte[] content = pdfService.questionPaper(
                paperService.renderPaper(assessmentId, versionId, candidateId, false));
        return pdf(content, "assessment-paper-v" + versionId + ".pdf");
    }

    @GetMapping(value = "/marking-scheme.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'ASSESSMENT_VIEW') && "
            + "@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_ANSWER_KEY_VIEW')")
    public ResponseEntity<byte[]> markingScheme(
            @PathVariable UUID assessmentId,
            @PathVariable UUID versionId,
            @RequestParam(required = false) UUID candidateId) {
        byte[] content = pdfService.markingScheme(
                paperService.renderPaper(assessmentId, versionId, candidateId, true));
        return pdf(content, "assessment-marking-scheme-v" + versionId + ".pdf");
    }

    private ResponseEntity<byte[]> pdf(byte[] content, String fileName) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment().filename(fileName).build());
        headers.setCacheControl(CacheControl.noStore().cachePrivate());
        return ResponseEntity.ok().headers(headers).body(content);
    }
}
