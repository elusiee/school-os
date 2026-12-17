package com.empuci.school_mgt_system.modules.careers.interview.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.careers.application.repository.CareerApplicationRepository;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import com.empuci.school_mgt_system.modules.careers.interview.entity.*;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewInterviewerRepository;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewRepository;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewStatusHistoryRepository;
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
class CareerInterviewServiceTest {

    @Mock CareerInterviewRepository interviewRepository;
    @Mock CareerInterviewInterviewerRepository interviewerRepository;
    @Mock CareerInterviewStatusHistoryRepository historyRepository;
    @Mock CareerApplicationRepository applicationRepository;
    @Mock SecurityContextHelper securityContextHelper;
    @Mock AuthorizationService authorizationService;
    @Mock UserRepository userRepository;
    @Mock NotificationService notificationService;
    @Mock AuditService auditService;

    CareerInterviewService service;

    @BeforeEach
    void setUp() {
        service = new CareerInterviewService(
                interviewRepository, interviewerRepository, historyRepository,
                applicationRepository, securityContextHelper, authorizationService,
                userRepository, notificationService, auditService);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
        RecruitmentScopeContext.clear();
    }

    private CareerApplication app(UUID orgId, UUID branchId) {
        Organization org = Organization.builder().id(orgId).name("S").build();
        Branch b = branchId == null ? null : Branch.builder().id(branchId).organization(org).name("B").build();
        CareerCandidateAccount cand = CareerCandidateAccount.builder().id(UUID.randomUUID()).emailNormalized("c@x.com").firstName("C").lastName("D").passwordHash("h").active(true).build();
        return CareerApplication.builder().id(UUID.randomUUID()).organization(org).branch(b).candidate(cand).build();
    }

    private CareerInterview interview(CareerApplication app) {
        return CareerInterview.builder().id(UUID.randomUUID()).application(app)
                .organization(app.getOrganization()).branch(app.getBranch())
                .mode(CareerInterviewMode.PHONE).status(CareerInterviewStatus.SCHEDULED)
                .scheduledStartAt(Instant.now()).scheduledEndAt(Instant.now().plusSeconds(1800))
                .timezone("UTC").build();
    }

    private void grantAssignedInterviewView(UUID userId, UUID orgId, UUID branchId) {
        lenient().when(authorizationService.hasPermission(userId, orgId, branchId, CareerInterviewService.INTERVIEW_MANAGE)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerInterviewService.INTERVIEW_MANAGE)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, branchId, CareerInterviewService.INTERVIEW_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerInterviewService.INTERVIEW_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, branchId, CareerInterviewService.INTERVIEW_ASSIGNED_VIEW)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerInterviewService.INTERVIEW_ASSIGNED_VIEW)).thenReturn(false);
    }

    @Test
    void candidateCannotAccessOtherCandidatesInterview() {
        UUID orgId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        CareerApplication a = app(orgId, null);
        CareerCandidateAccount other = CareerCandidateAccount.builder().id(UUID.randomUUID()).emailNormalized("o@x.com").firstName("O").lastName("T").passwordHash("h").active(true).build();
        a.setCandidate(other);
        CareerInterview i = CareerInterview.builder().id(UUID.randomUUID()).application(a).organization(a.getOrganization()).branch(null).mode(CareerInterviewMode.ONLINE).status(CareerInterviewStatus.SCHEDULED).scheduledStartAt(Instant.now()).scheduledEndAt(Instant.now().plusSeconds(3600)).timezone("UTC").build();
        when(interviewRepository.findByIdAndOrganizationId(i.getId(), orgId)).thenReturn(Optional.of(i));
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        lenient().when(authorizationService.hasPermission(any(), eq(orgId), isNull(), eq(CareerInterviewService.SCHOOL_WIDE_PERMISSION))).thenReturn(true);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.getForCandidate(i.getId(), UUID.randomUUID()));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void assignedInterviewerCannotViewUnassignedInterview() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(UUID.randomUUID());
        CareerApplication a = app(orgId, BranchContext.getBranchId());
        CareerInterview i = CareerInterview.builder().id(UUID.randomUUID()).application(a).organization(a.getOrganization()).branch(a.getBranch()).mode(CareerInterviewMode.PHONE).status(CareerInterviewStatus.SCHEDULED).scheduledStartAt(Instant.now()).scheduledEndAt(Instant.now().plusSeconds(1800)).timezone("UTC").build();
        when(interviewRepository.findByIdAndOrganizationId(i.getId(), orgId)).thenReturn(Optional.of(i));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerInterviewService.INTERVIEW_MANAGE)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerInterviewService.INTERVIEW_MANAGE)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerInterviewService.INTERVIEW_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerInterviewService.INTERVIEW_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerInterviewService.INTERVIEW_ASSIGNED_VIEW)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerInterviewService.INTERVIEW_ASSIGNED_VIEW)).thenReturn(false);
        when(interviewerRepository.existsByInterviewIdAndUserId(i.getId(), userId)).thenReturn(false);
        assertThrows(ResponseStatusException.class, () -> service.get(i.getId()));
    }

    @Test
    void assignedInterviewerCanViewAssignedInterview() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(UUID.randomUUID());
        CareerApplication a = app(orgId, BranchContext.getBranchId());
        CareerInterview i = CareerInterview.builder().id(UUID.randomUUID()).application(a).organization(a.getOrganization()).branch(a.getBranch()).mode(CareerInterviewMode.PHONE).status(CareerInterviewStatus.SCHEDULED).scheduledStartAt(Instant.now()).scheduledEndAt(Instant.now().plusSeconds(1800)).timezone("UTC").build();
        when(interviewRepository.findByIdAndOrganizationId(i.getId(), orgId)).thenReturn(Optional.of(i));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerInterviewService.INTERVIEW_MANAGE)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerInterviewService.INTERVIEW_MANAGE)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerInterviewService.INTERVIEW_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerInterviewService.INTERVIEW_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerInterviewService.INTERVIEW_ASSIGNED_VIEW)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerInterviewService.INTERVIEW_ASSIGNED_VIEW)).thenReturn(false);
        when(interviewerRepository.existsByInterviewIdAndUserId(i.getId(), userId)).thenReturn(true);
        assertDoesNotThrow(() -> service.get(i.getId()));
    }

    @Test
    void assignedInterviewerOnlySeesTheirInterviewsInApplicationList() {
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        CareerApplication application = app(orgId, branchId);
        CareerInterview assigned = interview(application);
        CareerInterview unassigned = interview(application);

        when(applicationRepository.findByIdAndOrganizationId(application.getId(), orgId))
                .thenReturn(Optional.of(application));
        when(interviewRepository.findByApplicationIdOrderByScheduledStartAtDesc(application.getId()))
                .thenReturn(List.of(assigned, unassigned));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        grantAssignedInterviewView(userId, orgId, branchId);
        when(interviewerRepository.findByUserIdAndInterview_IdIn(eq(userId), anyCollection()))
                .thenReturn(List.of(CareerInterviewInterviewer.builder().interview(assigned).userId(userId).build()));

        assertEquals(List.of(assigned), service.listForApplication(application.getId()));
    }

    @Test
    void assignedInterviewerOnlySeesTheirInterviewsInSchoolList() {
        UUID orgId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        CareerApplication application = app(orgId, branchId);
        CareerInterview assigned = interview(application);
        CareerInterview unassigned = interview(application);
        Instant from = Instant.now();
        Instant to = from.plusSeconds(86400);

        when(interviewRepository.findSchoolWindow(orgId, branchId, from, to))
                .thenReturn(List.of(assigned, unassigned));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        grantAssignedInterviewView(userId, orgId, branchId);
        when(interviewerRepository.findByUserIdAndInterview_IdIn(eq(userId), anyCollection()))
                .thenReturn(List.of(CareerInterviewInterviewer.builder().interview(assigned).userId(userId).build()));

        assertEquals(List.of(assigned), service.listSchoolInterviews(from, to));
    }

    @Test
    void rescheduleCreatesReplacementAndMarksOldRescheduled() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(UUID.randomUUID());
        CareerApplication a = app(orgId, BranchContext.getBranchId());
        CareerInterview old = CareerInterview.builder().id(UUID.randomUUID()).application(a).organization(a.getOrganization()).branch(a.getBranch())
                .mode(CareerInterviewMode.ONLINE).status(CareerInterviewStatus.SCHEDULED)
                .scheduledStartAt(Instant.now()).scheduledEndAt(Instant.now().plusSeconds(3600)).timezone("UTC").build();
        when(interviewRepository.findByIdAndOrganizationId(old.getId(), orgId)).thenReturn(Optional.of(old));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerInterviewService.INTERVIEW_MANAGE)).thenReturn(true);
        when(interviewRepository.save(any(CareerInterview.class))).thenAnswer(inv -> inv.getArgument(0));
        when(interviewerRepository.findByInterviewId(any())).thenReturn(List.of());
        var req = new com.empuci.school_mgt_system.modules.careers.interview.dto.InterviewRescheduleRequest(
                CareerInterviewMode.ONLINE, Instant.now().plusSeconds(7200), Instant.now().plusSeconds(10800), "UTC",
                null, null, null, null, null, List.of(), "note");
        CareerInterview replacement = service.reschedule(old.getId(), req);
        assertEquals(CareerInterviewStatus.RESCHEDULED, old.getStatus());
        assertEquals(replacement.getSupersedesInterviewId(), old.getId());
        assertEquals(old.getId(), replacement.getSupersedesInterviewId());
    }

    @Test
    void branchRestrictedCannotAccessOtherBranchInterview() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(UUID.randomUUID()); // active branch A
        Branch otherBranch = Branch.builder().id(UUID.randomUUID()).organization(Organization.builder().id(orgId).name("S").build()).name("Other").build();
        CareerApplication a = app(orgId, otherBranch.getId());
        a.setBranch(otherBranch);
        CareerInterview i = CareerInterview.builder().id(UUID.randomUUID()).application(a).organization(a.getOrganization()).branch(otherBranch)
                .mode(CareerInterviewMode.ONLINE).status(CareerInterviewStatus.SCHEDULED)
                .scheduledStartAt(Instant.now()).scheduledEndAt(Instant.now().plusSeconds(3600)).timezone("UTC").build();
        when(interviewRepository.findByIdAndOrganizationId(i.getId(), orgId)).thenReturn(Optional.of(i));
        lenient().when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> service.get(i.getId()));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void allCampusesListDeniedWithoutSchoolWidePermission() {
        UUID orgId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        UUID userId = UUID.randomUUID();
        lenient().when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(authorizationService.hasPermission(eq(userId), eq(orgId), isNull(), eq(CareerInterviewService.SCHOOL_WIDE_PERMISSION))).thenReturn(false);
        lenient().when(authorizationService.hasPermission(eq(userId), eq(orgId), any(), eq(CareerInterviewService.SCHOOL_WIDE_PERMISSION))).thenReturn(false);
        assertThrows(ResponseStatusException.class, () -> service.listSchoolInterviews(Instant.now(), Instant.now().plusSeconds(86400)));
    }

    @Test
    void allCampusesListAllowedWithSchoolWidePermission() {
        UUID orgId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        UUID userId = UUID.randomUUID();
        lenient().when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(authorizationService.hasPermission(eq(userId), eq(orgId), isNull(), eq(CareerInterviewService.SCHOOL_WIDE_PERMISSION))).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerInterviewService.INTERVIEW_VIEW)).thenReturn(true);
        when(interviewRepository.findSchoolWindow(eq(orgId), isNull(), any(), any())).thenReturn(List.of());
        assertDoesNotThrow(() -> service.listSchoolInterviews(Instant.now(), Instant.now().plusSeconds(86400)));
    }

    @Test
    void assignedInterviewerCannotManageWithoutManagePermission() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(UUID.randomUUID());
        CareerApplication a = app(orgId, BranchContext.getBranchId());
        CareerInterview i = CareerInterview.builder().id(UUID.randomUUID()).application(a).organization(a.getOrganization()).branch(a.getBranch())
                .mode(CareerInterviewMode.ONLINE).status(CareerInterviewStatus.SCHEDULED)
                .scheduledStartAt(Instant.now()).scheduledEndAt(Instant.now().plusSeconds(3600)).timezone("UTC").build();
        when(interviewRepository.findByIdAndOrganizationId(i.getId(), orgId)).thenReturn(Optional.of(i));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerInterviewService.INTERVIEW_MANAGE)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerInterviewService.INTERVIEW_MANAGE)).thenReturn(false);
        assertThrows(ResponseStatusException.class, () -> service.cancel(i.getId(), new com.empuci.school_mgt_system.modules.careers.interview.dto.InterviewCancelRequest("r", "m")));
    }

    @Test
    void schoolListWithoutBranchRequiresAllCampusesAndSchoolWide() {
        UUID orgId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.clear();
        RecruitmentScopeContext.set(RecruitmentScopeContext.CURRENT_BRANCH);
        lenient().when(securityContextHelper.getAuthenticatedUserId()).thenReturn(UUID.randomUUID());
        assertThrows(ResponseStatusException.class, () -> service.listSchoolInterviews(Instant.now(), Instant.now().plusSeconds(86400)));
    }

    @Test
    void candidateDtoDoesNotExposeInternalFields() {
        UUID orgId = UUID.randomUUID();
        CareerApplication a = app(orgId, null);
        CareerInterview i = CareerInterview.builder().id(UUID.randomUUID()).application(a).organization(a.getOrganization()).branch(null)
                .mode(CareerInterviewMode.ONLINE).status(CareerInterviewStatus.SCHEDULED)
                .scheduledStartAt(Instant.now()).scheduledEndAt(Instant.now().plusSeconds(3600)).timezone("UTC")
                .internalNotes("SECRET_INTERNAL")
                .cancellationMessageForCandidate("shown to candidate msg")
                .build();
        var dto = com.empuci.school_mgt_system.modules.careers.interview.controller.CareerInterviewCandidateController.CandidateInterviewResponse.from(i);
        // Candidate DTO must not include internal notes or cancellation reason
        String s = dto.toString();
        assertFalse(s.contains("SECRET_INTERNAL"), "internalNotes must not be exposed in candidate DTO");
        assertFalse(s.contains("shown to candidate msg"), "cancellationMessageForCandidate must not be exposed in candidate DTO");
        // No interviewer IDs field exists on candidate DTO (by design)
        assertNotNull(dto.id());
    }
}
