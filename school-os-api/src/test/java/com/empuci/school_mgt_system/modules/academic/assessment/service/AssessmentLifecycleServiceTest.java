package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentChange;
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
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentVersionRepository;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssessmentLifecycleServiceTest {

    private final AssessmentRepository assessmentRepository = mock(AssessmentRepository.class);
    private final AssessmentVersionRepository versionRepository = mock(AssessmentVersionRepository.class);
    private final AssessmentSessionRepository sessionRepository = mock(AssessmentSessionRepository.class);
    private final AssessmentClassSectionRepository classSectionRepository =
            mock(AssessmentClassSectionRepository.class);
    private final AssessmentSessionClassRepository sessionClassRepository =
            mock(AssessmentSessionClassRepository.class);
    private final AssessmentCandidateRepository candidateRepository =
            mock(AssessmentCandidateRepository.class);
    private final AssessmentInvigilatorRepository invigilatorRepository =
            mock(AssessmentInvigilatorRepository.class);
    private final AssessmentChangeRepository changeRepository = mock(AssessmentChangeRepository.class);
    private final AssessmentValidationService validationService =
            mock(AssessmentValidationService.class);
    private final ScheduleAccessService access = mock(ScheduleAccessService.class);
    private final AuditService audit = mock(AuditService.class);

    private final AssessmentService service = new AssessmentService(assessmentRepository,
            versionRepository, sessionRepository, classSectionRepository, sessionClassRepository,
            candidateRepository, invigilatorRepository, changeRepository, validationService,
            access, audit);

    private Organization organization;
    private Branch branch;
    private User admin;
    private Assessment assessment;
    private AssessmentVersion published;
    private AssessmentVersion draft;
    private Subject subject;
    private ClassSection section;

    @BeforeEach
    void setUp() {
        organization = Organization.builder().id(UUID.randomUUID()).name("School").slug("school").build();
        branch = Branch.builder().id(UUID.randomUUID()).name("Main").organization(organization).build();
        admin = User.builder().id(UUID.randomUUID()).organization(organization)
                .firstName("Admin").lastName("User").email("admin@school.test").build();
        AcademicSession academicSession = AcademicSession.builder().id(UUID.randomUUID())
                .name("2026/2027").build();
        Term term = Term.builder().id(UUID.randomUUID()).name("First Term")
                .academicSession(academicSession).build();
        assessment = Assessment.builder().id(UUID.randomUUID()).organization(organization)
                .branch(branch).academicSession(academicSession).term(term).name("Finals")
                .assessmentType(AssessmentType.FINAL_EXAMINATION)
                .startDate(LocalDate.of(2026, 11, 20)).endDate(LocalDate.of(2026, 11, 30))
                .isActive(true).build();
        published = AssessmentVersion.builder().id(UUID.randomUUID()).assessment(assessment)
                .versionNumber(1).status(AssessmentVersionStatus.PUBLISHED).build();
        draft = AssessmentVersion.builder().id(UUID.randomUUID()).assessment(assessment)
                .versionNumber(2).status(AssessmentVersionStatus.DRAFT).build();
        subject = Subject.builder().id(UUID.randomUUID()).name("Maths").code("MTH")
                .organization(organization).isActive(true).build();
        section = ClassSection.builder().id(UUID.randomUUID()).branch(branch)
                .organization(organization).name("A").isActive(true).build();

        when(access.organizationId()).thenReturn(organization.getId());
        when(access.branchId()).thenReturn(branch.getId());
        when(access.currentActor()).thenReturn(admin);
        when(assessmentRepository.findForUpdate(assessment.getId())).thenReturn(Optional.of(assessment));
        when(versionRepository.save(any(AssessmentVersion.class))).thenAnswer(invocation -> {
            AssessmentVersion version = invocation.getArgument(0);
            if (version.getId() == null) {
                version.setId(UUID.randomUUID());
            }
            return version;
        });
        when(changeRepository.save(any(AssessmentChange.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(sessionRepository.findDetailedByVersionId(any())).thenReturn(List.of());
    }

    @Test
    void publishingANewVersionSupersedesTheActivePublishedVersion() {
        when(versionRepository.findForUpdate(draft.getId())).thenReturn(Optional.of(draft));
        when(versionRepository.findFirstByAssessmentIdAndStatusOrderByVersionNumberDesc(
                assessment.getId(), AssessmentVersionStatus.PUBLISHED))
                .thenReturn(Optional.of(published));

        service.publish(assessment.getId(), draft.getId());

        assertThat(draft.getStatus()).isEqualTo(AssessmentVersionStatus.PUBLISHED);
        assertThat(draft.getPublishedAt()).isNotNull();
        assertThat(draft.getPublishedBy()).isEqualTo(admin);
        assertThat(published.getStatus()).isEqualTo(AssessmentVersionStatus.SUPERSEDED);
        assertThat(published.getSupersededAt()).isNotNull();
        verify(versionRepository).findForUpdate(draft.getId());
        verify(changeRepository).save(any(AssessmentChange.class));
        verify(audit).record(any(User.class), any(), any(), any(), any());
    }

    @Test
    void anAlreadyPublishedAssessmentVersionCannotBePublishedAgain() {
        when(versionRepository.findForUpdate(published.getId())).thenReturn(Optional.of(published));

        assertThatThrownBy(() -> service.publish(assessment.getId(), published.getId()))
                .isInstanceOf(ConflictException.class);

        assertThat(published.getStatus()).isEqualTo(AssessmentVersionStatus.PUBLISHED);
        verify(versionRepository, never()).save(any(AssessmentVersion.class));
    }

    @Test
    void creatingTheNextVersionCopiesThePublishedCandidateAndInvigilatorRoster() {
        StudentProfile student = StudentProfile.builder().id(UUID.randomUUID())
                .organization(organization).branch(branch).currentClassSection(section)
                .firstName("Sam").lastName("Learner").admissionNumber("ADM-1")
                .enrollmentStatus(EnrollmentStatus.ACTIVE).build();
        AssessmentSession origin = AssessmentSession.builder().id(UUID.randomUUID())
                .version(published).subject(subject).assessmentDate(LocalDate.of(2026, 11, 21))
                .startTime(LocalTime.of(9, 0)).endTime(LocalTime.of(11, 0)).build();
        AssessmentConfig component = AssessmentConfig.builder().id(UUID.randomUUID())
                .name("Exam").deliveryMode(AssessmentDeliveryMode.CBT)
                .aggregationPolicy(AssessmentAggregationPolicy.SINGLE).build();
        origin.setClassSections(new LinkedHashSet<>(List.of(AssessmentSessionClass.builder()
                .id(UUID.randomUUID()).session(origin).classSection(section)
                .assessmentConfig(component)
                .deliveryModeSnapshot(AssessmentDeliveryMode.CBT)
                .aggregationPolicySnapshot(AssessmentAggregationPolicy.SINGLE).build())));
        origin.setCandidates(new LinkedHashSet<>(List.of(AssessmentCandidate.builder()
                .id(UUID.randomUUID()).session(origin).studentProfile(student)
                .source(CandidateSource.CLASS_DERIVED).included(true).build())));
        origin.setInvigilators(new LinkedHashSet<>(List.of(AssessmentInvigilator.builder()
                .id(UUID.randomUUID()).session(origin).user(admin)
                .invigilatorRole(InvigilatorRole.CHIEF).build())));

        when(versionRepository.findFirstByAssessmentIdOrderByVersionNumberDesc(assessment.getId()))
                .thenReturn(Optional.of(published));
        when(versionRepository.findMaxVersionNumber(assessment.getId())).thenReturn(1);
        when(sessionRepository.findDetailedByVersionId(published.getId()))
                .thenReturn(List.of(origin));
        when(sessionRepository.save(any(AssessmentSession.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(sessionClassRepository.save(any(AssessmentSessionClass.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(candidateRepository.save(any(AssessmentCandidate.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(invigilatorRepository.save(any(AssessmentInvigilator.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.createVersion(assessment.getId(), "Correct the approved examination schedule.");

        ArgumentCaptor<AssessmentVersion> savedVersion = ArgumentCaptor.forClass(AssessmentVersion.class);
        verify(versionRepository).save(savedVersion.capture());
        assertThat(savedVersion.getValue().getVersionNumber()).isEqualTo(2);
        assertThat(savedVersion.getValue().getStatus()).isEqualTo(AssessmentVersionStatus.DRAFT);

        ArgumentCaptor<AssessmentCandidate> copiedCandidate =
                ArgumentCaptor.forClass(AssessmentCandidate.class);
        verify(candidateRepository).save(copiedCandidate.capture());
        assertThat(copiedCandidate.getValue().getStudentProfile()).isEqualTo(student);
        assertThat(copiedCandidate.getValue().getIncluded()).isTrue();

        ArgumentCaptor<AssessmentInvigilator> copiedInvigilator =
                ArgumentCaptor.forClass(AssessmentInvigilator.class);
        verify(invigilatorRepository).save(copiedInvigilator.capture());
        assertThat(copiedInvigilator.getValue().getUser()).isEqualTo(admin);
        assertThat(copiedInvigilator.getValue().getInvigilatorRole())
                .isEqualTo(InvigilatorRole.CHIEF);

        ArgumentCaptor<AssessmentSessionClass> copiedMapping =
                ArgumentCaptor.forClass(AssessmentSessionClass.class);
        verify(sessionClassRepository).save(copiedMapping.capture());
        assertThat(copiedMapping.getValue().getAssessmentConfig()).isEqualTo(component);
        assertThat(copiedMapping.getValue().getDeliveryModeSnapshot())
                .isEqualTo(AssessmentDeliveryMode.CBT);
        assertThat(copiedMapping.getValue().getAggregationPolicySnapshot())
                .isEqualTo(AssessmentAggregationPolicy.SINGLE);

        // The published version and its roster are not mutated.
        assertThat(published.getStatus()).isEqualTo(AssessmentVersionStatus.PUBLISHED);
        assertThat(origin.getVersion()).isEqualTo(published);
        assertThat(origin.getCandidates()).hasSize(1);
    }
}
