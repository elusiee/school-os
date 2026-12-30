package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentSessionRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentType;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentChangeRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionChangeHistoryRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionClassRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentVersionRepository;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.repository.ClassSectionSubjectRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.academic.timetable.repository.TimetableEntryRepository;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AssessmentSessionDraftValidationTest {

    private final AssessmentService assessmentService = mock(AssessmentService.class);
    private final AssessmentVersionRepository versionRepository = mock(AssessmentVersionRepository.class);
    private final AssessmentSessionRepository sessionRepository = mock(AssessmentSessionRepository.class);
    private final AssessmentSessionClassRepository sessionClassRepository =
            mock(AssessmentSessionClassRepository.class);
    private final AssessmentConfigRepository assessmentConfigRepository =
            mock(AssessmentConfigRepository.class);
    private final AssessmentCandidateRepository candidateRepository =
            mock(AssessmentCandidateRepository.class);
    private final AssessmentInvigilatorRepository invigilatorRepository =
            mock(AssessmentInvigilatorRepository.class);
    private final ClassSectionSubjectRepository classSectionSubjectRepository =
            mock(ClassSectionSubjectRepository.class);
    private final TimetableEntryRepository timetableEntryRepository = mock(TimetableEntryRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ScheduleAccessService access = mock(ScheduleAccessService.class);
    private final AuditService audit = mock(AuditService.class);
    private final AssessmentAccessService accessControl = mock(AssessmentAccessService.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final SecurityContextHelper securityHelper = mock(SecurityContextHelper.class);
    private final AssessmentSessionChangeHistoryRepository historyRepository =
            mock(AssessmentSessionChangeHistoryRepository.class);
    private final ParentStudentMappingRepository parentMappingRepository =
            mock(ParentStudentMappingRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final AtomicReference<com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession>
            persistedSession = new AtomicReference<>();

    private Assessment assessment;
    private AssessmentVersion draft;
    private Subject subject;
    private ClassSection classSection;
    private AssessmentSessionService service;

    @BeforeEach
    void setUp() {
        Organization organization = Organization.builder()
                .id(UUID.randomUUID()).name("School").slug("school").build();
        Branch branch = Branch.builder()
                .id(UUID.randomUUID()).name("Main").organization(organization).build();
        AcademicSession academicSession = AcademicSession.builder()
                .id(UUID.randomUUID()).name("2026/2027").build();
        Term term = Term.builder()
                .id(UUID.randomUUID()).name("First Term").academicSession(academicSession).build();
        assessment = Assessment.builder()
                .id(UUID.randomUUID())
                .organization(organization)
                .branch(branch)
                .academicSession(academicSession)
                .term(term)
                .name("Finals")
                .assessmentType(AssessmentType.FINAL_EXAMINATION)
                .startDate(LocalDate.of(2026, 11, 20))
                .endDate(LocalDate.of(2026, 11, 30))
                .isActive(true)
                .build();
        draft = AssessmentVersion.builder()
                .id(UUID.randomUUID())
                .assessment(assessment)
                .versionNumber(1)
                .status(AssessmentVersionStatus.DRAFT)
                .build();
        subject = Subject.builder()
                .id(UUID.randomUUID()).organization(organization)
                .name("Mathematics").code("MTH").isActive(true).build();
        classSection = ClassSection.builder()
                .id(UUID.randomUUID()).organization(organization).branch(branch)
                .academicSession(academicSession).name("JSS 1A").build();

        when(assessmentService.lockAssessment(assessment.getId(), "ASSESSMENT_UPDATE"))
                .thenReturn(assessment);
        when(assessmentService.workingVersion(assessment)).thenReturn(draft);
        when(access.subject(subject.getId())).thenReturn(subject);
        when(access.classSection(classSection.getId())).thenReturn(classSection);
        when(accessControl.scopeAny("ASSESSMENT_UPDATE"))
                .thenReturn(new AssessmentAccessService.SectionScope(true, Set.of()));
        when(classSectionSubjectRepository.existsByClassSectionIdAndSubjectId(
                classSection.getId(), subject.getId())).thenReturn(true);
        when(sessionRepository.save(any())).thenAnswer(invocation -> {
            var session = (com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession)
                    invocation.getArgument(0);
            if (session.getId() == null) {
                session.setId(UUID.randomUUID());
            }
            persistedSession.set(session);
            return session;
        });
        when(sessionRepository.findDetailedByVersionId(draft.getId()))
                .thenAnswer(invocation -> persistedSession.get() == null
                        ? List.of() : List.of(persistedSession.get()));
        when(sessionRepository.findDetailedById(any()))
                .thenAnswer(invocation -> Optional.ofNullable(persistedSession.get()));
        when(sessionRepository.findByIdAndVersionId(any(), any()))
                .thenAnswer(invocation -> Optional.ofNullable(persistedSession.get()));
        when(candidateRepository.findByVersionId(draft.getId())).thenReturn(List.of());
        when(candidateRepository.findPublishedForBranchBetweenExcludingAssessment(any(), any(), any(), any()))
                .thenReturn(List.of());
        when(invigilatorRepository.findByVersionId(draft.getId())).thenReturn(List.of());
        when(sessionRepository.findPublishedForBranchBetweenExcludingAssessment(any(), any(), any(), any()))
                .thenReturn(List.of());

        AssessmentValidationService validationService = new AssessmentValidationService(
                candidateRepository, invigilatorRepository, sessionRepository, sessionClassRepository,
                assessmentConfigRepository, classSectionSubjectRepository, timetableEntryRepository,
                userRepository);
        service = new AssessmentSessionService(
                assessmentService, versionRepository, sessionRepository, sessionClassRepository,
                assessmentConfigRepository, validationService, access, audit, accessControl,
                authorizationService, securityHelper, historyRepository, parentMappingRepository,
                notificationService);
    }

    @Test
    void createsDraftSessionWithoutAnInvigilator() {
        var response = service.create(assessment.getId(), request());

        assertThat(response.id()).isNotNull();
        assertThat(response.invigilators()).isEmpty();
    }

    @Test
    void editsDraftSessionWithoutAnInvigilator() {
        var session = com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession.builder()
                .id(UUID.randomUUID())
                .version(draft)
                .subject(subject)
                .assessmentDate(LocalDate.of(2026, 11, 21))
                .startTime(LocalTime.of(9, 0))
                .endTime(LocalTime.of(10, 0))
                .build();
        persistedSession.set(session);

        var response = service.update(assessment.getId(), session.getId(), request());

        assertThat(response.id()).isEqualTo(session.getId());
        assertThat(response.invigilators()).isEmpty();
    }

    private AssessmentSessionRequest request() {
        return new AssessmentSessionRequest(subject.getId(), LocalDate.of(2026, 11, 21),
                LocalTime.of(9, 0), LocalTime.of(10, 0), null,
                List.of(classSection.getId()), null);
    }
}
