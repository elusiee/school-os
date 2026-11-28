package com.empuci.school_mgt_system.modules.student.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.student.dto.response.LinkedChildResponse;
import com.empuci.school_mgt_system.modules.student.dto.response.ParentChildSummaryResponse;
import com.empuci.school_mgt_system.modules.student.dto.response.ParentStudentLinkResponse;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.student.dto.request.ParentStudentMapRequest;
import com.empuci.school_mgt_system.modules.student.dto.response.ChildSummaryResponse;
import com.empuci.school_mgt_system.modules.student.entity.ParentStudentMapping;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentEnrollmentHistoryRepository;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.student.service.StudentLifecycleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@RestController
@RequestMapping("/parents")
@RequiredArgsConstructor
@com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "guardian_records", displayName = "guardian records")
public class ParentLifecycleController {

    private final StudentLifecycleService service;

    @PostMapping("/map-student")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PARENT_CREATE')")
    public ResponseEntity<ParentStudentLinkResponse> linkParentMatrix(@Valid @RequestBody ParentStudentMapRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.connectParentMatrix(request));
    }

    @DeleteMapping("/{parentId}/students/{studentId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PARENT_UPDATE')")
    public ResponseEntity<Void> unlinkParentMatrix(@PathVariable UUID parentId, @PathVariable UUID studentId) {
        service.dropParentMatrix(parentId, studentId);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    // The students linked to one parent, for admins managing parent links (active branch only)
    @GetMapping("/{parentId}/students")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PARENT_VIEW')")
    public ResponseEntity<List<LinkedChildResponse>> listLinkedChildren(@PathVariable UUID parentId) {
        return ResponseEntity.ok(service.listLinkedChildren(parentId));
    }

    // To check whether a parent has any children linked to their account
    @GetMapping("/{parentId}/has-children")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'PARENT_VIEW')")
    public ResponseEntity<Boolean> hasChildrenLinked(@PathVariable UUID parentId) {
        boolean hasChildren = service.hasChildrenLinked(parentId);
        return ResponseEntity.ok(hasChildren);
    }
    // --- NEW: CROSS-BRANCH MULTI-CHILD DASHBOARD (No X-Active-Branch Required) ---
    @GetMapping("/me/children")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "parent_portal", displayName = "parent portal")
    public ResponseEntity<List<ChildSummaryResponse>> getMyChildrenCrossBranch() {
        // Extract parent user id from active thread authorization context
        AuthenticatedUser principal = (AuthenticatedUser) Objects.requireNonNull(SecurityContextHolder.getContext().getAuthentication()).getPrincipal();
        assert principal != null;
        UUID parentUserId = principal.userId();

        return ResponseEntity.ok(service.loadChildrenForParentDashboard(parentUserId));
    }

    /** Rich relationship-scoped snapshot for the dashboard and My Children. */
    @GetMapping("/me/children/summary")
    @PreAuthorize("@authorizationEvaluator.hasParentPortalPermission(authentication)")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "parent_portal", displayName = "parent portal")
    public ResponseEntity<List<ParentChildSummaryResponse>> getMyChildSummariesCrossBranch() {
        AuthenticatedUser principal = (AuthenticatedUser) Objects.requireNonNull(
                SecurityContextHolder.getContext().getAuthentication()).getPrincipal();
        UUID parentUserId = principal.userId();

        return ResponseEntity.ok(service.loadChildrenSummaryForParentDashboard(parentUserId));
    }
}
