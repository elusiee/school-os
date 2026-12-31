package com.empuci.school_mgt_system.common.modulesettings;

import com.empuci.school_mgt_system.common.exception.FeatureNotEntitledException;
import com.empuci.school_mgt_system.common.modulesettings.ModuleSettingsDtos.ModuleSettingsUpdateRequest;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ModuleActivationServiceTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID otherOrgId = UUID.randomUUID();
    private final UUID branchA = UUID.randomUUID();
    private final UUID branchB = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();

    private PlanEntitlementService entitlements;
    private OrganizationModuleSettingRepository orgRepo;
    private BranchModuleSettingRepository branchRepo;
    private BranchRepository branchRepository;
    private UserRepository userRepository;
    private AuditService auditService;
    private SecurityContextHelper securityHelper;

    @BeforeEach
    void setUp() {
        entitlements = mock(PlanEntitlementService.class);
        orgRepo = mock(OrganizationModuleSettingRepository.class);
        branchRepo = mock(BranchModuleSettingRepository.class);
        branchRepository = mock(BranchRepository.class);
        userRepository = mock(UserRepository.class);
        auditService = mock(AuditService.class);
        securityHelper = mock(SecurityContextHelper.class);

        TenantContext.setOrganizationId(orgId);
        when(entitlements.enforcementEnabled()).thenReturn(true);
        when(entitlements.isSubscriptionUsable(orgId)).thenReturn(true);
        when(branchRepository.existsByIdAndOrganizationId(branchA, orgId)).thenReturn(true);
        when(branchRepository.existsByIdAndOrganizationId(branchB, orgId)).thenReturn(true);
        when(securityHelper.getAuthenticatedUserId()).thenReturn(actorId);
        when(userRepository.findByIdAndOrganizationId(actorId, orgId))
                .thenReturn(Optional.of(User.builder().id(actorId).isActive(true).isArchived(false).build()));
        when(orgRepo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(branchRepo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private ModuleActivationService service(List<ModuleWindDownChecker> checkers) {
        return new ModuleActivationService(
                entitlements, orgRepo, branchRepo, branchRepository, userRepository,
                auditService, securityHelper, checkers);
    }

    @Test
    void defaultsFailClosedAndModulesAreIndependentPerBranch() {
        when(entitlements.flag(orgId, "hostel")).thenReturn(true);
        when(entitlements.flag(orgId, "transportation")).thenReturn(true);
        when(orgRepo.findByOrganizationIdAndModuleCode(orgId, ManagedModule.HOSTEL))
                .thenReturn(Optional.of(OrganizationModuleSetting.builder()
                        .organizationId(orgId).moduleCode(ManagedModule.HOSTEL).enabled(true).build()));
        when(orgRepo.findByOrganizationIdAndModuleCode(orgId, ManagedModule.TRANSPORTATION))
                .thenReturn(Optional.empty());
        when(branchRepo.findByOrganizationIdAndBranchIdAndModuleCode(orgId, branchA, ManagedModule.HOSTEL))
                .thenReturn(Optional.of(BranchModuleSetting.builder()
                        .organizationId(orgId).branchId(branchA).moduleCode(ManagedModule.HOSTEL).enabled(true).build()));
        when(branchRepo.findByOrganizationIdAndBranchIdAndModuleCode(orgId, branchB, ManagedModule.HOSTEL))
                .thenReturn(Optional.empty());

        var svc = service(List.of());
        assertThat(svc.status(orgId, branchA, ManagedModule.HOSTEL).effectiveEnabled()).isTrue();
        assertThat(svc.status(orgId, branchB, ManagedModule.HOSTEL).effectiveEnabled()).isFalse();
        assertThat(svc.status(orgId, branchB, ManagedModule.HOSTEL).statusReason()).isEqualTo("BRANCH_DISABLED");
        assertThat(svc.status(orgId, branchA, ManagedModule.TRANSPORTATION).effectiveEnabled()).isFalse();
        assertThat(svc.status(orgId, branchA, ManagedModule.TRANSPORTATION).statusReason()).isEqualTo("ORG_DISABLED");

        assertThatThrownBy(() -> svc.assertEnabledForWrite(orgId, branchB, ManagedModule.HOSTEL))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("MODULE_DISABLED");
        // Historical reads remain allowed even when disabled (ADR-02 / D2)
        svc.assertAvailableForHistoricalRead(orgId, branchB);
    }

    @Test
    void rejectsCrossTenantAndCrossBranchAndUnentitledEnable() {
        var svc = service(List.of());
        assertThatThrownBy(() -> svc.status(otherOrgId, null, ManagedModule.HOSTEL))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Cross-tenant");

        UUID foreignBranch = UUID.randomUUID();
        assertThatThrownBy(() -> svc.status(orgId, foreignBranch, ManagedModule.HOSTEL))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Branch not found");

        when(entitlements.flag(orgId, "transportation")).thenReturn(false);
        assertThatThrownBy(() -> svc.updateOrganizationModule(
                orgId, ManagedModule.TRANSPORTATION, new ModuleSettingsUpdateRequest(true, null, false)))
                .isInstanceOf(FeatureNotEntitledException.class);
    }

    @Test
    void cannotEnableBranchWhenOrgDisabled() {
        when(entitlements.flag(orgId, "hostel")).thenReturn(true);
        when(orgRepo.findByOrganizationIdAndModuleCode(orgId, ManagedModule.HOSTEL)).thenReturn(Optional.empty());
        var svc = service(List.of());
        assertThatThrownBy(() -> svc.updateBranchModule(
                orgId, branchA, ManagedModule.HOSTEL, new ModuleSettingsUpdateRequest(true, null, false)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("MODULE_ORG_DISABLED");
    }

    @Test
    void windDownCheckerBlocksDisableUnlessForcedWithReason() {
        when(entitlements.flag(orgId, "transportation")).thenReturn(true);
        ModuleWindDownChecker checker = new ModuleWindDownChecker() {
            @Override public ManagedModule module() { return ManagedModule.TRANSPORTATION; }
            @Override public Map<String, Long> activeBlockers(UUID o, UUID b) {
                return Map.of("inProgressTrips", 2L);
            }
        };
        var svc = service(List.of(checker));
        assertThatThrownBy(() -> svc.updateBranchModule(
                orgId, branchA, ManagedModule.TRANSPORTATION, new ModuleSettingsUpdateRequest(false, null, false)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("MODULE_WIND_DOWN_REQUIRED");

        assertThatThrownBy(() -> svc.updateBranchModule(
                orgId, branchA, ManagedModule.TRANSPORTATION, new ModuleSettingsUpdateRequest(false, " ", true)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("reason is required");

        var result = svc.updateBranchModule(
                orgId, branchA, ManagedModule.TRANSPORTATION,
                new ModuleSettingsUpdateRequest(false, "Emergency campus closure", true));
        assertThat(result.effectiveEnabled()).isFalse();
        verify(auditService).recordForOrganization(
                eq(orgId), eq(branchA), eq(actorId), eq("MODULE_BRANCH_DISABLED"),
                eq("BRANCH_MODULE_SETTINGS"), any(), contains("forceWindDown=true"));
    }

    @Test
    void deactivatedUserCannotChangeModuleSettings() {
        when(entitlements.flag(orgId, "hostel")).thenReturn(true);
        when(userRepository.findByIdAndOrganizationId(actorId, orgId))
                .thenReturn(Optional.of(User.builder().id(actorId).isActive(false).isArchived(false).build()));
        var svc = service(List.of());
        assertThatThrownBy(() -> svc.updateOrganizationModule(
                orgId, ManagedModule.HOSTEL, new ModuleSettingsUpdateRequest(true, null, false)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("inactive");
    }
}
