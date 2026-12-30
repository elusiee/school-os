package com.empuci.school_mgt_system.modules.careers.evaluation.service;

import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import com.empuci.school_mgt_system.modules.careers.evaluation.dto.EvaluationAssignmentRequest;
import com.empuci.school_mgt_system.modules.careers.evaluation.dto.EvaluationDraftSaveRequest;
import com.empuci.school_mgt_system.modules.careers.evaluation.entity.CareerEvaluationTemplate;
import com.empuci.school_mgt_system.modules.careers.evaluation.entity.CareerEvaluationTemplateVersion;
import com.empuci.school_mgt_system.modules.careers.evaluation.entity.CareerInterviewEvaluation;
import com.empuci.school_mgt_system.modules.careers.evaluation.repository.*;
import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterview;
import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterviewMode;
import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterviewStatus;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewInterviewerRepository;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewRepository;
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
class CareerEvaluationServiceTest {

    @Mock CareerEvaluationTemplateRepository templateRepository;
    @Mock CareerEvaluationTemplateVersionRepository versionRepository;
    @Mock CareerEvaluationCriterionRepository criterionRepository;
    @Mock CareerInterviewEvaluationRepository evaluationRepository;
    @Mock CareerInterviewEvaluationScoreRepository scoreRepository;
    @Mock CareerInterviewRepository interviewRepository;
    @Mock CareerInterviewInterviewerRepository interviewerRepository;
    @Mock UserRepository userRepository;
    @Mock AuthorizationService authorizationService;
    @Mock SecurityContextHelper securityContextHelper;
    @Mock AuditService auditService;

    CareerEvaluationService service;

    @BeforeEach
    void setUp() {
        service = new CareerEvaluationService(
                templateRepository, versionRepository, criterionRepository,
                evaluationRepository, scoreRepository, interviewRepository,
                interviewerRepository, userRepository, authorizationService,
                securityContextHelper, auditService);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        BranchContext.clear();
        RecruitmentScopeContext.clear();
    }

    private CareerInterview interview(UUID orgId, UUID branchId) {
        Organization org = Organization.builder().id(orgId).name("S").build();
        Branch b = branchId == null ? null : Branch.builder().id(branchId).organization(org).name("B").build();
        CareerCandidateAccount cand = CareerCandidateAccount.builder().id(UUID.randomUUID()).emailNormalized("c@x.com").firstName("C").lastName("D").passwordHash("h").active(true).build();
        CareerApplication app = CareerApplication.builder().id(UUID.randomUUID()).organization(org).branch(b).candidate(cand).build();
        return CareerInterview.builder().id(UUID.randomUUID()).application(app).organization(org).branch(b)
                .mode(CareerInterviewMode.ONLINE).status(CareerInterviewStatus.SCHEDULED)
                .scheduledStartAt(Instant.now()).scheduledEndAt(Instant.now().plusSeconds(3600)).timezone("UTC").build();
    }

    @Test
    void assignedWithSubmitCanViewSummaryButNotOthersUnlessEvalView() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(UUID.randomUUID());
        CareerInterview i = interview(orgId, BranchContext.getBranchId());
        when(interviewRepository.findByIdAndOrganizationId(i.getId(), orgId)).thenReturn(Optional.of(i));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.EVAL_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerEvaluationService.EVAL_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.EVAL_SUBMIT)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerEvaluationService.EVAL_SUBMIT)).thenReturn(false);
        when(interviewerRepository.existsByInterviewIdAndUserId(i.getId(), userId)).thenReturn(true);
        when(interviewerRepository.findByInterviewId(i.getId())).thenReturn(List.of());
        when(evaluationRepository.findByInterviewId(i.getId())).thenReturn(List.of());
        assertDoesNotThrow(() -> service.getEvaluationSummary(i.getId()));
    }

    @Test
    void unassignedWithSubmitCannotViewSummary() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(UUID.randomUUID());
        CareerInterview i = interview(orgId, BranchContext.getBranchId());
        when(interviewRepository.findByIdAndOrganizationId(i.getId(), orgId)).thenReturn(Optional.of(i));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.EVAL_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerEvaluationService.EVAL_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.EVAL_SUBMIT)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerEvaluationService.EVAL_SUBMIT)).thenReturn(false);
        when(interviewerRepository.existsByInterviewIdAndUserId(i.getId(), userId)).thenReturn(false);
        assertThrows(ResponseStatusException.class, () -> service.getEvaluationSummary(i.getId()));
    }

    @Test
    void schoolOwnerCanSaveEvaluationDraftWithoutInterviewerAssignment() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        CareerInterview i = interview(orgId, branchId);
        i.setEvaluationTemplateVersionId(versionId);
        when(interviewRepository.findByIdAndOrganizationIdForUpdate(i.getId(), orgId))
                .thenReturn(Optional.of(i));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(
                userId, orgId, branchId, CareerEvaluationService.EVAL_SUBMIT)).thenReturn(true);
        when(authorizationService.isSchoolOwnerInOrganization(userId, orgId)).thenReturn(true);
        CareerEvaluationTemplate template = CareerEvaluationTemplate.builder()
                .id(UUID.randomUUID()).organization(i.getOrganization()).name("Template").status("ACTIVE").build();
        CareerEvaluationTemplateVersion version = CareerEvaluationTemplateVersion.builder()
                .id(versionId).template(template).versionNumber(1).status("LOCKED")
                .scoringScaleMin(1).scoringScaleMax(5).build();
        when(versionRepository.findById(versionId)).thenReturn(Optional.of(version));
        when(evaluationRepository.findByInterviewIdAndAssessorUserId(i.getId(), userId))
                .thenReturn(Optional.empty());
        when(evaluationRepository.save(any(CareerInterviewEvaluation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(criterionRepository.findByTemplateVersionIdOrderByDisplayOrderAsc(versionId))
                .thenReturn(List.of());
        when(scoreRepository.findByEvaluationId(any())).thenReturn(List.of());

        assertDoesNotThrow(() -> service.saveDraft(i.getId(), new EvaluationDraftSaveRequest(List.of())));

        verify(interviewerRepository, never()).existsByInterviewIdAndUserId(i.getId(), userId);
        verify(evaluationRepository, atLeastOnce()).save(argThat(evaluation ->
                userId.equals(evaluation.getAssessorUserId())
                        && i.getId().equals(evaluation.getInterview().getId())));
    }

    @Test
    void interviewManageWithoutEvalViewCannotViewSummary() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(UUID.randomUUID());
        CareerInterview i = interview(orgId, BranchContext.getBranchId());
        when(interviewRepository.findByIdAndOrganizationId(i.getId(), orgId)).thenReturn(Optional.of(i));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.EVAL_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerEvaluationService.EVAL_VIEW)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.EVAL_SUBMIT)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerEvaluationService.EVAL_SUBMIT)).thenReturn(false);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.INTERVIEW_MANAGE)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerEvaluationService.INTERVIEW_MANAGE)).thenReturn(false);
        assertThrows(ResponseStatusException.class, () -> service.getEvaluationSummary(i.getId()));
    }

    @Test
    void evalViewCanViewSummary() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(UUID.randomUUID());
        CareerInterview i = interview(orgId, BranchContext.getBranchId());
        when(interviewRepository.findByIdAndOrganizationId(i.getId(), orgId)).thenReturn(Optional.of(i));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.EVAL_VIEW)).thenReturn(true);
        when(interviewerRepository.findByInterviewId(i.getId())).thenReturn(List.of());
        when(evaluationRepository.findByInterviewId(i.getId())).thenReturn(List.of());
        assertDoesNotThrow(() -> service.getEvaluationSummary(i.getId()));
    }

    @Test
    void branchScopedTemplatePermissionCannotManageOrganizationTemplates() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(branchId);
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        lenient().when(authorizationService.hasPermission(
                userId, orgId, branchId, CareerEvaluationService.EVAL_TEMPLATE_MANAGE)).thenReturn(true);
        when(authorizationService.hasOrganizationPermission(
                userId, orgId, null, CareerEvaluationService.EVAL_TEMPLATE_MANAGE)).thenReturn(false);

        assertThrows(ResponseStatusException.class, () -> service.listTemplates());

        verifyNoInteractions(templateRepository);
    }

    @Test
    void assignTemplateVersionSucceedsWhenNoEvaluationsExistAndLocksVersion() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(null);
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        CareerInterview i = interview(orgId, null);
        i.setEvaluationTemplateVersionId(null);
        when(interviewRepository.findByIdAndOrganizationIdForUpdate(i.getId(), orgId)).thenReturn(Optional.of(i));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null, CareerEvaluationService.SCHOOL_WIDE_PERMISSION)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.EVAL_TEMPLATE_MANAGE)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.SCHOOL_WIDE_PERMISSION)).thenReturn(true);
        lenient().when(userRepository.findById(userId)).thenReturn(Optional.empty());
        when(evaluationRepository.existsByInterviewId(i.getId())).thenReturn(false);
        Organization org = Organization.builder().id(orgId).name("S").build();
        CareerEvaluationTemplate t = CareerEvaluationTemplate.builder().id(UUID.randomUUID()).organization(org).name("T").status("ACTIVE").build();
        CareerEvaluationTemplateVersion v = CareerEvaluationTemplateVersion.builder()
                .id(UUID.randomUUID()).template(t).versionNumber(1).status("DRAFT")
                .scoringScaleMin(1).scoringScaleMax(5).build();
        when(versionRepository.findById(v.getId())).thenReturn(Optional.of(v));
        when(versionRepository.save(any(CareerEvaluationTemplateVersion.class))).thenAnswer(inv -> inv.getArgument(0));
        when(interviewRepository.save(any(CareerInterview.class))).thenAnswer(inv -> inv.getArgument(0));
        service.assignTemplateVersionToInterview(i.getId(), new EvaluationAssignmentRequest(v.getId()));
        assertEquals("LOCKED", v.getStatus());
        assertNotNull(v.getLockedAt());
        assertEquals(userId, v.getLockedBy());
        assertEquals(v.getId(), i.getEvaluationTemplateVersionId());
        verify(auditService).record(isNull(), eq("CAREER_EVAL_TEMPLATE_ASSIGNED"), eq("CAREER_INTERVIEW"), eq(i.getId()), contains("templateVersionId="));
    }

    @Test
    void assignTemplateVersionRejectedWhenDraftEvaluationExists() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(null);
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        CareerInterview i = interview(orgId, null);
        UUID oldVersionId = UUID.randomUUID();
        i.setEvaluationTemplateVersionId(oldVersionId);
        when(interviewRepository.findByIdAndOrganizationIdForUpdate(i.getId(), orgId)).thenReturn(Optional.of(i));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null, CareerEvaluationService.SCHOOL_WIDE_PERMISSION)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.EVAL_TEMPLATE_MANAGE)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.SCHOOL_WIDE_PERMISSION)).thenReturn(true);
        lenient().when(userRepository.findById(userId)).thenReturn(Optional.empty());
        when(evaluationRepository.existsByInterviewId(i.getId())).thenReturn(true);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.assignTemplateVersionToInterview(i.getId(), new EvaluationAssignmentRequest(UUID.randomUUID())));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals(oldVersionId, i.getEvaluationTemplateVersionId());
    }

    @Test
    void assignTemplateVersionRejectedWhenSubmittedEvaluationExists() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(null);
        RecruitmentScopeContext.set(RecruitmentScopeContext.ALL_CAMPUSES);
        CareerInterview i = interview(orgId, null);
        UUID oldVersionId = UUID.randomUUID();
        i.setEvaluationTemplateVersionId(oldVersionId);
        when(interviewRepository.findByIdAndOrganizationIdForUpdate(i.getId(), orgId)).thenReturn(Optional.of(i));
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, null, CareerEvaluationService.SCHOOL_WIDE_PERMISSION)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.EVAL_TEMPLATE_MANAGE)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, BranchContext.getBranchId(), CareerEvaluationService.SCHOOL_WIDE_PERMISSION)).thenReturn(true);
        lenient().when(userRepository.findById(userId)).thenReturn(Optional.empty());
        when(evaluationRepository.existsByInterviewId(i.getId())).thenReturn(true);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.assignTemplateVersionToInterview(i.getId(), new EvaluationAssignmentRequest(UUID.randomUUID())));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        assertEquals(oldVersionId, i.getEvaluationTemplateVersionId());
    }

    @Test
    void assignTemplateVersionKeepsExistingOrgBranchChecksWhenNoEvals() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID otherBranch = UUID.randomUUID();
        TenantContext.setOrganizationId(orgId);
        BranchContext.setBranchId(otherBranch);
        RecruitmentScopeContext.set(null);
        CareerInterview i = interview(orgId, UUID.randomUUID());
        when(securityContextHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(authorizationService.hasPermission(userId, orgId, otherBranch, CareerEvaluationService.EVAL_TEMPLATE_MANAGE)).thenReturn(true);
        lenient().when(authorizationService.hasPermission(userId, orgId, null, CareerEvaluationService.EVAL_TEMPLATE_MANAGE)).thenReturn(false);
        when(interviewRepository.findByIdAndOrganizationIdForUpdate(i.getId(), orgId)).thenReturn(Optional.of(i));
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.assignTemplateVersionToInterview(i.getId(), new EvaluationAssignmentRequest(UUID.randomUUID())));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }
}
