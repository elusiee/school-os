package com.empuci.school_mgt_system.modules.organization.controller;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.organization.dto.request.OrganizationUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.response.OrganizationResponse;
import com.empuci.school_mgt_system.modules.organization.service.OrganizationService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/organizations")
@RequiredArgsConstructor
public class OrganizationController {

    private final OrganizationService organizationService;

    @GetMapping("/me")
    //
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_VIEW')")
    public ResponseEntity<OrganizationResponse> getMyOrganization() {
        return ResponseEntity.ok(organizationService.getMyOrganization());
    }

    @PatchMapping("/me")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_UPDATE')")
    public ResponseEntity<OrganizationResponse> updateMyOrganization(@RequestBody @Valid OrganizationUpdateRequest request) {
        return ResponseEntity.ok(organizationService.updateOrganization(request));
    }

    @GetMapping("/settings")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_VIEW')")
    public ResponseEntity<OrganizationResponse> getSettings() {
        return ResponseEntity.ok(organizationService.getMyOrganization());
    }

    @PatchMapping("/settings")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<OrganizationResponse> updateSettings(@Valid @RequestBody OrganizationUpdateRequest request) {
        return ResponseEntity.ok(organizationService.updateOrganization(request));
    }

}
