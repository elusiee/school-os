package com.empuci.school_mgt_system.modules.student.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.student.dto.request.*;
import com.empuci.school_mgt_system.modules.student.dto.response.StudentEnrollmentHistoryResponse;
import com.empuci.school_mgt_system.modules.student.dto.response.StudentProfileResponse;
import com.empuci.school_mgt_system.modules.student.service.StudentLifecycleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/students")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "student_records", displayName = "student records")
public class StudentLifecycleController {

    private final StudentLifecycleService service;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_VIEW')")
    public ResponseEntity<Page<StudentProfileResponse>> loadDirectory(
            @Valid StudentSearchCriteria criteria,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {

        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(page, size);
        return ResponseEntity.ok(service.getStudentDirectory(criteria, pageable));
    }

    @PostMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_CREATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "admissions", displayName = "admissions")
    public ResponseEntity<StudentProfileResponse> enrollStudent(@Valid @RequestBody StudentCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.admitStudent(request));
    }

    @GetMapping("/{studentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_VIEW') || @authorizationEvaluator.canAccessStudentData(#studentId)") // ◄--- SECURED PER-PARENT OWNERSHIP!
    public ResponseEntity<StudentProfileResponse> getProfile(@PathVariable UUID studentId) {
        return ResponseEntity.ok(service.getStudentById(studentId));
    }

    @PutMapping("/{studentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_UPDATE')")
    public ResponseEntity<StudentProfileResponse> updateProfile(
            @PathVariable UUID studentId,
            @Valid @RequestBody StudentUpdateRequest request) {
        return ResponseEntity.ok(service.updateProfile(studentId, request));
    }

    @PostMapping("/{studentId}/transfer")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_UPDATE')")
    public ResponseEntity<StudentProfileResponse> executeClassTransfer(
            @PathVariable UUID studentId,
            @Valid @RequestBody StudentTransferRequest request) {
        return ResponseEntity.ok(service.transferStudentClassArm(studentId, request));
    }

    @GetMapping("/{studentId}/enrollment-history")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_VIEW') || @authorizationEvaluator.canAccessStudentData(#studentId)")
    public ResponseEntity<List<StudentEnrollmentHistoryResponse>> readHistoryLogs(@PathVariable UUID studentId) {
        return ResponseEntity.ok(service.getHistoryLogs(studentId));
    }

    @GetMapping("/templates/download")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_EXPORT')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "student_bulk_import", displayName = "student bulk import")
    public ResponseEntity<byte[]> downloadEnrollmentTemplate() throws IOException {
        byte[] excelTemplateBytes = service.generateOnboardingTemplate();

        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=student-bulk-onboarding-template.xlsx")
                .contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excelTemplateBytes);
    }

    @PostMapping(value = "/upload/bulk", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'STUDENT_CREATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "student_bulk_import", displayName = "student bulk import")
    public ResponseEntity<String> uploadBulkStudents(
            @RequestParam UUID classSectionId,
            @RequestParam UUID termId,
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file) throws IOException {

        String processingReport = service.importBulkStudents(classSectionId, termId, file);
        return ResponseEntity.ok(processingReport);
    }


}
