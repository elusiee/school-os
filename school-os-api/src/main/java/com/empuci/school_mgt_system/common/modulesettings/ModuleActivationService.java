package com.empuci.school_mgt_system.common.modulesettings;

import com.empuci.school_mgt_system.common.exception.FeatureNotEntitledException;
import com.empuci.school_mgt_system.common.modulesettings.ModuleSettingsDtos.EffectiveModuleStatus;
import com.empuci.school_mgt_system.common.modulesettings.ModuleSettingsDtos.ModuleSettingsUpdateRequest;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Authoritative fail-closed evaluator and manager for optional module activation (ADR-01 / ADR-02).
 *
 * <p>Precedence: subscription entitlement AND organisation setting AND branch setting.
 * Missing setting rows always evaluate to disabled. Disabling never deletes history and
 * checks registered {@link ModuleWindDownChecker} beans when active records exist.</p>
 */
@Service
@RequiredArgsConstructor
public class ModuleActivationService {

    private final PlanEntitlementService planEntitlementService;
    private final OrganizationModuleSettingRepository orgSettingsRepository;
    private final BranchModuleSettingRepository branchSettingsRepository;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final SecurityContextHelper securityContextHelper;
    private final List<ModuleWindDownChecker> windDownCheckers;

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<EffectiveModuleStatus> listOrganizationStatuses(UUID organizationId) {
        requireOrganization(organizationId);
        return Arrays.stream(ManagedModule.values())
                .map(module -> status(organizationId, null, module))
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public List<EffectiveModuleStatus> listBranchStatuses(UUID organizationId, UUID branchId) {
        requireBranch(organizationId, branchId);
        return Arrays.stream(ManagedModule.values())
                .map(module -> status(organizationId, branchId, module))
                .toList();
    }

    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public EffectiveModuleStatus status(UUID organizationId, UUID branchId, ManagedModule module) {
        requireOrganization(organizationId);
        if (branchId != null) {
            requireBranch(organizationId, branchId);
        }

        boolean planEntitled = isPlanEntitled(organizationId, module);
        OrganizationModuleSetting orgSetting = orgSettingsRepository
                .findByOrganizationIdAndModuleCode(organizationId, module)
                .orElse(null);
        boolean orgEnabled = orgSetting != null && Boolean.TRUE.equals(orgSetting.getEnabled());

        Boolean branchEnabled = null;
        Instant updatedAt = orgSetting == null ? null : orgSetting.getUpdatedAt();
        if (branchId != null) {
            BranchModuleSetting branchSetting = branchSettingsRepository
                    .findByOrganizationIdAndBranchIdAndModuleCode(organizationId, branchId, module)
                    .orElse(null);
            branchEnabled = branchSetting != null && Boolean.TRUE.equals(branchSetting.getEnabled());
            if (branchSetting != null && branchSetting.getUpdatedAt() != null) {
                updatedAt = updatedAt == null || branchSetting.getUpdatedAt().isAfter(updatedAt)
                        ? branchSetting.getUpdatedAt()
                        : updatedAt;
            }
        }

        boolean effective = planEntitled && orgEnabled && (branchId == null || Boolean.TRUE.equals(branchEnabled));
        String reason = statusReason(planEntitled, orgEnabled, branchEnabled);
        return new EffectiveModuleStatus(
                module,
                module.entitlementCode(),
                module.displayName(),
                branchId,
                planEntitled,
                orgEnabled,
                branchEnabled,
                effective,
                reason,
                updatedAt
        );
    }

    /**
     * Enforces module availability for state-changing operational writes (ADR-01 / ADR-02).
     * Fails closed with 403 if subscription entitlement, org setting, or branch setting is off.
     */
    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public void assertEnabledForWrite(UUID organizationId, UUID branchId, ManagedModule module) {
        EffectiveModuleStatus current = status(organizationId, branchId, module);
        if (!current.planEntitled()) {
            throw new FeatureNotEntitledException(
                    module.entitlementCode(),
                    "Your plan does not include " + module.displayName() + "."
            );
        }
        if (!current.orgEnabled()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "MODULE_DISABLED: " + module.displayName() + " is disabled for this organisation."
            );
        }
        if (branchId != null && !Boolean.TRUE.equals(current.branchEnabled())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "MODULE_DISABLED: " + module.displayName() + " is disabled for this branch."
            );
        }
    }

    /**
     * Historical reads remain allowed for authorised staff even after a module is disabled
     * or downgraded (ADR-02 / D2), provided the tenant/branch context is valid.
     */
    @Transactional(readOnly = true, transactionManager = "schoolTransactionManager")
    public void assertAvailableForHistoricalRead(UUID organizationId, UUID branchId) {
        requireOrganization(organizationId);
        if (branchId != null) {
            requireBranch(organizationId, branchId);
        }
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public EffectiveModuleStatus updateOrganizationModule(
            UUID organizationId,
            ManagedModule module,
            ModuleSettingsUpdateRequest request
    ) {
        requireOrganization(organizationId);
        UUID actorId = requireActiveActor(organizationId);
        boolean enable = Boolean.TRUE.equals(request.enabled());

        if (enable && !isPlanEntitled(organizationId, module)) {
            throw new FeatureNotEntitledException(
                    module.entitlementCode(),
                    "Your plan does not include " + module.displayName() + "."
            );
        }
        if (!enable) {
            checkWindDown(organizationId, null, module, Boolean.TRUE.equals(request.forceWindDown()), request.reason());
        }

        OrganizationModuleSetting setting = orgSettingsRepository
                .findByOrganizationIdAndModuleCode(organizationId, module)
                .orElseGet(() -> OrganizationModuleSetting.builder()
                        .organizationId(organizationId)
                        .moduleCode(module)
                        .build());
        boolean previous = Boolean.TRUE.equals(setting.getEnabled());
        setting.setEnabled(enable);
        setting.setUpdatedBy(actorId);
        setting.setChangeReason(cleanReason(request.reason()));
        orgSettingsRepository.saveAndFlush(setting);

        auditService.recordForOrganization(
                organizationId,
                null,
                actorId,
                enable ? "MODULE_ORG_ENABLED" : "MODULE_ORG_DISABLED",
                "MODULE_SETTINGS",
                setting.getId(),
                "module=" + module.name() + "; previous=" + previous + "; enabled=" + enable
                        + "; forceWindDown=" + Boolean.TRUE.equals(request.forceWindDown())
                        + (setting.getChangeReason() == null ? "" : "; reason=" + setting.getChangeReason())
        );
        return status(organizationId, null, module);
    }

    @Transactional(transactionManager = "schoolTransactionManager")
    public EffectiveModuleStatus updateBranchModule(
            UUID organizationId,
            UUID branchId,
            ManagedModule module,
            ModuleSettingsUpdateRequest request
    ) {
        requireBranch(organizationId, branchId);
        UUID actorId = requireActiveActor(organizationId);
        boolean enable = Boolean.TRUE.equals(request.enabled());

        if (enable) {
            if (!isPlanEntitled(organizationId, module)) {
                throw new FeatureNotEntitledException(
                        module.entitlementCode(),
                        "Your plan does not include " + module.displayName() + "."
                );
            }
            boolean orgEnabled = orgSettingsRepository
                    .findByOrganizationIdAndModuleCode(organizationId, module)
                    .map(s -> Boolean.TRUE.equals(s.getEnabled()))
                    .orElse(false);
            if (!orgEnabled) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "MODULE_ORG_DISABLED: Enable " + module.displayName() + " at organisation level first."
                );
            }
        } else {
            checkWindDown(organizationId, branchId, module, Boolean.TRUE.equals(request.forceWindDown()), request.reason());
        }

        BranchModuleSetting setting = branchSettingsRepository
                .findByOrganizationIdAndBranchIdAndModuleCode(organizationId, branchId, module)
                .orElseGet(() -> BranchModuleSetting.builder()
                        .organizationId(organizationId)
                        .branchId(branchId)
                        .moduleCode(module)
                        .build());
        boolean previous = Boolean.TRUE.equals(setting.getEnabled());
        setting.setEnabled(enable);
        setting.setUpdatedBy(actorId);
        setting.setChangeReason(cleanReason(request.reason()));
        branchSettingsRepository.saveAndFlush(setting);

        auditService.recordForOrganization(
                organizationId,
                branchId,
                actorId,
                enable ? "MODULE_BRANCH_ENABLED" : "MODULE_BRANCH_DISABLED",
                "BRANCH_MODULE_SETTINGS",
                setting.getId(),
                "module=" + module.name() + "; previous=" + previous + "; enabled=" + enable
                        + "; forceWindDown=" + Boolean.TRUE.equals(request.forceWindDown())
                        + (setting.getChangeReason() == null ? "" : "; reason=" + setting.getChangeReason())
        );
        return status(organizationId, branchId, module);
    }

    private void checkWindDown(UUID organizationId, UUID branchId, ManagedModule module,
                               boolean forceWindDown, String reason) {
        Map<String, Long> blockers = new LinkedHashMap<>();
        if (windDownCheckers != null) {
            for (ModuleWindDownChecker checker : windDownCheckers) {
                if (checker.module() == module) {
                    Map<String, Long> found = checker.activeBlockers(organizationId, branchId);
                    if (found != null) {
                        found.forEach((k, v) -> {
                            if (v != null && v > 0) {
                                blockers.merge(k, v, Long::sum);
                            }
                        });
                    }
                }
            }
        }
        if (!blockers.isEmpty() && !forceWindDown) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "MODULE_WIND_DOWN_REQUIRED: Active records block disabling "
                            + module.displayName() + ": " + blockers
            );
        }
        if (!blockers.isEmpty() && (reason == null || reason.isBlank())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A reason is required when forcing module disablement with active records."
            );
        }
    }

    private boolean isPlanEntitled(UUID organizationId, ManagedModule module) {
        if (!planEntitlementService.enforcementEnabled()) {
            return true;
        }
        return planEntitlementService.isSubscriptionUsable(organizationId)
                && planEntitlementService.flag(organizationId, module.entitlementCode());
    }

    private String statusReason(boolean planEntitled, boolean orgEnabled, Boolean branchEnabled) {
        if (!planEntitled) return "PLAN_NOT_ENTITLED";
        if (!orgEnabled) return "ORG_DISABLED";
        if (branchEnabled != null && !branchEnabled) return "BRANCH_DISABLED";
        return "ENABLED";
    }

    private void requireOrganization(UUID organizationId) {
        if (organizationId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tenant context is required");
        }
        UUID tenantId = TenantContext.getOrganizationId();
        if (tenantId != null && !tenantId.equals(organizationId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cross-tenant module access denied");
        }
    }

    private void requireBranch(UUID organizationId, UUID branchId) {
        requireOrganization(organizationId);
        if (branchId == null || !branchRepository.existsByIdAndOrganizationId(branchId, organizationId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Branch not found in organisation");
        }
    }

    private UUID requireActiveActor(UUID organizationId) {
        UUID userId = securityContextHelper.getAuthenticatedUserId();
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user is required");
        }
        boolean active = userRepository.findByIdAndOrganizationId(userId, organizationId)
                .map(u -> Boolean.TRUE.equals(u.getIsActive()) && !Boolean.TRUE.equals(u.getIsArchived()))
                .orElse(false);
        if (!active) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "User account is inactive");
        }
        return userId;
    }

    private String cleanReason(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String cleaned = raw.replaceAll("[\\p{Cntrl}]", " ").trim();
        return cleaned.length() > 500 ? cleaned.substring(0, 500) : cleaned;
    }
}
