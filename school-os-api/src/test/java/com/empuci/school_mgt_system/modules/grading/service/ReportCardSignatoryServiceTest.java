package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.grading.dto.request.ReportCardSignatureUpdateRequest;
import com.empuci.school_mgt_system.modules.grading.dto.response.ReportCardSignatorySettingsResponse;
import com.empuci.school_mgt_system.modules.grading.entity.ReportCardBranchSignatory;
import com.empuci.school_mgt_system.modules.grading.entity.TermResult;
import com.empuci.school_mgt_system.modules.grading.entity.TermResultStatus;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardBranchSignatoryRepository;
import com.empuci.school_mgt_system.modules.grading.repository.ReportCardUserSignatureRepository;
import com.empuci.school_mgt_system.modules.grading.repository.TermResultRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.entity.OrganizationBranding;
import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportCardSignatoryServiceTest {
    private static final UUID ORG = UUID.randomUUID();
    private static final UUID STUDENT = UUID.randomUUID();
    private static final UUID TERM = UUID.randomUUID();

    @Mock private ReportCardBranchSignatoryRepository branchSignatories;
    @Mock private ReportCardUserSignatureRepository userSignatures;
    @Mock private BranchRepository branches;
    @Mock private UserRepository users;
    @Mock private ClassSectionRepository sections;
    @Mock private AssetRepository assets;
    @Mock private OrganizationBrandingRepository branding;
    @Mock private TermResultRepository termResults;
    @Mock private AssetService assetService;
    @Mock private AuthorizationService authorization;
    @Mock private SecurityContextHelper security;
    @Mock private AuditService audit;

    private ReportCardSignatoryService service;

    @BeforeEach
    void setUp() {
        service = new ReportCardSignatoryService(
                branchSignatories, userSignatures, branches, users, sections,
                assets, branding, termResults, assetService, authorization, security, audit);
    }

    @Test
    void requireSnapshotAssetAllowsSchoolLogoAndReportCardImages() {
        UUID logoId = UUID.randomUUID();
        Asset logo = new Asset();
        logo.setId(logoId);
        logo.setOrganizationId(ORG);
        logo.setCategory(AssetCategory.LOGO);

        UUID stampId = UUID.randomUUID();
        Asset stamp = new Asset();
        stamp.setId(stampId);
        stamp.setOrganizationId(ORG);
        stamp.setCategory(AssetCategory.IMAGE);

        UUID documentId = UUID.randomUUID();
        Asset document = new Asset();
        document.setId(documentId);
        document.setOrganizationId(ORG);
        document.setCategory(AssetCategory.DOCUMENT);

        when(assets.findByIdAndOrganizationId(logoId, ORG)).thenReturn(Optional.of(logo));
        when(assets.findByIdAndOrganizationId(stampId, ORG)).thenReturn(Optional.of(stamp));
        when(assets.findByIdAndOrganizationId(documentId, ORG)).thenReturn(Optional.of(document));

        assertSame(logo, service.requireSnapshotAsset(logoId, ORG));
        assertSame(stamp, service.requireSnapshotAsset(stampId, ORG));
        assertThrows(ResponseStatusException.class, () -> service.requireSnapshotAsset(documentId, ORG));
    }

    @Test
    void isReportCardAssetAvailableRecognizesCurrentAndSnapshotSchoolLogo() {
        UUID currentLogoId = UUID.randomUUID();
        UUID snapshotLogoId = UUID.randomUUID();

        OrganizationBranding orgBranding = new OrganizationBranding();
        orgBranding.setOrganizationId(ORG);
        orgBranding.setLogoAssetId(currentLogoId);

        TermResult result = TermResult.builder()
                .templateSnapshot(Map.of("schoolLogoAssetId", snapshotLogoId.toString()))
                .build();

        when(termResults.findByStudentProfileIdAndTermId(STUDENT, TERM)).thenReturn(Optional.of(result));
        when(branding.findById(ORG)).thenReturn(Optional.of(orgBranding));

        assertTrue(service.isReportCardAssetAvailable(STUDENT, TERM, snapshotLogoId, ORG));
        assertTrue(service.isReportCardAssetAvailable(STUDENT, TERM, currentLogoId, ORG));
        assertFalse(service.isReportCardAssetAvailable(STUDENT, TERM, UUID.randomUUID(), ORG));
    }

    @Test
    void snapshotForUsesPrincipalNameFallbackOnlyWhenNoBranchHeadTeacherIsAssigned() {
        UUID branchId = UUID.randomUUID();
        UUID teacherId = UUID.randomUUID();
        UUID headId = UUID.randomUUID();

        Organization org = Organization.builder()
                .id(ORG)
                .name("Greenwich Academy")
                .brandingConfig(Map.of("principalName", "Dr. Adaobi Nwosu"))
                .build();
        Branch branch = Branch.builder().id(branchId).organization(org).build();
        User teacher = User.builder().id(teacherId).firstName("Folake").lastName("Bello").build();
        User head = User.builder().id(headId).firstName("Chinedu").lastName("Okafor").build();
        ClassSection section = ClassSection.builder().id(UUID.randomUUID()).organization(org).branch(branch).classTeacher(teacher).build();
        StudentProfile student = StudentProfile.builder().id(STUDENT).organization(org).build();
        TermResult draft = TermResult.builder().studentProfile(student).classSection(section).status(TermResultStatus.DRAFT).build();

        when(users.findByOrganizationIdAndId(ORG, teacherId)).thenReturn(Optional.of(teacher));

        Map<String, Object> fallbackSnapshot = service.snapshotFor(draft);
        assertEquals("Folake Bello", fallbackSnapshot.get("teacherName"));
        assertEquals("Dr. Adaobi Nwosu", fallbackSnapshot.get("headTeacherName"));
        assertEquals("Principal", fallbackSnapshot.get("headTeacherTitle"));

        ReportCardBranchSignatory delegated = new ReportCardBranchSignatory();
        delegated.setOrganizationId(ORG);
        delegated.setBranchId(branchId);
        delegated.setHeadTeacherUserId(headId);
        delegated.setTitle("Head Teacher");
        when(branchSignatories.findByBranchIdAndOrganizationId(branchId, ORG)).thenReturn(Optional.of(delegated));
        when(users.findByOrganizationIdAndId(ORG, headId)).thenReturn(Optional.of(head));

        Map<String, Object> explicitSnapshot = service.snapshotFor(draft);
        assertEquals("Chinedu Okafor", explicitSnapshot.get("headTeacherName"));
        assertEquals("Head Teacher", explicitSnapshot.get("headTeacherTitle"));
    }

    @Test
    void snapshotForFillsBlankNamesOnFinalizedSnapshotsWithoutMutatingStoredEntity() {
        UUID branchId = UUID.randomUUID();
        UUID teacherId = UUID.randomUUID();
        UUID headId = UUID.randomUUID();
        UUID customAssetId = UUID.randomUUID();
        UUID liveHeadAssetId = UUID.randomUUID();

        Organization org = Organization.builder()
                .id(ORG)
                .name("Greenwich Academy")
                .brandingConfig(Map.of())
                .build();
        Branch branch = Branch.builder().id(branchId).organization(org).build();
        User teacher = User.builder().id(teacherId).firstName("Folake").lastName("Bello").build();
        User head = User.builder().id(headId).firstName("Chinedu").lastName("Okafor").build();
        ClassSection section = ClassSection.builder().id(UUID.randomUUID()).organization(org).branch(branch).classTeacher(teacher).build();
        StudentProfile student = StudentProfile.builder().id(STUDENT).organization(org).build();

        Map<String, Object> stored = new java.util.LinkedHashMap<>();
        stored.put("teacherName", null);
        stored.put("headTeacherName", null);
        stored.put("teacherSignatureAssetId", customAssetId.toString());

        TermResult finalized = TermResult.builder()
                .studentProfile(student)
                .classSection(section)
                .status(TermResultStatus.FINALIZED)
                .signatorySnapshot(stored)
                .build();

        ReportCardBranchSignatory delegated = new ReportCardBranchSignatory();
        delegated.setOrganizationId(ORG);
        delegated.setBranchId(branchId);
        delegated.setHeadTeacherUserId(headId);
        delegated.setTitle("Head Teacher");
        delegated.setSignatureMode("CUSTOM");
        delegated.setSignatureAssetId(liveHeadAssetId);

        when(users.findByOrganizationIdAndId(ORG, teacherId)).thenReturn(Optional.of(teacher));
        when(branchSignatories.findByBranchIdAndOrganizationId(branchId, ORG)).thenReturn(Optional.of(delegated));
        when(users.findByOrganizationIdAndId(ORG, headId)).thenReturn(Optional.of(head));
        when(termResults.findByStudentProfileIdAndTermId(STUDENT, TERM)).thenReturn(Optional.of(finalized));

        Map<String, Object> resolved = service.snapshotFor(finalized);
        assertEquals("Folake Bello", resolved.get("teacherName"));
        assertEquals("Chinedu Okafor", resolved.get("headTeacherName"));
        assertEquals("Head Teacher", resolved.get("headTeacherTitle"));
        assertEquals(customAssetId.toString(), resolved.get("teacherSignatureAssetId"));
        assertEquals(liveHeadAssetId, resolved.get("headTeacherSignatureAssetId"));
        assertEquals("CUSTOM", resolved.get("headTeacherSignatureMode"));
        assertTrue(service.isReportCardAssetAvailable(STUDENT, TERM, liveHeadAssetId, ORG));
        // Stored DB snapshot map stays untouched
        assertNull(stored.get("teacherName"));
        assertNull(stored.get("headTeacherName"));
        assertNull(stored.get("headTeacherSignatureAssetId"));
    }

    @Test
    void schoolOwnerInheritsTeacherAndHeadTeacherSignatureManagementAndFallbackBranch() {
        UUID ownerId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID assetId = UUID.randomUUID();
        Branch defaultBranch = Branch.builder().id(branchId).name("Main").isDefault(true).build();
        AuthenticatedUser owner = new AuthenticatedUser(ownerId, ORG, "owner@school.test");

        when(security.getAuthenticatedUser()).thenReturn(owner);
        when(authorization.getUserRoles(ownerId, ORG)).thenReturn(Set.of("SCHOOL_OWNER"));
        when(branches.findFirstByOrganizationIdAndIsDefaultTrue(ORG)).thenReturn(Optional.of(defaultBranch));
        when(branches.findByIdAndOrganizationId(branchId, ORG)).thenReturn(Optional.of(defaultBranch));
        when(users.findByOrganizationIdAndId(ORG, ownerId)).thenReturn(Optional.of(User.builder().id(ownerId).firstName("School").lastName("Owner").build()));

        Asset customAsset = new Asset();
        customAsset.setId(assetId);
        customAsset.setOrganizationId(ORG);
        customAsset.setCategory(AssetCategory.IMAGE);
        when(assets.findByIdAndOrganizationId(assetId, ORG)).thenReturn(Optional.of(customAsset));
        when(branchSignatories.save(any(ReportCardBranchSignatory.class))).thenAnswer(inv -> inv.getArgument(0));

        BranchContext.clear();
        ReportCardSignatorySettingsResponse settings = service.getMySettings();
        assertTrue(settings.canManageTeacherSignature());
        assertTrue(settings.canManageHeadTeacherSignature());
        assertEquals(branchId, settings.branchId());

        ReportCardSignatorySettingsResponse updated = service.updateHeadTeacherSignature(
                branchId, new ReportCardSignatureUpdateRequest("CUSTOM", assetId, null));
        assertTrue(updated.canManageHeadTeacherSignature());

        UUID nonOwnerId = UUID.randomUUID();
        AuthenticatedUser staff = new AuthenticatedUser(nonOwnerId, ORG, "staff@school.test");
        when(security.getAuthenticatedUser()).thenReturn(staff);
        when(authorization.getUserRoles(nonOwnerId, ORG)).thenReturn(Set.of("STAFF"));
        assertThrows(AccessDeniedException.class, () -> service.updateHeadTeacherSignature(
                branchId, new ReportCardSignatureUpdateRequest("DEFAULT", null, null)));
    }

    @Test
    void branchSettingsRequireSettingsPermissionOrDelegatedHeadTeacher() {
        UUID staffId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        AuthenticatedUser staff = new AuthenticatedUser(staffId, ORG, "staff@school.test");
        Branch branch = Branch.builder().id(branchId).organization(Organization.builder().id(ORG).build()).build();
        ReportCardBranchSignatory config = new ReportCardBranchSignatory();
        config.setOrganizationId(ORG);
        config.setBranchId(branchId);
        config.setHeadTeacherUserId(UUID.randomUUID());

        when(security.getAuthenticatedUser()).thenReturn(staff);
        when(branches.findByIdAndOrganizationId(branchId, ORG)).thenReturn(Optional.of(branch));
        when(branchSignatories.findByBranchIdAndOrganizationId(branchId, ORG)).thenReturn(Optional.of(config));
        when(authorization.getUserRoles(staffId, ORG)).thenReturn(Set.of("STAFF"));
        when(authorization.hasPermission(staffId, ORG, branchId, "SCHOOL_SETTINGS_VIEW")).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.getBranchSettings(branchId));
        org.mockito.Mockito.verify(authorization, org.mockito.Mockito.never())
                .hasBranchAccess(staffId, ORG, branchId);
        org.mockito.Mockito.verify(authorization, org.mockito.Mockito.never())
                .hasOrganizationScope(staffId, ORG);

        config.setHeadTeacherUserId(staffId);
        assertDoesNotThrow(() -> service.getBranchSettings(branchId));
    }

    @Test
    void inactiveClassTeacherAppointmentCannotManageTeacherSignature() {
        UUID staffId = UUID.randomUUID();
        AuthenticatedUser staff = new AuthenticatedUser(staffId, ORG, "staff@school.test");
        ClassSection inactiveSection = ClassSection.builder()
                .organization(Organization.builder().id(ORG).build())
                .classTeacher(User.builder().id(staffId).build())
                .isActive(false)
                .build();
        when(security.getAuthenticatedUser()).thenReturn(staff);
        when(authorization.getUserRoles(staffId, ORG)).thenReturn(Set.of("STAFF"));
        org.mockito.Mockito.lenient().when(sections.findByClassTeacherId(staffId))
                .thenReturn(java.util.List.of(inactiveSection));
        when(sections.findActiveByClassTeacherIdAndOrganizationId(staffId, ORG)).thenReturn(java.util.List.of());

        assertThrows(AccessDeniedException.class, () -> service.updateTeacherSignature(
                new ReportCardSignatureUpdateRequest("DEFAULT", null, null)));

        org.mockito.Mockito.verify(userSignatures, org.mockito.Mockito.never()).save(any());
    }
}
