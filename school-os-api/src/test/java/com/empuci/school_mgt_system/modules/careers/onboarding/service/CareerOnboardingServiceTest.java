package com.empuci.school_mgt_system.modules.careers.onboarding.service;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.repository.AuditLogRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.careers.onboarding.entity.*;
import com.empuci.school_mgt_system.modules.careers.onboarding.repository.*;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.RecruitmentScopeContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CareerOnboardingServiceTest {

    @Mock CareerOnboardingHandoffRepository handoffRepository;
    @Mock CareerOnboardingTemplateRepository templateRepository;
    @Mock CareerOnboardingTemplateVersionRepository templateVersionRepository;
    @Mock CareerOnboardingTemplateCategoryRepository templateCategoryRepository;
    @Mock CareerOnboardingTemplateItemRepository templateItemRepository;
    @Mock CareerOnboardingHandoffCategoryRepository handoffCategoryRepository;
    @Mock CareerOnboardingHandoffItemRepository handoffItemRepository;
    @Mock CareerOnboardingEvidenceRepository evidenceRepository;
    @Mock AuditLogRepository auditLogRepository;
    @Mock AuditService auditService;
    @Mock AuthorizationService authorizationService;
    @Mock SecurityContextHelper securityContextHelper;
    @Mock UserRepository userRepository;
    @Mock AssetStorage assetStorage;
    @Mock VirusScanner virusScanner;

    CareerOnboardingService service;

    @BeforeEach
    void setUp() {
        service = new CareerOnboardingService(
                handoffRepository, templateRepository, templateVersionRepository,
                templateCategoryRepository, templateItemRepository, handoffCategoryRepository,
                handoffItemRepository, evidenceRepository, auditLogRepository,
                auditService, authorizationService, securityContextHelper,
                userRepository, assetStorage, virusScanner);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
        RecruitmentScopeContext.clear();
    }

    private Organization org(UUID id) {
        Organization o = new Organization();
        o.setId(id);
        return o;
    }

    @Test
    void listTemplateVersions_deniedWhenNoPermission() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID templateId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null, CareerOnboardingService.PERM_VIEW)).thenReturn(false);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.listTemplateVersions(templateId));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void listTemplateVersions_emptyWhenNoVersions() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID templateId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null, CareerOnboardingService.PERM_VIEW)).thenReturn(true);
        Organization o = org(orgId);
        CareerOnboardingTemplate t = CareerOnboardingTemplate.builder().id(templateId).organization(o).name("T").archived(false).build();
        when(templateRepository.findById(templateId)).thenReturn(Optional.of(t));
        when(templateVersionRepository.findByTemplateIdOrderByVersionNumberDesc(templateId)).thenReturn(List.of());
        var result = service.listTemplateVersions(templateId);
        assertTrue(result.isEmpty());
    }

    @Test
    void getTemplateVersionDetail_deniedWhenNoPermission() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID templateId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null, CareerOnboardingService.PERM_VIEW)).thenReturn(false);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.getTemplateVersionDetail(templateId, versionId));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void getTemplateVersionDetail_success_preservesOrderAndArchived() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID templateId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null, CareerOnboardingService.PERM_VIEW)).thenReturn(true);
        Organization o = org(orgId);
        CareerOnboardingTemplate t = CareerOnboardingTemplate.builder().id(templateId).organization(o).name("T").archived(false).build();
        when(templateRepository.findById(templateId)).thenReturn(Optional.of(t));
        CareerOnboardingTemplateVersion v = CareerOnboardingTemplateVersion.builder().id(versionId).template(t).organization(o).versionNumber(1).status("DRAFT").build();
        when(templateVersionRepository.findById(versionId)).thenReturn(Optional.of(v));
        CareerOnboardingTemplateCategory c1 = CareerOnboardingTemplateCategory.builder().id(UUID.randomUUID()).templateVersion(v).organization(o).name("Cat1").sortOrder(1).build();
        CareerOnboardingTemplateCategory c2 = CareerOnboardingTemplateCategory.builder().id(UUID.randomUUID()).templateVersion(v).organization(o).name("Cat2").sortOrder(2).build();
        when(templateCategoryRepository.findByTemplateVersionIdOrderBySortOrderAsc(versionId)).thenReturn(List.of(c1, c2));
        CareerOnboardingTemplateItem i1 = CareerOnboardingTemplateItem.builder().id(UUID.randomUUID()).category(c1).organization(o).title("Item1").required(true).sortOrder(1).archived(false).build();
        CareerOnboardingTemplateItem i2 = CareerOnboardingTemplateItem.builder().id(UUID.randomUUID()).category(c1).organization(o).title("Item2").required(false).sortOrder(2).archived(true).build();
        when(templateItemRepository.findByCategoryIdOrderBySortOrderAsc(c1.getId())).thenReturn(List.of(i1, i2));
        when(templateItemRepository.findByCategoryIdOrderBySortOrderAsc(c2.getId())).thenReturn(List.of());
        var detail = service.getTemplateVersionDetail(templateId, versionId);
        assertEquals(versionId, detail.version().id());
        assertEquals(2, detail.categories().size());
        assertEquals("Cat1", detail.categories().get(0).category().name());
        assertEquals(2, detail.categories().get(0).items().size());
        assertFalse(detail.categories().get(0).items().get(0).archived());
        assertTrue(detail.categories().get(0).items().get(1).archived());
    }

    @Test
    void listHandoffs_limitsResultsToActiveBranch() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, branchId, CareerOnboardingService.PERM_VIEW)).thenReturn(true);
        when(handoffRepository.findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId)).thenReturn(List.of());

        assertTrue(service.listHandoffs().isEmpty());

        verify(handoffRepository).findByOrganizationIdAndBranchIdOrderByCreatedAtDesc(orgId, branchId);
        verify(handoffRepository, never()).findByOrganizationIdOrderByCreatedAtDesc(any());
    }

    @Test
    void listHandoffs_requiresExplicitAllCampusesAndSchoolWidePermissionWithoutActiveBranch() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null, CareerOnboardingService.PERM_VIEW)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, service::listHandoffs);
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());

        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        when(authorizationService.hasPermission(userId, orgId, null, CareerOnboardingService.SCHOOL_WIDE_RECRUITMENT_PERMISSION)).thenReturn(false);
        ex = assertThrows(ResponseStatusException.class, service::listHandoffs);
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(handoffRepository, never()).findByOrganizationIdOrderByCreatedAtDesc(any());
    }

    @Test
    void getHandoff_deniesAllCampusesWithoutSchoolWidePermissionForBranchRecord() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID handoffId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null, CareerOnboardingService.PERM_VIEW)).thenReturn(true);
        when(authorizationService.hasPermission(userId, orgId, null, CareerOnboardingService.SCHOOL_WIDE_RECRUITMENT_PERMISSION)).thenReturn(false);
        CareerOnboardingHandoff handoff = CareerOnboardingHandoff.builder()
                .id(handoffId).organization(org(orgId)).branch(com.empuci.school_mgt_system.modules.organization.entity.Branch.builder().id(branchId).build()).build();
        when(handoffRepository.findByIdAndOrganizationId(handoffId, orgId)).thenReturn(Optional.of(handoff));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.getHandoff(handoffId));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void deleteEvidence_rejectsVerified() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID handoffId = UUID.randomUUID();
        UUID evidenceId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(eq(userId), eq(orgId), any(), eq(CareerOnboardingService.PERM_VIEW))).thenReturn(true);
        when(authorizationService.hasPermission(eq(userId), eq(orgId), any(), eq(CareerOnboardingService.PERM_MANAGE))).thenReturn(true);
        when(authorizationService.hasPermission(eq(userId), eq(orgId), any(), eq(CareerOnboardingService.SCHOOL_WIDE_RECRUITMENT_PERMISSION))).thenReturn(true);
        Organization o = org(orgId);
        CareerOnboardingHandoff h = CareerOnboardingHandoff.builder().id(handoffId).organization(o).build();
        when(handoffRepository.findByIdAndOrganizationId(handoffId, orgId)).thenReturn(Optional.of(h));
        CareerOnboardingEvidence ev = CareerOnboardingEvidence.builder().id(evidenceId).handoff(h).organization(o).verifiedAt(Instant.now()).build();
        when(evidenceRepository.findByIdForUpdate(evidenceId)).thenReturn(Optional.of(ev));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.deleteEvidence(handoffId, evidenceId));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason() != null && ex.getReason().contains("Verified"));
        verify(evidenceRepository, never()).delete(any());
        verify(assetStorage, never()).delete(any());
    }

    @Test
    void deleteEvidence_rejectsSuperseded() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID handoffId = UUID.randomUUID();
        UUID evidenceId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(eq(userId), eq(orgId), any(), eq(CareerOnboardingService.PERM_VIEW))).thenReturn(true);
        when(authorizationService.hasPermission(eq(userId), eq(orgId), any(), eq(CareerOnboardingService.PERM_MANAGE))).thenReturn(true);
        when(authorizationService.hasPermission(eq(userId), eq(orgId), any(), eq(CareerOnboardingService.SCHOOL_WIDE_RECRUITMENT_PERMISSION))).thenReturn(true);
        Organization o = org(orgId);
        CareerOnboardingHandoff h = CareerOnboardingHandoff.builder().id(handoffId).organization(o).build();
        when(handoffRepository.findByIdAndOrganizationId(handoffId, orgId)).thenReturn(Optional.of(h));
        CareerOnboardingEvidence ev = CareerOnboardingEvidence.builder().id(evidenceId).handoff(h).organization(o).supersededAt(Instant.now()).build();
        when(evidenceRepository.findByIdForUpdate(evidenceId)).thenReturn(Optional.of(ev));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.deleteEvidence(handoffId, evidenceId));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertTrue(ex.getReason() != null && ex.getReason().contains("Superseded"));
        verify(evidenceRepository, never()).delete(any());
        verify(assetStorage, never()).delete(any());
    }
}
