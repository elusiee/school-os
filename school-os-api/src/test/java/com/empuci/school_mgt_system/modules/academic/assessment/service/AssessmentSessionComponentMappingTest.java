package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.common.service.AuthorizationService;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentSessionRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSessionResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentType;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionClassRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionChangeHistoryRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentVersionRepository;
import com.empuci.school_mgt_system.modules.student.repository.ParentStudentMappingRepository;
import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.modules.academic.entity.AcademicSession;
import com.empuci.school_mgt_system.modules.academic.entity.ClassSection;
import com.empuci.school_mgt_system.modules.academic.entity.Classes;
import com.empuci.school_mgt_system.modules.academic.entity.Subject;
import com.empuci.school_mgt_system.modules.academic.entity.Term;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentAggregationPolicy;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentConfig;
import com.empuci.school_mgt_system.modules.grading.entity.AssessmentDeliveryMode;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.identity.entity.ResourceType;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.SecurityContextHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssessmentSessionComponentMappingTest {

    private final AssessmentService assessmentService = mock(AssessmentService.class);
    private final AssessmentVersionRepository versionRepository = mock(AssessmentVersionRepository.class);
    private final AssessmentSessionRepository sessionRepository = mock(AssessmentSessionRepository.class);
    private final AssessmentSessionClassRepository sessionClassRepository =
            mock(AssessmentSessionClassRepository.class);
    private final AssessmentConfigRepository configRepository = mock(AssessmentConfigRepository.class);
    private final AssessmentValidationService validationService = mock(AssessmentValidationService.class);
    private final ScheduleAccessService access = mock(ScheduleAccessService.class);
    private final AuditService audit = mock(AuditService.class);
    private final AssessmentAccessService accessControl = mock(AssessmentAccessService.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final SecurityContextHelper securityHelper = mock(SecurityContextHelper.class);

    private final UUID userId = UUID.randomUUID();
    private final Organization organization = Organization.builder().id(UUID.randomUUID())
            .name("School").slug("school").build();
    private final Branch branch = Branch.builder().id(UUID.randomUUID()).name("Main")
            .organization(organization).build();
    private final AcademicSession academicSession = AcademicSession.builder().id(UUID.randomUUID())
            .name("2026/2027").organization(organization).build();
    private final Term term = Term.builder().id(UUID.randomUUID()).name("First Term")
            .academicSession(academicSession).build();
    private final Classes grade = Classes.builder().id(UUID.randomUUID()).name("Grade 1")
            .organization(organization).build();
    private final ClassSection section = ClassSection.builder().id(UUID.randomUUID()).name("A")
            .organization(organization).branch(branch).academicSession(academicSession)
            .classes(grade).build();
    private final Subject subject = Subject.builder().id(UUID.randomUUID()).name("Maths")
            .organization(organization).build();
    private final User actor = User.builder().id(userId).organization(organization)
            .firstName("Admin").lastName("User").email("admin@school.test").build();
    private final Assessment assessment = Assessment.builder().id(UUID.randomUUID())
            .organization(organization).branch(branch).academicSession(academicSession)
            .term(term).name("Finals").assessmentType(AssessmentType.FINAL_EXAMINATION).build();
    private final AssessmentVersion version = AssessmentVersion.builder().id(UUID.randomUUID())
            .assessment(assessment).versionNumber(1).build();
    private final AssessmentConfig component = AssessmentConfig.builder().id(UUID.randomUUID())
            .name("Exam").organization(organization).branch(branch).academicSession(academicSession)
            .term(term).subject(subject).classes(grade).isLocked(true)
            .deliveryMode(AssessmentDeliveryMode.CBT)
            .aggregationPolicy(AssessmentAggregationPolicy.SINGLE).build();

    private final AtomicReference<AssessmentSession> savedSession = new AtomicReference<>();
    private AssessmentSessionService service;

    @BeforeEach
    void setUp() {
        service = new AssessmentSessionService(assessmentService, versionRepository, sessionRepository,
                sessionClassRepository, configRepository, validationService, access, audit, accessControl,
                authorizationService, securityHelper,
                mock(AssessmentSessionChangeHistoryRepository.class),
                mock(ParentStudentMappingRepository.class),
                mock(NotificationService.class));
        when(assessmentService.lockAssessment(assessment.getId(), "ASSESSMENT_UPDATE"))
                .thenReturn(assessment);
        when(assessmentService.workingVersion(assessment)).thenReturn(version);
        when(accessControl.scopeAny("ASSESSMENT_UPDATE"))
                .thenReturn(new AssessmentAccessService.SectionScope(true, Set.of()));
        when(access.classSection(section.getId())).thenReturn(section);
        when(access.subject(subject.getId())).thenReturn(subject);
        when(access.currentActor()).thenReturn(actor);
        when(access.organizationId()).thenReturn(organization.getId());
        when(access.branchId()).thenReturn(branch.getId());
        when(securityHelper.getAuthenticatedUserId()).thenReturn(userId);
        when(configRepository.findForUpdateById(component.getId()))
                .thenReturn(Optional.of(component));
        when(authorizationService.hasResourceAccess(userId, organization.getId(), branch.getId(),
                "ASSESSMENT_CONFIG_UPDATE", ResourceType.ASSESSMENT_CONFIG, component.getId()))
                .thenReturn(true);
        when(sessionRepository.save(any(AssessmentSession.class))).thenAnswer(invocation -> {
            AssessmentSession session = invocation.getArgument(0);
            if (session.getId() == null) {
                session.setId(UUID.randomUUID());
            }
            savedSession.set(session);
            return session;
        });
        when(sessionRepository.findDetailedById(any()))
                .thenAnswer(invocation -> Optional.ofNullable(savedSession.get()));
    }

    @Test
    void createStoresAndReturnsExactComponentAndDeliverySnapshot() {
        AssessmentSessionResponse response = service.create(assessment.getId(),
                request(Map.of(section.getId(), component.getId())));

        var savedMapping = savedSession.get().getClassSections().iterator().next();
        assertThat(savedMapping.getAssessmentConfig()).isSameAs(component);
        assertThat(savedMapping.getDeliveryModeSnapshot()).isEqualTo(AssessmentDeliveryMode.CBT);
        assertThat(savedMapping.getAggregationPolicySnapshot())
                .isEqualTo(AssessmentAggregationPolicy.SINGLE);
        assertThat(response.componentMappings()).hasSize(1);
        assertThat(response.componentMappings().getFirst().assessmentConfigId())
                .isEqualTo(component.getId());
        assertThat(response.componentMappings().getFirst().deliveryMode())
                .isEqualTo(AssessmentDeliveryMode.CBT);
        assertThat(response.componentMappings().getFirst().aggregationPolicy())
                .isEqualTo(AssessmentAggregationPolicy.SINGLE);
    }

    @Test
    void rejectsComponentFromAnotherClassBeforeSaving() {
        component.setClasses(Classes.builder().id(UUID.randomUUID()).name("Grade 2").build());

        assertThatThrownBy(() -> service.create(assessment.getId(),
                request(Map.of(section.getId(), component.getId()))))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("does not match");

        verify(sessionRepository, never()).save(any(AssessmentSession.class));
    }

    @Test
    void rejectsAnotherActivityForSingleCbtComponent() {
        when(sessionClassRepository.countOtherAssessmentsForConfig(component.getId(), assessment.getId()))
                .thenReturn(1L);

        assertThatThrownBy(() -> service.create(assessment.getId(),
                request(Map.of(section.getId(), component.getId()))))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("only one assessment activity");

        verify(sessionRepository, never()).save(any(AssessmentSession.class));
    }

    @Test
    void requiresResourceScopedAssessmentConfigUpdateAccess() {
        when(authorizationService.hasResourceAccess(userId, organization.getId(), branch.getId(),
                "ASSESSMENT_CONFIG_UPDATE", ResourceType.ASSESSMENT_CONFIG, component.getId()))
                .thenReturn(false);

        assertThatThrownBy(() -> service.create(assessment.getId(),
                request(Map.of(section.getId(), component.getId()))))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Assessment component not found");

        verify(sessionRepository, never()).save(any(AssessmentSession.class));
    }

    @Test
    void legacyUpdateWithoutMappingFieldPreservesExistingPublishedSnapshot() {
        AssessmentSession existing = AssessmentSession.builder().id(UUID.randomUUID())
                .version(version).subject(subject).assessmentDate(LocalDate.of(2026, 11, 21))
                .startTime(LocalTime.of(9, 0)).endTime(LocalTime.of(11, 0)).build();
        existing.setClassSections(new java.util.LinkedHashSet<>(List.of(
                AssessmentSessionClass.builder().id(UUID.randomUUID()).session(existing)
                        .classSection(section).assessmentConfig(component)
                        .deliveryModeSnapshot(AssessmentDeliveryMode.CBT)
                        .aggregationPolicySnapshot(AssessmentAggregationPolicy.SINGLE).build())));
        savedSession.set(existing);
        when(accessControl.scope("ASSESSMENT_UPDATE"))
                .thenReturn(new AssessmentAccessService.SectionScope(true, Set.of()));
        when(sessionRepository.findByIdAndVersionId(existing.getId(), version.getId()))
                .thenReturn(Optional.of(existing));

        AssessmentSessionResponse response = service.update(assessment.getId(), existing.getId(),
                new AssessmentSessionRequest(subject.getId(), LocalDate.of(2026, 11, 21),
                        LocalTime.of(9, 0), LocalTime.of(11, 0), null, List.of(section.getId()),
                        "Updated note"));

        assertThat(response.componentMappings()).hasSize(1);
        assertThat(response.componentMappings().getFirst().assessmentConfigId())
                .isEqualTo(component.getId());
        assertThat(response.componentMappings().getFirst().deliveryMode())
                .isEqualTo(AssessmentDeliveryMode.CBT);
    }

    private AssessmentSessionRequest request(Map<UUID, UUID> componentMappings) {
        return new AssessmentSessionRequest(subject.getId(), LocalDate.of(2026, 11, 21),
                LocalTime.of(9, 0), LocalTime.of(11, 0), null, List.of(section.getId()),
                "CBT", componentMappings);
    }

}
