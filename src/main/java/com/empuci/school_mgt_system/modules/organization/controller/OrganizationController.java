package com.empuci.school_mgt_system.modules.organization.controller;

import com.empuci.school_mgt_system.modules.organization.dto.request.OrganizationUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.service.OrganizationService;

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
    public ResponseEntity<Organization> getMyOrganization() {
        return ResponseEntity.ok(organizationService.getMyOrganization());
    }

    @PatchMapping("/me")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_UPDATE')")
    public ResponseEntity<Organization> updateMyOrganization(@RequestBody OrganizationUpdateRequest request) {
        return ResponseEntity.ok(organizationService.updateOrganization(request));
    }

    @GetMapping("/settings")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_VIEW')")
    public ResponseEntity<Organization> getSettings() {
        return ResponseEntity.ok(organizationService.getMyOrganization());
    }

    @PatchMapping("/settings")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<Organization> updateSettings(@RequestBody OrganizationUpdateRequest request) {
        return ResponseEntity.ok(organizationService.updateOrganization(request));
    }

}
