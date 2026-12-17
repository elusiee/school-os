package com.empuci.school_mgt_system.modules.reports.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.reports.entity.ReportJob;
import com.empuci.school_mgt_system.modules.reports.repository.ReportJobRepository;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportJobServiceResourceScopeTest {
    private final ReportJobRepository jobs = mock(ReportJobRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final BranchRepository branches = mock(BranchRepository.class);
    private final SecurityContextHelper security = mock(SecurityContextHelper.class);
    private final AuditService audit = mock(AuditService.class);
    private final PlanEntitlementService entitlements = mock(PlanEntitlementService.class);
    private final AuthorizationService authorization = mock(AuthorizationService.class);
    private final ReportJobService service = new ReportJobService(jobs, users, branches, security, audit, entitlements, authorization);

    private final UUID orgId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID allowedSectionId = UUID.randomUUID();
    private final UUID otherStudentId = UUID.randomUUID();
    private final UUID otherSectionId = UUID.randomUUID();
    private final UUID jobId = UUID.randomUUID();

    @BeforeEach void setUp() {
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(security.getAuthenticatedUserId()).thenReturn(userId);
    }

    @AfterEach void cleanup() {
        TenantContext.clear();
        BranchContext.clear();
    }

    private ReportJob job(String parameters) {
        Organization org = Organization.builder().id(orgId).name("School").slug("school").build();
        Branch branch = Branch.builder().id(branchId).name("Main").build();
        return ReportJob.builder().id(jobId).organization(org).branch(branch)
                .reportType("STUDENTS").parameters(parameters).build();
    }

    private void stubViewAccess(ResourceAccess sections, ResourceAccess students) {
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "REPORT_VIEW", ResourceType.CLASS_SECTION))
                .thenReturn(sections);
        when(authorization.getAccessibleResourceIds(userId, orgId, branchId, "REPORT_VIEW", ResourceType.STUDENT))
                .thenReturn(students);
    }

    @Test
    void scopedCallerCannotReadJobForAnotherStudentsSection() {
        when(jobs.findById(jobId)).thenReturn(Optional.of(job(
                "{\"studentId\":\"" + otherStudentId + "\",\"classSectionId\":\"" + otherSectionId + "\"}")));
        stubViewAccess(new ResourceAccess(false, Set.of(allowedSectionId)),
                new ResourceAccess(false, Set.of()));

        ResponseStatusException thrown = catchThrowableOfType(ResponseStatusException.class,
                () -> service.get(jobId));

        assertThat(thrown).isNotNull();
        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void listHidesJobsOutsideScopedGrants() {
        ReportJob scopedOut = job("{\"studentId\":\"" + otherStudentId + "\"}");
        ReportJob metadataOnly = job("{\"term\":\"2026-W1\"}");
        when(jobs.findByOrganizationIdAndBranchId(orgId, branchId, PageRequest.of(0, 200)))
                .thenReturn(new PageImpl<>(List.of(scopedOut, metadataOnly)));
        stubViewAccess(new ResourceAccess(false, Set.of(allowedSectionId)),
                new ResourceAccess(false, Set.of()));

        var page = service.list(PageRequest.of(0, 20));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().getFirst().reportType()).isEqualTo("STUDENTS");
        assertThat(page.getTotalElements()).isEqualTo(1);
    }

    @Test
    void listCountsAndPagesOnlyVisibleJobsAcrossRepositoryBatches() {
        List<ReportJob> firstBatch = java.util.stream.IntStream.range(0, 200)
                .mapToObj(index -> job("{\"studentId\":\"" + otherStudentId + "\"}"))
                .toList();
        ReportJob firstVisible = job("{\"term\":\"2026-W1\"}");
        ReportJob secondVisible = job("{\"term\":\"2026-W2\"}");
        when(jobs.findByOrganizationIdAndBranchId(orgId, branchId, PageRequest.of(0, 200)))
                .thenReturn(new PageImpl<>(firstBatch, PageRequest.of(0, 200), 202));
        when(jobs.findByOrganizationIdAndBranchId(orgId, branchId, PageRequest.of(1, 200)))
                .thenReturn(new PageImpl<>(List.of(firstVisible, secondVisible), PageRequest.of(1, 200), 202));
        stubViewAccess(new ResourceAccess(false, Set.of(allowedSectionId)),
                new ResourceAccess(false, Set.of()));

        var page = service.list(PageRequest.of(1, 1));

        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().getFirst().parameters()).isEqualTo("{\"term\":\"2026-W2\"}");
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    void orgWideCallerStillReadsJobForAnotherSection() {
        when(jobs.findById(jobId)).thenReturn(Optional.of(job(
                "{\"classSectionId\":\"" + otherSectionId + "\"}")));
        stubViewAccess(new ResourceAccess(true, Set.of()), new ResourceAccess(true, Set.of()));

        assertThat(service.get(jobId).id()).isEqualTo(jobId);
    }

    @Test
    void scopedCallerMustHaveAccessToEveryReferencedResource() {
        when(jobs.findById(jobId)).thenReturn(Optional.of(job(
                "{\"studentId\":\"" + otherStudentId + "\",\"classSectionId\":\"" + allowedSectionId + "\"}")));
        stubViewAccess(new ResourceAccess(false, Set.of(allowedSectionId)),
                new ResourceAccess(false, Set.of()));

        ResponseStatusException thrown = catchThrowableOfType(ResponseStatusException.class,
                () -> service.get(jobId));

        assertThat(thrown).isNotNull();
        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void scopedReportJobIsDeniedWhenActorContextIsMissing() {
        when(jobs.findById(jobId)).thenReturn(Optional.of(job(
                "{\"studentId\":\"" + otherStudentId + "\"}")));
        when(security.getAuthenticatedUserId()).thenReturn(null);

        ResponseStatusException thrown = catchThrowableOfType(ResponseStatusException.class,
                () -> service.get(jobId));

        assertThat(thrown).isNotNull();
        assertThat(thrown.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
