package com.empuci.school_mgt_system.modules.media;

import com.empuci.school_mgt_system.common.antivirus.VirusScanner;
import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.entity.OrganizationBranding;
import com.empuci.school_mgt_system.modules.media.enums.AssetCategory;
import com.empuci.school_mgt_system.modules.media.repository.AssetQueryRepository;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.media.repository.RestrictedAttachmentRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.media.service.AssetValidator;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.AuthenticatedUser;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Tenant isolation, branch visibility, quota and logo rules of the media library. */
class AssetServiceTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID otherOrgId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};

    private AssetRepository assets;
    private OrganizationBrandingRepository branding;
    private BranchRepository branches;
    private AuthorizationService authorization;
    private AssetStorage storage;
    private AssetService service;
    private VirusScanner scanner;

    @BeforeEach
    void setUp() {
        assets = mock(AssetRepository.class);
        branding = mock(OrganizationBrandingRepository.class);
        branches = mock(BranchRepository.class);
        authorization = mock(AuthorizationService.class);
        storage = mock(AssetStorage.class);
        scanner = mock(VirusScanner.class);
        SecurityContextHelper security = mock(SecurityContextHelper.class);
        when(security.getAuthenticatedUser()).thenReturn(new AuthenticatedUser(userId, orgId, "u@school.test"));

        service = new AssetService(assets, mock(RestrictedAttachmentRepository.class), mock(AssetQueryRepository.class), branding,
                mock(UserRepository.class), branches, authorization, security,
                storage, new AssetValidator(), scanner, mock(PlanEntitlementService.class));
        ReflectionTestUtils.setField(service, "maxFileBytes", 10L * 1024 * 1024);
        ReflectionTestUtils.setField(service, "maxLogoBytes", 2L * 1024 * 1024);
        ReflectionTestUtils.setField(service, "maxTotalBytes", 1024L * 1024 * 1024);

        when(assets.saveAndFlush(any())).thenAnswer(i -> {
            Asset a = i.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });
        when(assets.totalBytesForOrganization(orgId)).thenReturn(0L);
    }

    @AfterEach
    void clear() {
        BranchContext.clear();
    }

    private Asset asset(UUID branchId, String contentType, long size) {
        Asset a = new Asset();
        a.setId(UUID.randomUUID());
        a.setOrganizationId(orgId);
        a.setBranchId(branchId);
        a.setContentType(contentType);
        a.setSizeBytes(size);
        a.setStorageKey(orgId + "/" + UUID.randomUUID());
        a.setOriginalFilename("x.png");
        a.setDisplayName("x");
        a.setSha256("abc");
        a.setUploadedBy(userId);
        return a;
    }

    @Test
    void anotherSchoolsAssetLooksNonExistent() {
        UUID id = UUID.randomUUID();
        when(assets.findByIdAndOrganizationId(id, orgId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.get(id));
        assertThrows(ResourceNotFoundException.class, () -> service.content(id));
        assertThrows(ResourceNotFoundException.class, () -> service.delete(id));
        verify(assets, never()).findByIdAndOrganizationId(any(), eq(otherOrgId));
        verify(storage, never()).read(anyString());
    }

    @Test
    void branchAssetIsHiddenFromOtherBranchesButSchoolWideAssetsAreVisible() {
        UUID myBranch = UUID.randomUUID();
        UUID otherBranch = UUID.randomUUID();
        BranchContext.setBranchId(myBranch);

        Asset foreign = asset(otherBranch, "image/png", 10);
        when(assets.findByIdAndOrganizationId(foreign.getId(), orgId)).thenReturn(Optional.of(foreign));
        assertThrows(ResourceNotFoundException.class, () -> service.content(foreign.getId()));

        Asset schoolWide = asset(null, "image/png", 10);
        when(assets.findByIdAndOrganizationId(schoolWide.getId(), orgId)).thenReturn(Optional.of(schoolWide));
        when(storage.read(schoolWide.getStorageKey())).thenReturn(PNG);
        assertNotNull(service.content(schoolWide.getId()));
    }

    @Test
    void schoolWideStaffSeeEveryBranchAsset() {
        BranchContext.setBranchId(UUID.randomUUID());
        when(authorization.hasOrganizationPermission(eq(userId), eq(orgId), any(), eq("ASSET_VIEW"))).thenReturn(true);

        Asset branchAsset = asset(UUID.randomUUID(), "image/png", 10);
        when(assets.findByIdAndOrganizationId(branchAsset.getId(), orgId)).thenReturn(Optional.of(branchAsset));
        when(storage.read(branchAsset.getStorageKey())).thenReturn(PNG);

        assertNotNull(service.content(branchAsset.getId()));
    }

    @Test
    void branchScopedStorageUsageIncludesOnlySchoolWideAndActiveBranchAssets() {
        UUID branchId = UUID.randomUUID();
        BranchContext.setBranchId(branchId);
        when(assets.totalBytesForOrganizationAndVisibleBranch(orgId, branchId)).thenReturn(123L);

        assertEquals(123L, service.usage().usedBytes());
        verify(assets).totalBytesForOrganizationAndVisibleBranch(orgId, branchId);
        verify(assets, never()).totalBytesForOrganization(orgId);
    }

    @Test
    void organizationScopedStorageUsageIncludesEveryBranch() {
        when(authorization.hasOrganizationPermission(userId, orgId, null, "ASSET_VIEW")).thenReturn(true);
        when(assets.totalBytesForOrganization(orgId)).thenReturn(456L);

        assertEquals(456L, service.usage().usedBytes());
        verify(assets).totalBytesForOrganization(orgId);
        verify(assets, never()).totalBytesForOrganizationAndVisibleBranch(any(), any());
    }

    @Test
    void uploadUsesTheSessionSchoolAndASchoolPrefixedStorageKey() {
        when(authorization.hasUnrestrictedOrganizationPermission(userId, orgId, "ASSET_UPLOAD")).thenReturn(true);

        service.upload(new MockMultipartFile("file", "logo.png", "image/png", PNG), AssetCategory.LOGO, "Our logo", null);

        ArgumentCaptor<Asset> saved = ArgumentCaptor.forClass(Asset.class);
        verify(assets).saveAndFlush(saved.capture());
        assertEquals(orgId, saved.getValue().getOrganizationId());
        assertEquals(userId, saved.getValue().getUploadedBy());
        assertNull(saved.getValue().getBranchId());
        assertTrue(saved.getValue().getStorageKey().startsWith(orgId + "/"));
        assertEquals("Our logo", saved.getValue().getDisplayName());
        verify(storage).store(eq(saved.getValue().getStorageKey()), any());
    }

    @Test
    void reportCardImagesAcceptPdfSupportedFormatsAndRejectWebp() {
        service.uploadReportCardImage(
                new MockMultipartFile("file", "signature.png", "image/png", PNG), "Teacher signature");

        byte[] webp = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 0};
        assertThrows(IllegalArgumentException.class, () -> service.uploadReportCardImage(
                new MockMultipartFile("file", "signature.webp", "image/webp", webp), "Teacher signature"));

        verify(assets, times(1)).saveAndFlush(any());
        verify(storage, times(1)).store(anyString(), any());
    }

    @Test
    void uploadIsRejectedWhenTheSchoolQuotaWouldBeExceeded() {
        when(authorization.hasUnrestrictedOrganizationPermission(userId, orgId, "ASSET_UPLOAD")).thenReturn(true);
        when(assets.totalBytesForOrganization(orgId)).thenReturn(1024L * 1024 * 1024);

        assertThrows(ConflictException.class, () -> service.upload(
                new MockMultipartFile("file", "logo.png", "image/png", PNG), AssetCategory.LOGO, null, null));
        verify(storage, never()).store(anyString(), any());
    }

    @Test
    void logoMustBeSchoolWideAndAnImage() {
        Asset branchAsset = asset(UUID.randomUUID(), "image/png", 10);
        when(authorization.hasOrganizationPermission(eq(userId), eq(orgId), any(), eq("ASSET_VIEW"))).thenReturn(true);
        when(assets.findByIdAndOrganizationId(branchAsset.getId(), orgId)).thenReturn(Optional.of(branchAsset));
        assertThrows(IllegalArgumentException.class, () -> service.setLogo(branchAsset.getId()));

        Asset pdf = asset(null, "application/pdf", 10);
        when(assets.findByIdAndOrganizationId(pdf.getId(), orgId)).thenReturn(Optional.of(pdf));
        assertThrows(IllegalArgumentException.class, () -> service.setLogo(pdf.getId()));
        verify(branding, never()).saveAndFlush(any());
    }

    @Test
    void deletingTheLogoAssetAlsoClearsTheBranding() {
        Asset logo = asset(null, "image/png", 10);
        when(assets.findByIdAndOrganizationId(logo.getId(), orgId)).thenReturn(Optional.of(logo));
        OrganizationBranding b = new OrganizationBranding();
        b.setOrganizationId(orgId);
        b.setLogoAssetId(logo.getId());
        when(branding.findById(orgId)).thenReturn(Optional.of(b));

        service.delete(logo.getId());

        assertNull(b.getLogoAssetId());
        verify(assets).delete(logo);
        verify(storage).delete(logo.getStorageKey());
    }

    @Test
    void anInfectedUploadIsRejectedAndNothingIsStored() {
        when(authorization.hasUnrestrictedOrganizationPermission(userId, orgId, "ASSET_UPLOAD")).thenReturn(true);
        doThrow(new IllegalArgumentException("The file was rejected because it contains malware (Eicar)"))
                .when(scanner).assertClean(any());

        assertThrows(IllegalArgumentException.class, () -> service.upload(
                new MockMultipartFile("file", "logo.png", "image/png", PNG), AssetCategory.LOGO, null, null));
        verify(storage, never()).store(anyString(), any());
        verify(assets, never()).saveAndFlush(any());
    }

    @Test
    void unrelatedOrganizationScopeDoesNotMakeAnAssetUploadSchoolWide() {
        UUID branchId = UUID.randomUUID();
        BranchContext.setBranchId(branchId);
        when(authorization.hasOrganizationScope(userId, orgId)).thenReturn(true);
        when(authorization.hasUnrestrictedOrganizationPermission(userId, orgId, "ASSET_UPLOAD"))
                .thenReturn(false);
        when(authorization.hasPermission(userId, orgId, branchId, "ASSET_UPLOAD")).thenReturn(true);

        service.upload(new MockMultipartFile("file", "document.png", "image/png", PNG),
                AssetCategory.DOCUMENT, null, null);

        ArgumentCaptor<Asset> saved = ArgumentCaptor.forClass(Asset.class);
        verify(assets).saveAndFlush(saved.capture());
        assertEquals(branchId, saved.getValue().getBranchId());
    }

    @Test
    void unrelatedOrganizationScopeCannotAuthorizeUploadsToAnotherBranch() {
        UUID requestedBranch = UUID.randomUUID();
        when(branches.findByIdAndOrganizationId(requestedBranch, orgId))
                .thenReturn(Optional.of(mock(com.empuci.school_mgt_system.modules.organization.entity.Branch.class)));
        when(authorization.hasOrganizationScope(userId, orgId)).thenReturn(true);
        when(authorization.hasUnrestrictedOrganizationPermission(userId, orgId, "ASSET_UPLOAD"))
                .thenReturn(false);
        when(authorization.hasPermission(userId, orgId, requestedBranch, "ASSET_UPLOAD")).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.upload(
                new MockMultipartFile("file", "document.png", "image/png", PNG),
                AssetCategory.DOCUMENT, null, requestedBranch));
        verify(storage, never()).store(anyString(), any());
    }

    @Test
    void archiveImportStoresAnImportFileForTheSessionSchoolWithoutAPermissionCheck() {
        byte[] xlsx = {'P', 'K', 0x03, 0x04, 0, 0};

        service.archiveImport(new MockMultipartFile("file", "scores.xlsx", "application/octet-stream", xlsx),
                "Score upload", null);

        ArgumentCaptor<Asset> saved = ArgumentCaptor.forClass(Asset.class);
        verify(assets).saveAndFlush(saved.capture());
        assertEquals(orgId, saved.getValue().getOrganizationId());
        assertEquals(AssetCategory.IMPORT_FILE, saved.getValue().getCategory());
        assertEquals("Score upload - scores.xlsx", saved.getValue().getDisplayName());
        assertNull(saved.getValue().getBranchId());
        verify(scanner).assertClean(any());
        verifyNoInteractions(authorization);
    }

    @Test
    void archiveImportSkipsFilesThatAreNotSpreadsheets() {
        service.archiveImport(new MockMultipartFile("file", "notes.pdf", "application/pdf",
                "%PDF-1.7".getBytes()), "Score upload", null);

        verify(assets, never()).saveAndFlush(any());
        verify(storage, never()).store(anyString(), any());
    }

    @Test
    void archiveImportIgnoresABranchThatBelongsToAnotherSchool() {
        UUID foreignBranch = UUID.randomUUID();
        byte[] xlsx = {'P', 'K', 0x03, 0x04, 0, 0};

        service.archiveImport(new MockMultipartFile("file", "s.xlsx", "application/octet-stream", xlsx),
                "Student import", foreignBranch);

        ArgumentCaptor<Asset> saved = ArgumentCaptor.forClass(Asset.class);
        verify(assets).saveAndFlush(saved.capture());
        assertNull(saved.getValue().getBranchId());       // branchRepository mock finds nothing for this school
    }
}
