package com.empuci.school_mgt_system.modules.careers.recruitment.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.careers.application.entity.*;
import com.empuci.school_mgt_system.modules.careers.application.repository.*;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancy;
import com.empuci.school_mgt_system.modules.careers.vacancy.entity.CareerVacancyStatus;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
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
class SchoolRecruitmentApplicationServiceTest {

    @Mock CareerApplicationRepository applicationRepository;
    @Mock CareerApplicationDocumentRepository documentRepository;
    @Mock CareerApplicationStatusHistoryRepository historyRepository;
    @Mock CareerApplicationNoteRepository noteRepository;
    @Mock CareerApplicationReviewRepository reviewRepository;
    @Mock SecurityContextHelper securityContextHelper;
    @Mock AuthorizationService authorizationService;
    @Mock NotificationService notificationService;
    @Mock AuditService auditService;
    @Mock UserRepository userRepository;

    SchoolRecruitmentApplicationService service;

    @BeforeEach
    void setUp() {
        service = new SchoolRecruitmentApplicationService(applicationRepository, documentRepository, historyRepository,
                noteRepository, reviewRepository, securityContextHelper, authorizationService, notificationService,
                auditService, userRepository);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
        RecruitmentScopeContext.clear();
    }

    @Test
    void listUsesBranchScopeBeforePagination() {
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(applicationRepository.searchForOrganization(eq(orgId), eq(branchId), isNull(), isNull(), isNull(), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        var res = service.list(null, null, null, 0, 20);

        assertEquals(0, res.totalItems());
        verify(applicationRepository).searchForOrganization(eq(orgId), eq(branchId), isNull(), isNull(), isNull(), any(PageRequest.class));
    }

    @Test
    void getRejectsApplicationFromOtherBranch() {
        UUID orgId = UUID.randomUUID();
        UUID branchA = UUID.randomUUID();
        UUID branchB = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchA);

        CareerApplication app = buildApplication(orgId, branchB);
        when(applicationRepository.findByIdAndOrganizationId(app.getId(), orgId)).thenReturn(Optional.of(app));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.get(app.getId()));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void getRejectsWholeSchoolApplicationForBranchRestrictedUser() {
        UUID orgId = UUID.randomUUID();
        UUID branchA = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchA);

        CareerApplication app = buildApplication(orgId, null); // whole-school
        lenient().when(applicationRepository.findByIdAndOrganizationId(app.getId(), orgId)).thenReturn(Optional.of(app));
        lenient().when(securityContextHelper.getAuthenticatedUserId()).thenReturn(UUID.randomUUID());
        lenient().when(authorizationService.hasPermission(any(), eq(orgId), eq(branchA), eq(SchoolRecruitmentApplicationService.SCHOOL_WIDE_RECRUITMENT_PERMISSION))).thenReturn(false);
        lenient().when(authorizationService.hasPermission(any(), eq(orgId), isNull(), eq(SchoolRecruitmentApplicationService.SCHOOL_WIDE_RECRUITMENT_PERMISSION))).thenReturn(false);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.get(app.getId()));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void schoolWideUserCanAccessWholeSchoolApplication() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear(); // org-scope
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);

        CareerApplication app = buildApplication(orgId, null);
        when(applicationRepository.findByIdAndOrganizationId(app.getId(), orgId)).thenReturn(Optional.of(app));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null, SchoolRecruitmentApplicationService.SCHOOL_WIDE_RECRUITMENT_PERMISSION)).thenReturn(true);
        when(documentRepository.findByApplicationIdOrderByUploadedAtAsc(app.getId())).thenReturn(List.of());
        when(historyRepository.findByApplicationIdOrderByChangedAtDesc(app.getId())).thenReturn(List.of());

        var detail = service.get(app.getId());
        assertEquals(app.getId(), detail.id());
    }

    @Test
    void wholeSchoolApplicationIsDeniedWithoutExplicitAllCampusesScope() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();
        RecruitmentScopeContext.set(RecruitmentScopeContext.CURRENT_BRANCH);

        CareerApplication app = buildApplication(orgId, null);
        lenient().when(applicationRepository.findByIdAndOrganizationId(app.getId(), orgId)).thenReturn(Optional.of(app));
        lenient().when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(authorizationService.hasPermission(userId, orgId, null,
                SchoolRecruitmentApplicationService.SCHOOL_WIDE_RECRUITMENT_PERMISSION)).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.get(app.getId()));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void listWithoutBranchOrExplicitScopeIsDenied() {
        UUID orgId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();
        RecruitmentScopeContext.set(RecruitmentScopeContext.CURRENT_BRANCH);
        UUID userId = UUID.randomUUID();
        lenient().when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);

        assertThrows(ResponseStatusException.class, () -> service.list(null, null, null, 0, 20));
        verify(applicationRepository, never()).searchForOrganization(any(), any(), any(), any(), any(), any());
    }

    @Test
    void allCampusesListReturnsTotalsForSchoolWideUser() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null,
                SchoolRecruitmentApplicationService.SCHOOL_WIDE_RECRUITMENT_PERMISSION)).thenReturn(true);
        when(applicationRepository.searchForOrganization(eq(orgId), isNull(), isNull(), isNull(), isNull(), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        var res = service.list(null, null, null, 0, 20);
        assertEquals(0, res.totalItems());
        assertEquals(0, res.totalPages());
    }

    private CareerApplication buildApplication(UUID orgId, UUID branchId) {
        Organization org = Organization.builder().id(orgId).name("School").build();
        Branch branch = branchId == null ? null : Branch.builder().id(branchId).organization(org).name("B").build();
        CareerVacancy vacancy = CareerVacancy.builder().id(UUID.randomUUID()).organization(org).branch(branch).title("Teacher").description("d").employmentType("FULL_TIME").status(CareerVacancyStatus.PUBLISHED).build();
        CareerCandidateAccount candidate = CareerCandidateAccount.builder().id(UUID.randomUUID()).emailNormalized("c@b.com").firstName("C").lastName("D").passwordHash("h").active(true).build();
        return CareerApplication.builder().id(UUID.randomUUID()).organization(org).branch(branch).vacancy(vacancy).candidate(candidate)
                .status(CareerApplicationStatus.SUBMITTED).submittedAt(Instant.now()).build();
    }
}
