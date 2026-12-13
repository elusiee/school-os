package com.empuci.school_mgt_system.modules.academic.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.academic.dto.request.*;
import com.empuci.school_mgt_system.modules.academic.dto.response.ClassesResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.ClassSectionResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.ClassSectionSubjectResponse;
import com.empuci.school_mgt_system.modules.academic.dto.response.SubjectResponse;
import com.empuci.school_mgt_system.modules.academic.service.ClassroomStructureService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/academics")
@RequiredArgsConstructor
public class ClassroomStructureController {

    private final ClassroomStructureService service;
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CLASS_VIEW')")
    @GetMapping("/classes")
    public ResponseEntity<List<ClassesResponse>> listClasses(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(service.listClasses(includeArchived));
    }

    @PostMapping("/classes")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CLASS_CREATE')")
    public ResponseEntity<ClassesResponse> createClass(@Valid @RequestBody ClassesCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createClass(request));
    }

    @PatchMapping("/classes/{classId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CLASS_UPDATE')")
    public ResponseEntity<ClassesResponse> patchClass(@PathVariable UUID classId, @Valid @RequestBody ClassesPatchRequest request) {
        return ResponseEntity.ok(service.patchClass(classId, request));
    }

    @DeleteMapping("/classes/{classId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CLASS_DELETE')")
    public ResponseEntity<Void> deleteClass(@PathVariable UUID classId) {
        service.archiveClass(classId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/subjects")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SUBJECT_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "subjects", displayName = "subjects")
    public ResponseEntity<List<SubjectResponse>> listSubjects(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(service.listSubjects(includeArchived));
    }

    @PostMapping("/subjects")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SUBJECT_CREATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "subjects", displayName = "subjects")
    public ResponseEntity<SubjectResponse> createSubject(@Valid @RequestBody SubjectCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createSubject(request));
    }

    @PatchMapping("/subjects/{subjectId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SUBJECT_UPDATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "subjects", displayName = "subjects")
    public ResponseEntity<SubjectResponse> patchSubject(@PathVariable UUID subjectId, @Valid @RequestBody SubjectPatchRequest request) {
        return ResponseEntity.ok(service.patchSubject(subjectId, request));
    }

    @DeleteMapping("/subjects/{subjectId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SUBJECT_DELETE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "subjects", displayName = "subjects")
    public ResponseEntity<Void> deleteSubject(@PathVariable UUID subjectId) {
        service.archiveSubject(subjectId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/class-sections")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CLASS_SECTION_VIEW')")
    public ResponseEntity<List<ClassSectionResponse>> listSections(@RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(service.listSections(includeArchived));
    }

    @PostMapping("/class-sections")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CLASS_SECTION_CREATE')")
    public ResponseEntity<ClassSectionResponse> createSection(@Valid @RequestBody ClassSectionCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createSection(request));
    }

    @PatchMapping("/class-sections/{sectionId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CLASS_SECTION_UPDATE')")
    public ResponseEntity<ClassSectionResponse> patchSection(@PathVariable UUID sectionId, @Valid @RequestBody ClassSectionPatchRequest request) {
        return ResponseEntity.ok(service.patchSection(sectionId, request));
    }

    @DeleteMapping("/class-sections/{sectionId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CLASS_SECTION_DELETE')")
    public ResponseEntity<Void> deleteSection(@PathVariable UUID sectionId) {
        service.archiveSection(sectionId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/classes/{classId}/reactivate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CLASS_UPDATE')")
    public ResponseEntity<ClassesResponse> reactivateClass(@PathVariable UUID classId) {
        return ResponseEntity.ok(service.reactivateClass(classId));
    }

    @PostMapping("/subjects/{subjectId}/reactivate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SUBJECT_UPDATE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "subjects", displayName = "subjects")
    public ResponseEntity<SubjectResponse> reactivateSubject(@PathVariable UUID subjectId) {
        return ResponseEntity.ok(service.reactivateSubject(subjectId));
    }

    @PostMapping("/class-sections/{sectionId}/reactivate")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CLASS_SECTION_UPDATE')")
    public ResponseEntity<ClassSectionResponse> reactivateSection(@PathVariable UUID sectionId) {
        return ResponseEntity.ok(service.reactivateSection(sectionId));
    }

    @GetMapping("/class-sections/{sectionId}/subjects")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CURRICULUM_VIEW')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "teaching_assignments", displayName = "teaching assignments")
    public ResponseEntity<List<ClassSectionSubjectResponse>> listAssignedSubjects(@PathVariable UUID sectionId) {
        return ResponseEntity.ok(service.listAssignedSubjects(sectionId));
    }

    @PostMapping("/class-sections/{sectionId}/subjects")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CURRICULUM_MANAGE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "teaching_assignments", displayName = "teaching assignments")
    public ResponseEntity<ClassSectionSubjectResponse> assignSubjectTeacher(
            @PathVariable UUID sectionId,
            @Valid @RequestBody ClassSectionSubjectMapRequest request) {
        return ResponseEntity.ok(service.assignSubjectTeacher(sectionId, request));
    }

    @DeleteMapping("/class-sections/{sectionId}/subjects/{subjectId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CURRICULUM_MANAGE')")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "teaching_assignments", displayName = "teaching assignments")
    public ResponseEntity<Void> unassignSubjectTeacher(@PathVariable UUID sectionId, @PathVariable UUID subjectId) {
        service.unassignSubjectTeacher(sectionId, subjectId);
        return ResponseEntity.noContent().build();
    }
}
