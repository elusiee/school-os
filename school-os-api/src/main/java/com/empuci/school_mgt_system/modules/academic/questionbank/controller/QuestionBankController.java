package com.empuci.school_mgt_system.modules.academic.questionbank.controller;

import com.empuci.school_mgt_system.modules.academic.questionbank.dto.*;
import com.empuci.school_mgt_system.modules.academic.questionbank.enums.QuestionType;
import com.empuci.school_mgt_system.modules.academic.questionbank.service.QuestionBankService;
import com.empuci.school_mgt_system.modules.media.controller.AssetHttp;
import com.empuci.school_mgt_system.modules.media.dto.response.AssetResponse;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/question-bank")
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.QUESTION_BANK, displayName = "question bank")
public class QuestionBankController {

    private final QuestionBankService questionBankService;

    @GetMapping("/questions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_VIEW')")
    public Page<QuestionResponse> search(
            @RequestParam(required = false) UUID subjectId,
            @RequestParam(required = false) UUID classId,
            @RequestParam(required = false) QuestionType type,
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) UUID topicId,
            @RequestParam(required = false) UUID academicSessionId,
            @RequestParam(required = false) UUID termId,
            @RequestParam(required = false) UUID curriculumRevisionId,
            @RequestParam(required = false) UUID curriculumWeekId,
            @RequestParam(required = false) UUID curriculumItemId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return questionBankService.search(subjectId, classId, type, difficulty, topicId,
                academicSessionId, termId,
                curriculumRevisionId, curriculumWeekId, curriculumItemId, q, pageRequest(page, size));
    }

    @PostMapping("/questions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_CREATE')")
    public ResponseEntity<QuestionResponse> create(@Valid @RequestBody QuestionUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(questionBankService.create(request));
    }

    @GetMapping("/questions/{questionId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_VIEW')")
    public QuestionResponse get(@PathVariable UUID questionId) {
        return questionBankService.get(questionId);
    }

    @GetMapping("/questions/{questionId}/versions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_VIEW')")
    public List<QuestionResponse> versions(@PathVariable UUID questionId) {
        return questionBankService.versions(questionId);
    }

    @PostMapping("/questions/{questionId}/versions")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_UPDATE')")
    public ResponseEntity<QuestionResponse> createVersion(
            @PathVariable UUID questionId, @Valid @RequestBody QuestionUpsertRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(questionBankService.createVersion(questionId, request));
    }

    @PostMapping("/questions/{questionId}/versions/{versionId}/submit")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_SHARE')")
    public QuestionResponse submit(@PathVariable UUID questionId, @PathVariable UUID versionId) {
        return questionBankService.submit(questionId, versionId);
    }

    @GetMapping("/review-queue")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_REVIEW')")
    public Page<QuestionResponse> reviewQueue(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return questionBankService.reviewQueue(pageRequest(page, size));
    }

    @PostMapping("/questions/{questionId}/versions/{versionId}/approve")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_APPROVE')")
    public QuestionResponse approve(@PathVariable UUID questionId, @PathVariable UUID versionId) {
        return questionBankService.approve(questionId, versionId);
    }

    @PostMapping("/questions/{questionId}/versions/{versionId}/reject")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_REJECT')")
    public QuestionResponse reject(
            @PathVariable UUID questionId,
            @PathVariable UUID versionId,
            @Valid @RequestBody QuestionReviewRequest request) {
        return questionBankService.reject(questionId, versionId, request);
    }

    @PostMapping("/questions/{questionId}/archive")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_ARCHIVE')")
    public QuestionResponse archive(@PathVariable UUID questionId) {
        return questionBankService.archive(questionId);
    }

    @PostMapping("/questions/{questionId}/restore")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_RESTORE')")
    public QuestionResponse restore(@PathVariable UUID questionId) {
        return questionBankService.restore(questionId);
    }

    @PostMapping("/questions/{questionId}/reassign")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_REASSIGN')")
    public QuestionResponse reassign(
            @PathVariable UUID questionId,
            @Valid @RequestBody QuestionReassignRequest request) {
        return questionBankService.reassign(questionId, request);
    }

    @GetMapping("/topics")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_VIEW')")
    public List<QuestionTopicResponse> topics(@RequestParam(required = false) UUID subjectId) {
        return questionBankService.topics(subjectId);
    }

    @PostMapping("/topics")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'QUESTION_BANK_TOPIC_MANAGE')")
    public ResponseEntity<QuestionTopicResponse> createTopic(@Valid @RequestBody QuestionTopicRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(questionBankService.createTopic(request));
    }

    @PostMapping("/topics/{topicId}/archive")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'QUESTION_BANK_TOPIC_MANAGE')")
    public QuestionTopicResponse archiveTopic(@PathVariable UUID topicId) {
        return questionBankService.archiveTopic(topicId);
    }

    @GetMapping("/difficulties")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_VIEW')")
    public List<QuestionDifficultyResponse> difficulties() {
        return questionBankService.difficulties();
    }

    @PostMapping("/difficulties")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'QUESTION_BANK_DIFFICULTY_MANAGE')")
    public ResponseEntity<QuestionDifficultyResponse> createDifficulty(
            @Valid @RequestBody QuestionDifficultyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(questionBankService.createDifficulty(request));
    }

    @PostMapping("/difficulties/{difficultyId}/archive")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'QUESTION_BANK_DIFFICULTY_MANAGE')")
    public QuestionDifficultyResponse archiveDifficulty(@PathVariable UUID difficultyId) {
        return questionBankService.archiveDifficulty(difficultyId);
    }

    @PostMapping(path = "/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_CREATE')")
    public ResponseEntity<AssetResponse> uploadMedia(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String name) {
        return ResponseEntity.status(HttpStatus.CREATED).body(questionBankService.uploadMedia(file, name));
    }

    @PostMapping(path = "/imports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_IMPORT')")
    public ResponseEntity<QuestionImportPreviewResponse> previewImport(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(questionBankService.previewImport(file));
    }

    @GetMapping("/imports/templates/csv")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_IMPORT')")
    public ResponseEntity<byte[]> csvImportTemplate() {
        return importTemplate("question-bank-import-template.csv", MediaType.parseMediaType("text/csv"));
    }

    @GetMapping("/imports/templates/xlsx")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_IMPORT')")
    public ResponseEntity<byte[]> excelImportTemplate() {
        return importTemplate("question-bank-import-template.xlsx",
                MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    }

    @GetMapping("/imports/{batchId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_IMPORT')")
    public QuestionImportPreviewResponse getImportPreview(@PathVariable UUID batchId) {
        return questionBankService.getImportPreview(batchId);
    }

    @PostMapping("/imports/{batchId}/confirm")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_IMPORT')")
    public QuestionImportConfirmResponse confirmImport(
            @PathVariable UUID batchId,
            @Valid @RequestBody QuestionImportConfirmRequest request) {
        return questionBankService.confirmImport(batchId, request);
    }

    @GetMapping("/media/{assetId}/content")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'QUESTION_BANK_VIEW')")
    public ResponseEntity<byte[]> mediaContent(
            @PathVariable UUID assetId,
            @RequestParam(defaultValue = "true") boolean inline,
            @RequestHeader(value = "If-None-Match", required = false) String ifNoneMatch) {
        return AssetHttp.content(questionBankService.mediaContent(assetId), inline, ifNoneMatch);
    }

    private static PageRequest pageRequest(int page, int size) {
        if (page < 0 || size < 1) throw new IllegalArgumentException("page must be non-negative and size positive");
        return PageRequest.of(page, Math.min(size, 100));
    }

    private ResponseEntity<byte[]> importTemplate(String filename, MediaType mediaType) {
        byte[] content = filename.endsWith(".csv")
                ? questionBankService.csvImportTemplate()
                : questionBankService.excelImportTemplate();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .body(content);
    }
}
