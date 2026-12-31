package com.empuci.school_mgt_system.common.modulesettings;

import com.empuci.school_mgt_system.common.modulesettings.ModuleSettingsDtos.EffectiveModuleStatus;
import com.empuci.school_mgt_system.common.modulesettings.ModuleSettingsDtos.ModuleSettingsUpdateRequest;
import com.empuci.school_mgt_system.security.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

/**
 * Organisation and branch activation controls for optional modules (Hostel, Transportation).
 * Mounted under /{schoolSlug}/api/v1/module-settings via WebConfig.
 */
@RestController
@RequestMapping("/module-settings")
@RequiredArgsConstructor
public class ModuleSettingsController {

    private final ModuleActivationService moduleActivationService;

    @GetMapping("/organization")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'MODULE_SETTINGS_VIEW')")
    public ResponseEntity<List<EffectiveModuleStatus>> getOrganizationModules() {
        return ResponseEntity.ok(moduleActivationService.listOrganizationStatuses(requireTenant()));
    }

    @PutMapping("/organization/{moduleCode}")
    @PreAuthorize("@authorizationEvaluator.hasOrganizationPermission(authentication, 'MODULE_SETTINGS_MANAGE')")
    public ResponseEntity<EffectiveModuleStatus> updateOrganizationModule(
            @PathVariable String moduleCode,
            @Valid @RequestBody ModuleSettingsUpdateRequest request
    ) {
        return ResponseEntity.ok(moduleActivationService.updateOrganizationModule(
                requireTenant(), parseModule(moduleCode), request));
    }

    @GetMapping("/branches/{branchId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'MODULE_SETTINGS_VIEW', #branchId)")
    public ResponseEntity<List<EffectiveModuleStatus>> getBranchModules(@PathVariable UUID branchId) {
        return ResponseEntity.ok(moduleActivationService.listBranchStatuses(requireTenant(), branchId));
    }

    @PutMapping("/branches/{branchId}/{moduleCode}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'BRANCH_MODULE_SETTINGS_MANAGE', #branchId)")
    public ResponseEntity<EffectiveModuleStatus> updateBranchModule(
            @PathVariable UUID branchId,
            @PathVariable String moduleCode,
            @Valid @RequestBody ModuleSettingsUpdateRequest request
    ) {
        return ResponseEntity.ok(moduleActivationService.updateBranchModule(
                requireTenant(), branchId, parseModule(moduleCode), request));
    }

    private UUID requireTenant() {
        UUID orgId = TenantContext.getOrganizationId();
        if (orgId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        }
        return orgId;
    }

    private ManagedModule parseModule(String raw) {
        try {
            return ManagedModule.fromCode(raw);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }
}
