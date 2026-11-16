package com.empuci.school_mgt_system.modules.media;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.media.entity.Asset;
import com.empuci.school_mgt_system.modules.media.entity.OrganizationBranding;
import com.empuci.school_mgt_system.modules.media.repository.AssetRepository;
import com.empuci.school_mgt_system.modules.media.repository.OrganizationBrandingRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService.AssetContent;
import com.empuci.school_mgt_system.modules.media.service.PublicBrandingService;
import com.empuci.school_mgt_system.modules.media.storage.AssetStorage;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class PublicBrandingServiceTest {

    private final UUID orgId = UUID.randomUUID();
    private final byte[] png = {(byte) 0x89, 'P', 'N', 'G'};

    private OrganizationRepository organizations;
    private OrganizationBrandingRepository brandings;
    private AssetRepository assets;
    private AssetStorage storage;
    private PublicBrandingService service;

    @BeforeEach
    void setUp() {
        organizations = mock(OrganizationRepository.class);
        brandings = mock(OrganizationBrandingRepository.class);
        assets = mock(AssetRepository.class);
        storage = mock(AssetStorage.class);
        service = new PublicBrandingService(organizations, brandings, assets, storage);
        ReflectionTestUtils.setField(service, "enabled", true);
    }

    private Organization school() {
        Organization o = mock(Organization.class);
        when(o.getId()).thenReturn(orgId);
        return o;
    }

    private Asset logo(String contentType) {
        Asset a = new Asset();
        a.setId(UUID.randomUUID());
        a.setOrganizationId(orgId);
        a.setContentType(contentType);
        a.setOriginalFilename("logo.png");
        a.setStorageKey(orgId + "/" + UUID.randomUUID());
        a.setSha256("abc");
        return a;
    }

    private void brandingPointsTo(Asset asset) {
        OrganizationBranding b = new OrganizationBranding();
        b.setOrganizationId(orgId);
        b.setLogoAssetId(asset.getId());
        when(brandings.findById(orgId)).thenReturn(Optional.of(b));
        when(assets.findByIdAndOrganizationId(asset.getId(), orgId)).thenReturn(Optional.of(asset));
        when(storage.read(asset.getStorageKey())).thenReturn(png);
    }

    @Test
    void returnsTheLogoOfTheSchoolInTheUrl() {
        Organization school = school();
        when(organizations.findBySlug("greenfield")).thenReturn(Optional.of(school));
        brandingPointsTo(logo("image/png"));

        AssetContent content = service.logoForSlug("Greenfield");

        assertArrayEquals(png, content.bytes());
        assertEquals("image/png", content.contentType());
    }

    @Test
    void theLogoIsAlwaysLoadedWithTheSchoolsOwnId() {
        Organization school = school();
        when(organizations.findBySlug("greenfield")).thenReturn(Optional.of(school));
        Asset asset = logo("image/png");
        brandingPointsTo(asset);

        service.logoForSlug("greenfield");

        verify(assets).findByIdAndOrganizationId(asset.getId(), orgId);
        verify(assets, never()).findById(any());
    }

    @Test
    void unknownSchoolNoLogoAndOddSlugsAllLookTheSame() {
        when(organizations.findBySlug("nope")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.logoForSlug("nope"));

        Organization school = school();
        when(organizations.findBySlug("nologo")).thenReturn(Optional.of(school));
        when(brandings.findById(orgId)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.logoForSlug("nologo"));

        assertThrows(ResourceNotFoundException.class, () -> service.logoForSlug("../etc/passwd"));
        assertThrows(ResourceNotFoundException.class, () -> service.logoForSlug(null));
        verify(organizations, never()).findBySlug("../etc/passwd");
    }

    @Test
    void neverServesAnythingThatIsNotAnImageLogo() {
        Organization school = school();
        when(organizations.findBySlug("greenfield")).thenReturn(Optional.of(school));
        brandingPointsTo(logo("application/pdf"));

        assertThrows(ResourceNotFoundException.class, () -> service.logoForSlug("greenfield"));
        verify(storage, never()).read(anyString());
    }

    @Test
    void canBeSwitchedOff() {
        ReflectionTestUtils.setField(service, "enabled", false);

        assertThrows(ResourceNotFoundException.class, () -> service.logoForSlug("greenfield"));
        verifyNoInteractions(organizations);
    }
}
