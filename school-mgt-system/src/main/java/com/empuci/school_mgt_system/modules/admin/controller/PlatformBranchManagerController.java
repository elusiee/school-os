package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformBranchDetailResponse;
import com.empuci.school_mgt_system.modules.admin.service.PlatformBranchManagerService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/branches")
@RequiredArgsConstructor
public class PlatformBranchManagerController {

    private final PlatformBranchManagerService branchManagerService;

    @GetMapping
    @PreAuthorize("hasAuthority('ORGANIZATION_VIEW')")
    public ResponseEntity<List<PlatformBranchDetailResponse>> getAllPlatformBranches() {
        return ResponseEntity.ok(branchManagerService.getAllBranches());
    }

    @GetMapping("/{branchId}")
    @PreAuthorize("hasAuthority('ORGANIZATION_VIEW')")
    public ResponseEntity<PlatformBranchDetailResponse> getPlatformBranchById(@PathVariable UUID branchId) {
        return ResponseEntity.ok(branchManagerService.getBranchById(branchId));
    }

    @GetMapping("/organization/{organizationId}")
    @PreAuthorize("hasAuthority('ORGANIZATION_VIEW')")
    public ResponseEntity<List<PlatformBranchDetailResponse>> getBranchesByOrganization(@PathVariable UUID organizationId) {
        return ResponseEntity.ok(branchManagerService.getBranchesByOrganizationId(organizationId));
    }
}
