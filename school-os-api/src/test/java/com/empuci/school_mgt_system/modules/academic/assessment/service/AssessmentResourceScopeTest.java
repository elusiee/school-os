package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentInvigilatorResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSessionResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentVersionResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentClassSection;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentType;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.CandidateSource;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.InvigilatorRole;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentChangeRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentClassSectionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionClassRepository;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionChangeHistoryRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentVersionRepository;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSectionSubject;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceAccess;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Resource-scope enforcement for the assessment module: a BRANCH-scoped teacher with section
 * scopes may only see assessments, sessions and candidates in their own sections.
 */
class AssessmentResourceScopeTest {

    private final AssessmentRepository assessmentRepository = mock(AssessmentRepository.class);
    private final AssessmentVersionRepository versionRepository = mock(AssessmentVersionRepository.class);
    private final AssessmentSessionRepository sessionRepository = mock(AssessmentSessionRepository.class);
    private final AssessmentClassSectionRepository classSectionRepository =
            mock(AssessmentClassSectionRepository.class);
    private final AssessmentSessionClassRepository sessionClassRepository =
            mock(AssessmentSessionClassRepository.class);
    private final ClassSectionSubjectRepository classSectionSubjectRepository =
            mock(ClassSectionSubjectRepository.class);
    private final AssessmentConfigRepository assessmentConfigRepository =
            mock(AssessmentConfigRepository.class);
    private final AssessmentCandidateRepository candidateRepository =
            mock(AssessmentCandidateRepository.class);
    private final AssessmentInvigilatorRepository invigilatorRepository =
            mock(AssessmentInvigilatorRepository.class);
    private final AssessmentChangeRepository changeRepository = mock(AssessmentChangeRepository.class);
    private final StudentProfileRepository studentProfileRepository =
            mock(StudentProfileRepository.class);
    private final AssessmentValidationService validationService = mock(AssessmentValidationService.class);
    private final AssessmentInvigilatorAssignmentAccessService invigilatorAssignmentAccess =
            mock(AssessmentInvigilatorAssignmentAccessService.class);
    private final ScheduleAccessService access = mock(ScheduleAccessService.class);
    private final AuditService audit = mock(AuditService.class);
    private final SecurityContextHelper security = mock(SecurityContextHelper.class);
    private final com.empuci.school_mgt_system.common.service.AuthorizationService authorizationService =
            mock(com.empuci.school_mgt_system.common.service.AuthorizationService.class);

    private AssessmentAccessService accessControl;
    private AssessmentService assessmentService;
    private AssessmentSessionService sessionService;
    private AssessmentCandidateService candidateService;
    private AssessmentInvigilatorService invigilatorService;

    private UUID orgId;
    private UUID branchId;
    private UUID teacherId;
    private ClassSection s1;
    private ClassSection s2;
    private Assessment a1;
    private Assessment a2;
    private Assessment aOtherBranch;
    private Assessment aOtherOrg;
    private AssessmentVersion v1;
    private AssessmentVersion v2;
    private AssessmentSession session1;
    private AssessmentSession session2;
    private AssessmentSession mixedSession;
    private AssessmentCandidate c1;
    private AssessmentCandidate c2;

    @BeforeEach
    void setUp() {
        orgId = UUID.randomUUID();
        branchId = UUID.randomUUID();
        teacherId = UUID.randomUUID();
        var organization = com.empuci.school_mgt_system.modules.organization.entity.Organization.builder()
                .id(orgId).name("School").slug("school").build();
        var otherOrganization = com.empuci.school_mgt_system.modules.organization.entity.Organization.builder()
                .id(UUID.randomUUID()).name("Other school").slug("other").build();
        var branch = com.empuci.school_mgt_system.modules.organization.entity.Branch.builder()
                .id(branchId).name("Main").organization(organization).build();
        var otherBranch = com.empuci.school_mgt_system.modules.organization.entity.Branch.builder()
                .id(UUID.randomUUID()).name("Other campus").organization(organization).build();
        var teacher = User.builder().id(teacherId).organization(organization)
                .email("teacher@school.test").firstName("Tess").lastName("Teacher").build();
        var academicSession = AcademicSession.builder().id(UUID.randomUUID()).name("2026/27").build();
        var term = Term.builder().id(UUID.randomUUID()).name("T1")
                .academicSession(academicSession).build();

        s1 = section("S1", organization, branch);
        s2 = section("S2", organization, branch);

        a1 = assessment("A1", organization, branch, academicSession, term, s1);
        a2 = assessment("A2", organization, branch, academicSession, term, s2);
        aOtherBranch = assessment("Other campus assessment", organization, otherBranch,
                academicSession, term, s1);
        aOtherOrg = assessment("Other org assessment", otherOrganization, branch,
                academicSession, term, s1);

        v1 = AssessmentVersion.builder().id(UUID.randomUUID()).assessment(a1)
                .versionNumber(1).status(AssessmentVersionStatus.PUBLISHED).build();
        v2 = AssessmentVersion.builder().id(UUID.randomUUID()).assessment(a2)
                .versionNumber(1).status(AssessmentVersionStatus.PUBLISHED).build();

        var subject = Subject.builder().id(UUID.randomUUID()).organization(organization)
                .name("Maths").code("MTH").isActive(true).build();
        session1 = session(v1, subject, s1);
        session2 = session(v2, subject, s2);
        mixedSession = session(v1, subject, s1, s2);

        var student1 = student("Anna", s1, organization, branch);
        var student2 = student("Ben", s2, organization, branch);
        c1 = candidate(session1, student1);
        c2 = candidate(session1, student2);

        when(access.organizationId()).thenReturn(orgId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(teacher);
        when(security.getAuthenticatedUserId()).thenReturn(teacherId);

        when(assessmentRepository.findByIdAndBranchId(a1.getId(), branchId))
                .thenReturn(Optional.of(a1));
        when(assessmentRepository.findByIdAndBranchId(a2.getId(), branchId))
                .thenReturn(Optional.of(a2));
        when(assessmentRepository.findByIdAndBranchId(aOtherOrg.getId(), branchId))
                .thenReturn(Optional.of(aOtherOrg));
        when(versionRepository.findFirstByAssessmentIdOrderByVersionNumberDesc(a1.getId()))
                .thenReturn(Optional.of(v1));
        when(versionRepository.findFirstByAssessmentIdOrderByVersionNumberDesc(a2.getId()))
                .thenReturn(Optional.of(v2));
        when(sessionRepository.findByIdAndVersionId(session1.getId(), v1.getId()))
                .thenReturn(Optional.of(session1));
        when(sessionRepository.findByIdAndVersionId(session2.getId(), v2.getId()))
                .thenReturn(Optional.of(session2));
        when(candidateRepository.findDetailedBySessionId(session1.getId()))
                .thenReturn(List.of(c1, c2));

        accessControl = new AssessmentAccessService(authorizationService, security, access,
                assessmentRepository, classSectionRepository, sessionClassRepository,
                classSectionSubjectRepository, sessionRepository);
        assessmentService = new AssessmentService(assessmentRepository, versionRepository,
                sessionRepository, classSectionRepository, sessionClassRepository,
                candidateRepository, invigilatorRepository, changeRepository, validationService,
                access, audit, accessControl);
        sessionService = new AssessmentSessionService(assessmentService, versionRepository,
                sessionRepository, sessionClassRepository, assessmentConfigRepository,
                validationService, access, audit, accessControl, authorizationService, security,
                mock(AssessmentSessionChangeHistoryRepository.class),
                mock(ParentStudentMappingRepository.class),
                mock(NotificationService.class));
        candidateService = new AssessmentCandidateService(assessmentService, sessionRepository,
                candidateRepository, versionRepository, studentProfileRepository, validationService,
                access, audit, accessControl, invigilatorAssignmentAccess);
        invigilatorService = new AssessmentInvigilatorService(assessmentService, sessionRepository,
                invigilatorRepository, validationService, access, audit, accessControl);
    }

    @Test
    void teacherScopedToS1OnlyGetsAssessmentsInS1() {
        scoped("ASSESSMENT_VIEW", s1.getId());
        when(assessmentRepository.searchByBranch(branchId, null, null, false))
                .thenReturn(List.of(a1, a2));

        List<AssessmentSummaryResponse> result = assessmentService.list(null, null, false);

        assertThat(result).extracting(AssessmentSummaryResponse::id)
                .containsExactly(a1.getId());
    }

    @Test
    void subjectTeacherOnlySeesTheirAssignedSubjectSessionsAndAssessments() {
        scoped("ASSESSMENT_VIEW", s1.getId());
        Subject mathematics = session1.getSubject();
        Subject science = Subject.builder().id(UUID.randomUUID()).organization(a1.getOrganization())
                .name("Science").code("SCI").isActive(true).build();
        AssessmentSession scienceInS1 = session(v1, science, s1);
        AssessmentSession mathematicsAcrossSections = session(v1, mathematics, s1, s2);
        session2.setSubject(science);
        session2.getClassSections().clear();
        session2.getClassSections().add(AssessmentSessionClass.builder()
                .id(UUID.randomUUID()).session(session2).classSection(s1).build());
        a2.getClassSections().clear();
        a2.getClassSections().add(AssessmentClassSection.builder()
                .id(UUID.randomUUID()).assessment(a2).classSection(s1).build());
        AssessmentVersion scienceOnlyVersion = AssessmentVersion.builder().id(UUID.randomUUID())
                .assessment(a1).versionNumber(2).status(AssessmentVersionStatus.PUBLISHED).build();
        AssessmentSession scienceOnlySession = session(scienceOnlyVersion, science, s1);

        when(classSectionSubjectRepository.findByTeacherId(teacherId)).thenReturn(List.of(
                ClassSectionSubject.builder().id(UUID.randomUUID())
                        .classSection(s1).subject(mathematics)
                        .teacher(User.builder().id(teacherId).build()).build()));
        when(sessionRepository.findDetailedByAssessmentId(a1.getId()))
                .thenReturn(List.of(session1, scienceInS1, mathematicsAcrossSections, scienceOnlySession));
        when(sessionRepository.findDetailedByAssessmentId(a2.getId()))
                .thenReturn(List.of(session2));
        when(sessionRepository.findDetailedByVersionId(v1.getId()))
                .thenReturn(List.of(session1, mathematicsAcrossSections));
        when(sessionRepository.findDetailedByVersionId(scienceOnlyVersion.getId()))
                .thenReturn(List.of(scienceOnlySession));
        when(versionRepository.findByAssessmentIdOrderByVersionNumberDesc(a1.getId()))
                .thenReturn(List.of(scienceOnlyVersion, v1));
        when(assessmentRepository.searchByBranch(branchId, null, null, false))
                .thenReturn(List.of(a1, a2));
        when(classSectionRepository.findByAssessmentId(a1.getId()))
                .thenReturn(List.copyOf(a1.getClassSections()));

        var scope = accessControl.scope(AssessmentAccessService.VIEW_PERMISSION);

        assertThat(accessControl.isVisibleSession(session1, scope)).isTrue();
        assertThat(accessControl.isVisibleSession(scienceInS1, scope)).isFalse();
        assertThat(accessControl.visibleAssessmentSectionIds(a1, scope)).containsExactly(s1.getId());
        assertThat(accessControl.isVisibleCandidate(c1, scope, session1)).isTrue();
        assertThat(accessControl.isVisibleCandidate(candidate(scienceInS1, c1.getStudentProfile()), scope,
                scienceInS1)).isFalse();
        assertThat(assessmentService.list(null, null, false))
                .extracting(AssessmentSummaryResponse::id)
                .containsExactly(a1.getId());
        assertThat(assessmentService.get(a1.getId()).versions())
                .extracting(AssessmentVersionResponse::id)
                .containsExactly(v1.getId());
        assertThatThrownBy(() -> accessControl.requireAllVisibleAssessmentSections(a1, scope))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void mixedAssessmentSummaryOnlyExposesAllowedSections() {
        scoped(AssessmentAccessService.VIEW_PERMISSION, s1.getId());
        Assessment mixedAssessment = assessment("Mixed", a1.getOrganization(), a1.getBranch(),
                a1.getAcademicSession(), a1.getTerm(), s1);
        mixedAssessment.getClassSections().add(AssessmentClassSection.builder()
                .id(UUID.randomUUID()).assessment(mixedAssessment).classSection(s2).build());
        when(assessmentRepository.searchByBranch(branchId, null, null, false))
                .thenReturn(List.of(mixedAssessment));
        when(classSectionRepository.findByAssessmentId(mixedAssessment.getId()))
                .thenReturn(List.copyOf(mixedAssessment.getClassSections()));

        List<AssessmentSummaryResponse> result = assessmentService.list(null, null, false);

        assertThat(result).singleElement().satisfies(summary ->
                assertThat(summary.classSections()).extracting(section -> section.id())
                        .containsExactly(s1.getId()));
    }

    @Test
    void teacherScopedToS1IsDeniedTheS2AssessmentAndCandidateSession() {
        scoped("ASSESSMENT_VIEW", s1.getId());
        scoped("ASSESSMENT_MANAGE_CANDIDATES", s1.getId());

        assertThatThrownBy(() -> assessmentService.get(a2.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> assessmentService.listVersions(a2.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> assessmentService.changes(a2.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> candidateService.list(a2.getId(), session2.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void candidatesFromOtherSectionsAreFilteredOutOfScopedResponses() {
        scoped("ASSESSMENT_VIEW", s1.getId());
        scoped("ASSESSMENT_MANAGE_CANDIDATES", s1.getId());

        List<AssessmentCandidateResponse> result = candidateService.list(a1.getId(), session1.getId());

        assertThat(result).extracting(AssessmentCandidateResponse::studentProfileId)
                .containsExactly(c1.getStudentProfile().getId());
    }

    @Test
    void orgWideTeacherStillSeesAllAssessmentsAndCandidates() {
        orgWide();
        when(assessmentRepository.searchByBranch(branchId, null, null, false))
                .thenReturn(List.of(a1, a2));

        List<AssessmentSummaryResponse> assessments = assessmentService.list(null, null, false);
        List<AssessmentCandidateResponse> candidates =
                candidateService.list(a1.getId(), session1.getId());

        assertThat(assessments).extracting(AssessmentSummaryResponse::id)
                .containsExactlyInAnyOrder(a1.getId(), a2.getId());
        assertThat(candidates).extracting(AssessmentCandidateResponse::studentProfileId)
                .containsExactlyInAnyOrder(c1.getStudentProfile().getId(),
                        c2.getStudentProfile().getId());
    }

    @Test
    void unrestrictedBranchGrantStillSeesAllAssessments() {
        when(authorizationService.getAccessibleResourceIds(any(), any(), any(), anyString(),
                eq(ResourceType.CLASS_SECTION)))
                .thenReturn(new ResourceAccess(true, Set.of()));
        when(assessmentRepository.searchByBranch(branchId, null, null, false))
                .thenReturn(List.of(a1, a2));

        assertThat(assessmentService.list(null, null, false))
                .extracting(AssessmentSummaryResponse::id)
                .containsExactlyInAnyOrder(a1.getId(), a2.getId());
    }

    @Test
    void assessmentsOnAnotherBranchOrOrganizationAreHidden() {
        scoped("ASSESSMENT_VIEW", s1.getId());

        assertThatThrownBy(() -> assessmentService.get(aOtherBranch.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(assessmentRepository).findByIdAndBranchId(aOtherBranch.getId(), branchId);

        assertThatThrownBy(() -> assessmentService.get(aOtherOrg.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void scopedTeacherOnlyGetsSessionsAndClassRefsInAllowedSections() {
        scoped("ASSESSMENT_VIEW", s1.getId());
        when(sessionRepository.findDetailedByVersionId(v1.getId()))
                .thenReturn(List.of(session1, session2, mixedSession));

        List<AssessmentSessionResponse> result = sessionService.list(a1.getId(), null);

        assertThat(result).extracting(AssessmentSessionResponse::id)
                .containsExactlyInAnyOrder(session1.getId(), mixedSession.getId());
        AssessmentSessionResponse mixed = result.stream()
                .filter(session -> session.id().equals(mixedSession.getId()))
                .findFirst().orElseThrow();
        assertThat(mixed.classSections())
                .extracting(ref -> ref.id()).containsExactly(s1.getId());
        assertThat(mixed.candidateCount()).isZero();
    }

    @Test
    void scopedTeacherCannotListInvigilatorsOfAnotherSectionsSession() {
        scoped("ASSESSMENT_VIEW", s1.getId());
        scoped("ASSESSMENT_MANAGE_INVIGILATORS", s1.getId());
        var invigilator = AssessmentInvigilator.builder().id(UUID.randomUUID())
                .session(session2).user(User.builder().id(UUID.randomUUID()).build())
                .invigilatorRole(InvigilatorRole.INVIGILATOR).build();
        when(invigilatorRepository.findBySessionId(session2.getId())).thenReturn(List.of(invigilator));

        assertThatThrownBy(() -> invigilatorService.list(a2.getId(), session2.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        List<AssessmentInvigilatorResponse> own =
                invigilatorService.list(a1.getId(), session1.getId());
        assertThat(own).isEmpty();
    }

    @Test
    void allocateOnlyReturnsCandidatesInAllowedSections() {
        scoped("ASSESSMENT_MANAGE_CANDIDATES", s1.getId());
        AssessmentVersion draft = AssessmentVersion.builder().id(UUID.randomUUID())
                .assessment(a1).versionNumber(2).status(AssessmentVersionStatus.DRAFT).build();
        when(assessmentRepository.findForUpdate(a1.getId())).thenReturn(Optional.of(a1));
        when(versionRepository.findFirstByAssessmentIdOrderByVersionNumberDesc(a1.getId()))
                .thenReturn(Optional.of(draft));
        when(sessionRepository.findByIdAndVersionId(session1.getId(), draft.getId()))
                .thenReturn(Optional.of(session1));
        when(candidateRepository.findBySessionId(session1.getId())).thenReturn(List.of(c1, c2));
        when(candidateRepository.findDetailedBySessionId(session1.getId())).thenReturn(List.of(c1, c2));
        when(candidateRepository.countBySessionIdAndIncludedTrue(session1.getId())).thenReturn(2L);

        var result = candidateService.allocate(a1.getId(), session1.getId(),
                new com.empuci.school_mgt_system.modules.academic.assessment.dto.request
                        .CandidateAllocationRequest(null, null, null, null));

        assertThat(result).extracting(AssessmentCandidateResponse::studentProfileId)
                .containsExactly(c1.getStudentProfile().getId());
    }

    @Test
    void allocateCannotAddStudentFromAnotherSection() {
        candidateScopedTo(s1.getId());
        prepareCandidateMutation(session1);
        StudentProfile studentFromS2 = c2.getStudentProfile();
        when(candidateRepository.findBySessionId(session1.getId())).thenReturn(List.of(c1));
        when(studentProfileRepository.findByIdAndBranchId(studentFromS2.getId(), branchId))
                .thenReturn(Optional.of(studentFromS2));

        assertThatThrownBy(() -> candidateService.allocate(a1.getId(), session1.getId(),
                new com.empuci.school_mgt_system.modules.academic.assessment.dto.request
                        .CandidateAllocationRequest(null, List.of(studentFromS2.getId()), null, null)))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(candidateRepository, never()).save(any());
    }

    @Test
    void allocateCannotReplaceSessionSectionsOutsideCallerScope() {
        candidateScopedTo(s1.getId());
        prepareCandidateMutation(session1);

        assertThatThrownBy(() -> candidateService.allocate(a1.getId(), session1.getId(),
                new com.empuci.school_mgt_system.modules.academic.assessment.dto.request
                        .CandidateAllocationRequest(List.of(s2.getId()), null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(sessionRepository, never()).save(any());
    }

    @Test
    void allocateCannotRecreateCandidatesForMixedScopeSession() {
        candidateScopedTo(s1.getId());
        prepareCandidateMutation(mixedSession);

        assertThatThrownBy(() -> candidateService.allocate(a1.getId(), mixedSession.getId(),
                new com.empuci.school_mgt_system.modules.academic.assessment.dto.request
                        .CandidateAllocationRequest(null, null, null, true)))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(candidateRepository, never()).save(any());
    }

    @Test
    void updateCannotRemoveAnotherSectionsFromMixedSession() {
        scoped("ASSESSMENT_UPDATE", s1.getId());
        prepareCandidateMutation(mixedSession);

        assertThatThrownBy(() -> sessionService.update(a1.getId(), mixedSession.getId(),
                new com.empuci.school_mgt_system.modules.academic.assessment.dto.request
                        .AssessmentSessionRequest(UUID.randomUUID(), LocalDate.of(2026, 11, 21),
                        LocalTime.of(9, 0), LocalTime.of(11, 0), null, List.of(s1.getId()), null)))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(sessionRepository, never()).save(any());
    }

    @Test
    void deleteCannotDeleteMixedSessionWithAnUnscopedSection() {
        scoped("ASSESSMENT_UPDATE", s1.getId());
        prepareCandidateMutation(mixedSession);

        assertThatThrownBy(() -> sessionService.delete(a1.getId(), mixedSession.getId()))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(sessionRepository, never()).delete(any());
    }

    @Test
    void updateCannotModifyAssessmentOutsideFullSectionScope() {
        scoped("ASSESSMENT_UPDATE", s1.getId());
        Assessment mixedAssessment = assessment("Mixed", a1.getOrganization(), a1.getBranch(),
                a1.getAcademicSession(), a1.getTerm(), s1);
        mixedAssessment.getClassSections().add(AssessmentClassSection.builder()
                .id(UUID.randomUUID()).assessment(mixedAssessment).classSection(s2).build());
        when(assessmentRepository.findForUpdate(mixedAssessment.getId()))
                .thenReturn(Optional.of(mixedAssessment));

        assertThatThrownBy(() -> assessmentService.update(mixedAssessment.getId(),
                new com.empuci.school_mgt_system.modules.academic.assessment.dto.request
                        .UpdateAssessmentRequest(null, null, null, null, null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(assessmentRepository, never()).save(any());
    }

    @Test
    void scopedTeacherCannotListInvigilatorsForMixedScopeSession() {
        scoped(AssessmentAccessService.VIEW_PERMISSION, s1.getId());
        scoped(AssessmentAccessService.INVIGILATOR_PERMISSION, s1.getId());
        when(versionRepository.findFirstByAssessmentIdOrderByVersionNumberDesc(a1.getId()))
                .thenReturn(Optional.of(v1));
        when(sessionRepository.findByIdAndVersionId(mixedSession.getId(), v1.getId()))
                .thenReturn(Optional.of(mixedSession));

        assertThatThrownBy(() -> invigilatorService.list(a1.getId(), mixedSession.getId()))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(invigilatorRepository, never()).findBySessionId(mixedSession.getId());
    }

    private AssessmentVersion prepareCandidateMutation(AssessmentSession session) {
        AssessmentVersion draft = AssessmentVersion.builder().id(UUID.randomUUID())
                .assessment(a1).versionNumber(2).status(AssessmentVersionStatus.DRAFT).build();
        when(assessmentRepository.findForUpdate(a1.getId())).thenReturn(Optional.of(a1));
        when(versionRepository.findFirstByAssessmentIdOrderByVersionNumberDesc(a1.getId()))
                .thenReturn(Optional.of(draft));
        when(sessionRepository.findByIdAndVersionId(session.getId(), draft.getId()))
                .thenReturn(Optional.of(session));
        return draft;
    }

    private void candidateScopedTo(UUID sectionId) {
        scoped(AssessmentAccessService.CANDIDATE_PERMISSION, sectionId);
        for (String permission : List.of(
                AssessmentAccessService.VIEW_PERMISSION,
                "ASSESSMENT_UPDATE",
                "ASSESSMENT_PUBLISH",
                AssessmentAccessService.INVIGILATOR_PERMISSION)) {
            when(authorizationService.hasOrganizationPermission(
                    teacherId, orgId, branchId, permission)).thenReturn(false);
            when(authorizationService.getAccessibleResourceIds(
                    teacherId, orgId, branchId, permission, ResourceType.CLASS_SECTION))
                    .thenReturn(new ResourceAccess(false, Set.of()));
        }
    }

    private void scoped(String permission, UUID sectionId) {
        when(authorizationService.hasOrganizationPermission(eq(teacherId), eq(orgId), eq(branchId),
                eq(permission))).thenReturn(false);
        when(authorizationService.getAccessibleResourceIds(eq(teacherId), eq(orgId), eq(branchId),
                eq(permission), eq(ResourceType.CLASS_SECTION)))
                .thenReturn(new ResourceAccess(false, Set.of(sectionId)));
    }

    private void orgWide() {
        when(authorizationService.hasOrganizationPermission(any(), any(), any(), anyString()))
                .thenReturn(true);
    }

    private ClassSection section(String name,
                                 com.empuci.school_mgt_system.modules.organization.entity.Organization org,
                                 com.empuci.school_mgt_system.modules.organization.entity.Branch branch) {
        return ClassSection.builder().id(UUID.randomUUID()).organization(org).branch(branch)
                .name(name).isActive(true).build();
    }

    private Assessment assessment(String name,
                                  com.empuci.school_mgt_system.modules.organization.entity.Organization org,
                                  com.empuci.school_mgt_system.modules.organization.entity.Branch branch,
                                  AcademicSession academicSession, Term term, ClassSection section) {
        Assessment assessment = Assessment.builder().id(UUID.randomUUID()).organization(org)
                .branch(branch).academicSession(academicSession).term(term).name(name)
                .assessmentType(AssessmentType.FINAL_EXAMINATION)
                .startDate(LocalDate.of(2026, 11, 20)).endDate(LocalDate.of(2026, 11, 30))
                .isActive(true).build();
        assessment.getClassSections().add(AssessmentClassSection.builder().id(UUID.randomUUID())
                .assessment(assessment).classSection(section).build());
        return assessment;
    }

    private AssessmentSession session(AssessmentVersion version, Subject subject,
                                      ClassSection... sections) {
        AssessmentSession session = AssessmentSession.builder().id(UUID.randomUUID())
                .version(version).subject(subject).assessmentDate(LocalDate.of(2026, 11, 21))
                .startTime(LocalTime.of(9, 0)).endTime(LocalTime.of(11, 0)).build();
        for (ClassSection section : sections) {
            session.getClassSections().add(AssessmentSessionClass.builder().id(UUID.randomUUID())
                    .session(session).classSection(section).build());
        }
        return session;
    }

    private StudentProfile student(String name, ClassSection section,
                                   com.empuci.school_mgt_system.modules.organization.entity.Organization org,
                                   com.empuci.school_mgt_system.modules.organization.entity.Branch branch) {
        return StudentProfile.builder().id(UUID.randomUUID()).organization(org).branch(branch)
                .currentClassSection(section).firstName(name).lastName("Learner")
                .admissionNumber(name).enrollmentStatus(EnrollmentStatus.ACTIVE).build();
    }

    private AssessmentCandidate candidate(AssessmentSession session, StudentProfile student) {
        return AssessmentCandidate.builder().id(UUID.randomUUID()).session(session)
                .studentProfile(student).source(CandidateSource.CLASS_DERIVED).included(true).build();
    }
}
