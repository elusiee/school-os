package com.empuci.school_mgt_system.modules.forms.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.forms.dto.request.SubmissionRequest;
import com.empuci.school_mgt_system.modules.forms.dto.response.SubmissionResponse;
import com.empuci.school_mgt_system.modules.forms.service.FormSubmissionService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/forms/{formId}/submissions")
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "forms", displayName = "forms")
public class FormSubmissionController {

    private final FormSubmissionService submissionService;

    public FormSubmissionController(FormSubmissionService submissionService) {
        this.submissionService = submissionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_SUBMIT')")
    public SubmissionResponse submit(@PathVariable UUID formId, @Valid @RequestBody SubmissionRequest request) {
        return submissionService.submit(formId, request);
    }

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_SUBMISSION_VIEW')")
    public Page<SubmissionResponse> list(@PathVariable UUID formId,
                                         @RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        return submissionService.list(formId, page, size);
    }

    @GetMapping("/export")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_SUBMISSION_EXPORT')")
    public ResponseEntity<byte[]> export(@PathVariable UUID formId) throws IOException {
        FormSubmissionService.ExportFile file = submissionService.export(formId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + file.fileName())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(file.content());
    }

    @GetMapping("/{submissionId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'FORM_SUBMISSION_VIEW')")
    public SubmissionResponse get(@PathVariable UUID formId, @PathVariable UUID submissionId) {
        return submissionService.get(formId, submissionId);
    }
}
