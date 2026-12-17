package com.empuci.school_mgt_system.modules.organization.controller;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.organization.dto.request.OrganizationUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.response.OrganizationResponse;
import com.empuci.school_mgt_system.modules.organization.dto.request.SchoolRecaptchaUpdateRequest;
import com.empuci.school_mgt_system.modules.organization.dto.response.SchoolRecaptchaResponse;
import com.empuci.school_mgt_system.modules.organization.service.OrganizationService;
import com.empuci.school_mgt_system.modules.organization.service.SchoolRecaptchaService;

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
    private final SchoolRecaptchaService schoolRecaptchaService;

    @GetMapping("/me")
    //
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_VIEW')")
    public ResponseEntity<OrganizationResponse> getMyOrganization() {
        return ResponseEntity.ok(organizationService.getMyOrganization());
    }

    @PatchMapping("/me")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "organization_settings", displayName = "organization settings")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_UPDATE')")
    public ResponseEntity<OrganizationResponse> updateMyOrganization(@RequestBody @Valid OrganizationUpdateRequest request) {
        return ResponseEntity.ok(organizationService.updateOrganization(request));
    }

    @GetMapping("/settings")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_VIEW')")
    public ResponseEntity<OrganizationResponse> getSettings() {
        return ResponseEntity.ok(organizationService.getMyOrganization());
    }

    @PatchMapping("/settings")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "organization_settings", displayName = "organization settings")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<OrganizationResponse> updateSettings(@Valid @RequestBody OrganizationUpdateRequest request) {
        return ResponseEntity.ok(organizationService.updateOrganization(request));
    }

    @GetMapping("/recaptcha")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'SCHOOL_SETTINGS_VIEW')")
    public ResponseEntity<SchoolRecaptchaResponse> getRecaptchaSettings() {
        return ResponseEntity.ok(schoolRecaptchaService.get());
    }

    @PutMapping("/recaptcha")
    @com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement(code = "organization_settings", displayName = "organization settings")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'SCHOOL_SETTINGS_UPDATE')")
    public ResponseEntity<SchoolRecaptchaResponse> updateRecaptchaSettings(
            @Valid @RequestBody SchoolRecaptchaUpdateRequest request) {
        return ResponseEntity.ok(schoolRecaptchaService.update(request));
    }

}
