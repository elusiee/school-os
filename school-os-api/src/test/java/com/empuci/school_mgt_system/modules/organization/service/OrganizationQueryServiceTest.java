package com.empuci.school_mgt_system.modules.organization.service;

import com.empuci.school_mgt_system.modules.organization.dto.response.BranchResponse;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrganizationQueryServiceTest {

    private final UUID organizationId = UUID.randomUUID();
    private final UUID mainBranchId = UUID.randomUUID();
    private final UUID annexBranchId = UUID.randomUUID();

    private final OrganizationRepository organizationRepository =
            mock(OrganizationRepository.class);
    private final BranchRepository branchRepository = mock(BranchRepository.class);
    private final OrganizationQueryService service =
            new OrganizationQueryService(organizationRepository, branchRepository);

    @AfterEach
    void clearTenantContext() {
        TenantContext.clear();
    }

    private Organization organization(UUID id, String name, String slug) {
        return Organization.builder()
                .id(id)
                .name(name)
                .slug(slug)
                .build();
    }

    private Branch branch(UUID id, String name, Organization organization) {
        return Branch.builder()
                .id(id)
                .name(name)
                .code(name.toUpperCase().replace(" ", "-"))
                .organization(organization)
                .isDefault(id.equals(mainBranchId))
                .address(name + " address")
                .timezone("Africa/Lagos")
                .build();
    }

    @Test
    void branchMetadataIsOrganizationScopedAndReadableAcrossBranches() {
        // BRANCH_VIEW is a school-level permission. A user assigned to Main may
        // read Annex metadata because BranchResponse contains only campus
        // reference data, not student, staff or finance records.
        TenantContext.setOrganizationId(organizationId);
        Organization greenfield = organization(organizationId, "Greenfield", "greenfield");
        Branch annex = branch(annexBranchId, "Annex Campus", greenfield);
        when(branchRepository.findByIdAndOrganizationId(annexBranchId, organizationId))
                .thenReturn(Optional.of(annex));

        BranchResponse response = service.getBranchById(annexBranchId);

        assertThat(response.id()).isEqualTo(annexBranchId);
        assertThat(response.name()).isEqualTo("Annex Campus");
        assertThat(response.organization().id()).isEqualTo(organizationId);
        verify(branchRepository).findByIdAndOrganizationId(annexBranchId, organizationId);
    }

    @Test
    void branchListReturnsEveryBranchInsideTheOrganization() {
        TenantContext.setOrganizationId(organizationId);
        Organization greenfield = organization(organizationId, "Greenfield", "greenfield");
        when(branchRepository.findByOrganizationId(organizationId)).thenReturn(List.of(
                branch(mainBranchId, "Main Campus", greenfield),
                branch(annexBranchId, "Annex Campus", greenfield)
        ));

        List<BranchResponse> branches = service.getAllBranches();

        assertThat(branches)
                .extracting(BranchResponse::id)
                .containsExactly(mainBranchId, annexBranchId);
    }

    @Test
    void branchMetadataFromAnotherOrganizationIsNotVisible() {
        TenantContext.setOrganizationId(organizationId);
        UUID riversideOrganizationId = UUID.randomUUID();
        Organization riverside = organization(
                riversideOrganizationId, "Riverside", "riverside");
        Branch foreignBranch = branch(UUID.randomUUID(), "Riverside Campus", riverside);
        when(branchRepository.findByIdAndOrganizationId(
                foreignBranch.getId(), organizationId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getBranchById(foreignBranch.getId()))
                .hasMessageContaining("inside your organization domain");
        verify(branchRepository).findByIdAndOrganizationId(
                foreignBranch.getId(), organizationId);
    }

    @Test
    void publicPreloaderIsStrictlyScopedBySlugAndMasksLogoUnlessCustom() {
        Organization sunrise = Organization.builder()
                .id(UUID.randomUUID())
                .name("Sunrise Academy")
                .slug("sunrise")
                .brandingConfig(java.util.Map.of(
                        "theme", java.util.Map.of("primaryColor", "#1e3a8a"),
                        "assets", java.util.Map.of("logo", "/assets/sunrise.png"),
                        "preloader", java.util.Map.of(
                                "mode", "CUSTOM",
                                "name", "Sunrise Portal",
                                "variant", "PULSE",
                                "showSchoolLogo", true
                        )
                ))
                .build();
        Organization riverside = Organization.builder()
                .id(UUID.randomUUID())
                .name("Riverside School")
                .slug("riverside")
                .brandingConfig(java.util.Map.of(
                        "assets", java.util.Map.of("logo", "/assets/riverside.png"),
                        "preloader", java.util.Map.of("mode", "INHERIT", "showSchoolLogo", true)
                ))
                .build();

        when(organizationRepository.findBySlug("sunrise")).thenReturn(Optional.of(sunrise));
        when(organizationRepository.findBySlug("riverside")).thenReturn(Optional.of(riverside));
        when(organizationRepository.findBySlug("unknown")).thenReturn(Optional.empty());

        var sunriseCfg = service.getPublicPreloaderBySlug("sunrise");
        assertThat(sunriseCfg).isNotNull();
        assertThat(sunriseCfg.mode()).isEqualTo("CUSTOM");
        assertThat(sunriseCfg.name()).isEqualTo("Sunrise Portal");
        assertThat(sunriseCfg.accentColor()).isEqualTo("#1e3a8a");
        assertThat(sunriseCfg.schoolLogo()).isEqualTo("/assets/sunrise.png");

        var riversideCfg = service.getPublicPreloaderBySlug("riverside");
        assertThat(riversideCfg).isNotNull();
        assertThat(riversideCfg.mode()).isEqualTo("INHERIT");
        assertThat(riversideCfg.schoolLogo()).isNull();
        assertThat(riversideCfg.schoolName()).isNull();

        assertThat(service.getPublicPreloaderBySlug("unknown")).isNull();
    }
}
