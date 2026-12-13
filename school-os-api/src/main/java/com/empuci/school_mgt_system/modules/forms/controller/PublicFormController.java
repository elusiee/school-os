package com.empuci.school_mgt_system.modules.forms.controller;

import com.empuci.school_mgt_system.modules.forms.dto.request.SubmissionRequest;
import com.empuci.school_mgt_system.modules.forms.dto.response.PublicFormResponse;
import com.empuci.school_mgt_system.modules.forms.service.PublicFormService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/public/forms")
@RequiredArgsConstructor
public class PublicFormController {

    private final PublicFormService publicFormService;

    @GetMapping("/{formId}")
    public ResponseEntity<PublicFormResponse> getForm(
            @PathVariable("schoolSlug") String schoolSlug,
            @PathVariable UUID formId,
            @RequestParam(required = false) UUID branchId) {
        PublicFormResponse response = publicFormService.getForm(schoolSlug, branchId, formId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Robots-Tag", "noindex, nofollow")
                .body(response);
    }

    @PostMapping("/{formId}/submissions")
    public ResponseEntity<Void> submit(
            @PathVariable("schoolSlug") String schoolSlug,
            @PathVariable UUID formId,
            @RequestParam(required = false) UUID branchId,
            @Valid @RequestBody SubmissionRequest request) {
        publicFormService.submit(schoolSlug, branchId, formId, request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}
