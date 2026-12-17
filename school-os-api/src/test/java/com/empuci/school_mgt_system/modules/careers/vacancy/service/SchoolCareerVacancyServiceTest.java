package com.empuci.school_mgt_system.modules.careers.vacancy.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.careers.vacancy.dto.CareerVacancyRequest;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancy;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancyStatus;
import com.empuci.school_mgt_system.modules.careers.vacancy.repository.CareerVacancyRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.organization.repository.OrganizationRepository;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SchoolCareerVacancyServiceTest {

    @Mock CareerVacancyRepository vacancyRepository;
    @Mock OrganizationRepository organizationRepository;
    @Mock BranchRepository branchRepository;
    @Mock SecurityContextHelper securityContextHelper;
    @Mock AuthorizationService authorizationService;

    SchoolCareerVacancyService service;

    @BeforeEach
    void setUp() {
        service = new SchoolCareerVacancyService(vacancyRepository, organizationRepository, branchRepository,
                securityContextHelper, authorizationService);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
        RecruitmentScopeContext.clear();
    }

    @Test
    void listUsesActiveBranchScopeBeforePagination() {
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(vacancyRepository.searchForOrganization(eq(orgId), eq(branchId), isNull(), isNull(), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        var result = service.list(null, null, 0, 20);

        assertEquals(0, result.totalItems());
        verify(vacancyRepository).searchForOrganization(eq(orgId), eq(branchId), isNull(), isNull(), any(PageRequest.class));
    }

    @Test
    void getRejectsVacancyFromAnotherBranch() {
        UUID orgId = UUID.randomUUID();
        UUID branchA = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchA);
        CareerVacancy vacancy = vacancy(orgId, UUID.randomUUID());
        when(vacancyRepository.findByIdAndOrganizationId(vacancy.getId(), orgId)).thenReturn(Optional.of(vacancy));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.get(vacancy.getId()));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void crossTenantVacancyIsNotFound() {
        UUID orgId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(UUID.randomUUID());
        UUID otherVacancyId = UUID.randomUUID();
        when(vacancyRepository.findByIdAndOrganizationId(otherVacancyId, orgId)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.get(otherVacancyId));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void wholeSchoolVacancyIsDeniedWithoutExplicitAllCampusesScope() {
        UUID orgId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();
        RecruitmentScopeContext.set(RecruitmentScopeContext.CURRENT_BRANCH);
        CareerVacancy vacancy = vacancy(orgId, null);
        when(vacancyRepository.findByIdAndOrganizationId(vacancy.getId(), orgId)).thenReturn(Optional.of(vacancy));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.get(vacancy.getId()));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verifyNoInteractions(authorizationService);
    }

    @Test
    void allCampusesScopeAllowsSchoolWideCreate() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        Organization org = Organization.builder().id(orgId).name("School").build();
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null,
                SchoolCareerVacancyService.SCHOOL_WIDE_RECRUITMENT_PERMISSION)).thenReturn(true);
        when(vacancyRepository.save(any(CareerVacancy.class))).thenAnswer(i -> i.getArgument(0));

        var created = service.create(request(null));

        assertEquals(CareerVacancyStatus.DRAFT, created.status());
        assertNull(created.branchId());
    }

    @Test
    void branchVacancyCannotBeCreatedForAnotherBranch() {
        UUID orgId = UUID.randomUUID();
        UUID branchA = UUID.randomUUID();
        UUID branchB = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchA);
        Organization org = Organization.builder().id(orgId).name("School").build();
        Branch other = Branch.builder().id(branchB).organization(org).name("B").build();
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(branchRepository.findById(branchB)).thenReturn(Optional.of(other));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.create(request(branchB)));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void branchVacancyCannotBeCreatedWithoutActiveBranchOrAllCampusesScope() {
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();
        RecruitmentScopeContext.set(RecruitmentScopeContext.CURRENT_BRANCH);
        Organization org = Organization.builder().id(orgId).name("School").build();
        Branch branch = Branch.builder().id(branchId).organization(org).name("B").build();
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(branchRepository.findById(branchId)).thenReturn(Optional.of(branch));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.create(request(branchId)));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(vacancyRepository, never()).save(any(CareerVacancy.class));
        verifyNoInteractions(authorizationService);
    }

    @Test
    void allCampusesPermissionAllowsExplicitBranchVacancyWithoutActiveBranch() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        Organization org = Organization.builder().id(orgId).name("School").build();
        Branch branch = Branch.builder().id(branchId).organization(org).name("B").build();
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(branchRepository.findById(branchId)).thenReturn(Optional.of(branch));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null,
                SchoolCareerVacancyService.SCHOOL_WIDE_RECRUITMENT_PERMISSION)).thenReturn(true);
        when(vacancyRepository.save(any(CareerVacancy.class))).thenAnswer(i -> i.getArgument(0));

        var created = service.create(request(branchId));

        assertEquals(branchId, created.branchId());
    }

    private CareerVacancyRequest request(UUID branchId) {
        return new CareerVacancyRequest("Teacher", "Arts", "Teaching", "FULL_TIME", "ON_SITE", "Main campus",
                "Summary", "Description", "Requirements", "Responsibilities", branchId, Instant.now().plusSeconds(86400));
    }

    private CareerVacancy vacancy(UUID orgId, UUID branchId) {
        Organization org = Organization.builder().id(orgId).name("School").build();
        Branch branch = branchId == null ? null : Branch.builder().id(branchId).organization(org).name("B").build();
        return CareerVacancy.builder().id(UUID.randomUUID()).organization(org).branch(branch).title("Teacher")
                .description("Description").employmentType("FULL_TIME").status(CareerVacancyStatus.PUBLISHED)
                .publishedAt(Instant.now().minusSeconds(60)).build();
    }
}
