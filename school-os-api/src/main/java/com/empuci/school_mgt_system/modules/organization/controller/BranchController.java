package com.empuci.school_mgt_system.modules.organization.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.organization.dto.request.BranchUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.response.BranchResponse;
import com.empuci.school_mgt_system.modules.organization.dto.request.BranchCreateRequest;
import com.empuci.school_mgt_system.modules.organization.service.OrganizationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequestMapping("/branches")
public class BranchController {

    private final OrganizationService organizationService;

    @GetMapping
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BRANCH_VIEW')")
    public ResponseEntity<List<BranchResponse>> getCampuses() {
        return ResponseEntity.ok(organizationService.getAllBranches());
    }

    @PostMapping
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "branch_management", displayName = "branch management")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'BRANCH_CREATE')")
    public ResponseEntity<BranchResponse> provisionCampus(@Valid @RequestBody BranchCreateRequest request) {
//        return ResponseEntity.status(HttpStatus.CREATED) // some logic;
        return ResponseEntity.status(HttpStatus.CREATED).body(organizationService.createBranch(request));
    }

    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BRANCH_VIEW')")
    @GetMapping("/{branchId}")
    public ResponseEntity<BranchResponse> getCampusDetails(@PathVariable UUID branchId) {
        return ResponseEntity.ok(organizationService.getBranchById(branchId));
    }

    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "branch_management", displayName = "branch management")
    @PreAuthorize("@branchManagementAuthorization.canManageBranch(authentication, 'BRANCH_UPDATE', #branchId)")
    @PutMapping("/{branchId}")
    public ResponseEntity<BranchResponse> updateCampusDetails(
            @PathVariable UUID branchId,
            @Valid @RequestBody BranchUpdateRequest request) {
        return ResponseEntity.ok(organizationService.updateBranch(branchId, request));
    }

    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "branch_management", displayName = "branch management")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'BRANCH_UPDATE')")
    @PostMapping("/{branchId}/set-default")
    public ResponseEntity<BranchResponse> setDefaultCampus(@PathVariable UUID branchId) {
        return ResponseEntity.ok(organizationService.setDefaultBranch(branchId));
    }

    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "branch_management", displayName = "branch management")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'BRANCH_DELETE')")
    @DeleteMapping("/{branchId}")
    public ResponseEntity<Void> archiveCampus(@PathVariable UUID branchId) {
        organizationService.archiveBranch(branchId);
        return ResponseEntity.noContent().build();
    }

    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "branch_management", displayName = "branch management")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'BRANCH_UPDATE')")
    @PostMapping("/{branchId}/restore")
    public ResponseEntity<BranchResponse> restoreCampus(@PathVariable UUID branchId) {
        return ResponseEntity.ok(organizationService.restoreBranch(branchId));
    }

}