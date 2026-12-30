package com.empuci.school_mgt_system.modules.gate.service;

import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.dto.request.DismissalTimeWindowRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.GateDismissalPolicyUpdateRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.ManualStudentDepartureRequest;
import com.empuci.school_mgt_system.modules.gate.dto.request.StudentDismissalConfirmRequest;
import com.empuci.school_mgt_system.modules.gate.entity.GateConfiguration;
import com.empuci.school_mgt_system.modules.gate.entity.GateDismissalPolicyWindow;
import com.empuci.school_mgt_system.modules.gate.entity.GateEvent;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalAuthorization;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalDecision;
import com.empuci.school_mgt_system.modules.gate.entity.StudentDismissalDecisionWindow;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventType;
import com.empuci.school_mgt_system.modules.gate.enums.GateEventMethod;
import com.empuci.school_mgt_system.modules.gate.enums.GatePolicyEvaluationOutcome;
import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionSource;
import com.empuci.school_mgt_system.modules.gate.enums.StudentDismissalDecisionStatus;
import com.empuci.school_mgt_system.modules.gate.repository.GateConfigurationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateDismissalPolicyClassRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateDismissalPolicyWindowRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateEventRepository;
import com.empuci.school_mgt_system.modules.gate.repository.GateLocationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalAuthorizationRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalDecisionHistoryRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalDecisionRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalDecisionWindowRepository;
import com.empuci.school_mgt_system.modules.gate.repository.StudentDismissalSuspensionRepository;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.identity.repository.UserRepository;
import com.empuci.school_mgt_system.modules.media.service.AssetService;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.repository.BranchRepository;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import com.empuci.school_mgt_system.common.service.ParentPortalAccessService;
import com.empuci.school_mgt_system.security.BranchContext;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StudentDismissalServiceTest {

    @Mock private StudentIdCardService studentIdCardService;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private StudentDismissalAuthorizationRepository authorizationRepository;
    @Mock private StudentDismissalDecisionRepository decisionRepository;
    @Mock private StudentDismissalDecisionWindowRepository decisionWindowRepository;
    @Mock private StudentDismissalDecisionHistoryRepository historyRepository;
    @Mock private StudentDismissalSuspensionRepository suspensionRepository;
    @Mock private GateConfigurationRepository gateConfigurationRepository;
    @Mock private GateDismissalPolicyWindowRepository policyWindowRepository;
    @Mock private GateDismissalPolicyClassRepository policyClassRepository;
    @Mock private GateEventRepository gateEventRepository;
    @Mock private GateLocationRepository gateLocationRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private com.empuci.school_mgt_system.modules.academic.repository.ClassesRepository classesRepository;
    @Mock private UserRepository userRepository;
    @Mock private ParentPortalAccessService parentPortalAccessService;
    @Mock private AssetService assetService;
    @Mock private AuditService auditService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private GatePolicyEvaluator gatePolicyEvaluator;

    private final UUID organizationId = UUID.randomUUID();
    private final UUID branchId = UUID.randomUUID();
    private final UUID studentId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final String cardToken = "A".repeat(48);
    private final StudentDismissalPolicyEvaluator evaluator = new StudentDismissalPolicyEvaluator();
    private StudentDismissalService service;

    @BeforeEach
    void setUp() {
        TenantContext.setOrganizationId(organizationId);
        BranchContext.setBranchId(branchId);
        service = new StudentDismissalService(
                evaluator, gatePolicyEvaluator, studentIdCardService, studentProfileRepository, authorizationRepository,
                decisionRepository, decisionWindowRepository, historyRepository, suspensionRepository,
                gateConfigurationRepository, policyWindowRepository, policyClassRepository, gateEventRepository,
                gateLocationRepository, branchRepository, classesRepository, userRepository,
                parentPortalAccessService, assetService, auditService, eventPublisher);
    }

    @AfterEach
    void clearContext() {
        TenantContext.clear();
        BranchContext.clear();
    }

    @Test
    void flushesExistingPolicyWindowsBeforeSavingTheirReplacement() {
        Branch branch = Branch.builder().id(branchId).name("North Campus").timezone("UTC").build();
        UUID configurationId = UUID.randomUUID();
        GateConfiguration configuration = GateConfiguration.builder()
                .id(configurationId)
                .branch(branch)
                .active(true)
                .pickupVerificationRequired(true)
                .build();
        GateDismissalPolicyWindow existingWindow = GateDismissalPolicyWindow.builder()
                .id(UUID.randomUUID())
                .gateConfiguration(configuration)
                .dayOfWeek(1)
                .startTime(LocalTime.of(2, 0))
                .endTime(LocalTime.of(4, 0))
                .build();
        List<GateDismissalPolicyWindow> existingWindows = List.of(existingWindow);
        User actor = new User();
        actor.setId(actorId);
        GateDismissalPolicyUpdateRequest request = new GateDismissalPolicyUpdateRequest(
                true,
                true,
                true,
                null,
                null,
                Set.of(),
                List.of(new DismissalTimeWindowRequest(1, LocalTime.of(2, 0), LocalTime.of(4, 0))));

        when(branchRepository.findByIdAndOrganizationId(branchId, organizationId)).thenReturn(Optional.of(branch));
        when(gateConfigurationRepository.findForUpdateByBranchIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(configuration));
        when(gateConfigurationRepository.saveAndFlush(configuration)).thenReturn(configuration);
        when(policyWindowRepository.findAllByGateConfigurationIdOrderByDayOfWeekAscStartTimeAsc(configurationId))
                .thenReturn(existingWindows, existingWindows, List.of());
        when(policyClassRepository.findAllByGateConfigurationId(configurationId)).thenReturn(List.of());
        when(userRepository.findById(actorId)).thenReturn(Optional.of(actor));

        service.updatePolicy(branchId, request, actorId);

        InOrder windowOrder = inOrder(policyWindowRepository);
        windowOrder.verify(policyWindowRepository).deleteAll(existingWindows);
        windowOrder.verify(policyWindowRepository).flush();
        windowOrder.verify(policyWindowRepository).saveAll(anyList());
    }

    @Test
    void invalidStudentQrDoesNotReturnOrLookUpAStudentProfile() {
        when(studentIdCardService.findActiveCardToken(cardToken, organizationId, branchId))
                .thenReturn(Optional.empty());

        var response = service.preview(cardToken);

        assertThat(response.qrType()).isEqualTo("STUDENT_ID");
        assertThat(response.studentProfileId()).isNull();
        assertThat(response.studentName()).isNull();
        assertThat(response.profilePhotoUrl()).isNull();
        assertThat(response.decision().code())
                .isEqualTo(StudentDismissalPolicyEvaluator.Code.INVALID_STUDENT);
        verify(studentProfileRepository, never()).findByIdAndBranchIdAndOrganizationId(any(), any(), any());
    }

    @Test
    void parentCannotReadDismissalStateForAnUnlinkedStudent() {
        when(parentPortalAccessService.isParentPortalUser(actorId, organizationId)).thenReturn(true);
        when(parentPortalAccessService.isLinkedChild(actorId, studentId, organizationId)).thenReturn(false);

        assertThatThrownBy(() -> service.parentState(studentId, actorId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("not linked to this student");

        verify(studentProfileRepository, never()).findByIdAndOrganizationId(any(), any());
    }

    @Test
    void legacyGateQrIdentifiesOnlyAndNeverSatisfiesTheCardAuthorizationRequirement() {
        Branch branch = Branch.builder().id(branchId).timezone("UTC").build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .firstName("Ada")
                .lastName("Learner")
                .branch(branch)
                .profilePhotoAssetId(UUID.randomUUID())
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .isArchived(false)
                .build();
        when(studentProfileRepository.findByIdAndBranchIdAndOrganizationId(studentId, branchId, organizationId))
                .thenReturn(Optional.of(student));
        when(gateEventRepository.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDescRecordedAtDesc(
                organizationId, branchId, studentId)).thenReturn(Optional.empty());

        var response = service.preview("GATE:" + studentId);

        assertThat(response.qrType()).isEqualTo("LEGACY_STUDENT_LOOKUP");
        assertThat(response.studentProfileId()).isEqualTo(studentId);
        assertThat(response.profilePhotoUrl()).contains(studentId.toString());
        assertThat(response.decision().code())
                .isEqualTo(StudentDismissalPolicyEvaluator.Code.STUDENT_CARD_REQUIRED);
        verify(studentIdCardService, never()).findActiveCardToken(any(), any(), any());
    }

    @Test
    void cardRevokedBetweenPreviewAndConfirmationCannotRecordDeparture() {
        Branch branch = Branch.builder().id(branchId).timezone("UTC").build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .branch(branch)
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .isArchived(false)
                .build();
        when(studentIdCardService.findActiveStudentIdForToken(cardToken, organizationId, branchId))
                .thenReturn(Optional.of(studentId));
        when(studentProfileRepository.findForGateMovement(studentId, branchId, organizationId))
                .thenReturn(Optional.of(student));
        when(studentIdCardService.findActiveCardTokenForUpdate(cardToken, organizationId, branchId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.confirmDeparture(
                new StudentDismissalConfirmRequest(cardToken, null, null), actorId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("invalid or has been replaced");

        verify(gateEventRepository, never()).saveAndFlush(any(GateEvent.class));
    }

    @Test
    void finalDepartureConfirmationReevaluatesAuthorizationAndDoesNotRecordARejectedScan() {
        Instant now = Instant.now();
        Branch branch = Branch.builder().id(branchId).timezone("UTC").build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .branch(branch)
                .dateOfBirth(LocalDate.of(2000, 1, 1))
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .isArchived(false)
                .build();
        StudentDismissalAuthorization authorization = StudentDismissalAuthorization.builder()
                .id(UUID.randomUUID())
                .branch(branch)
                .studentProfile(student)
                .build();
        GateConfiguration configuration = GateConfiguration.builder()
                .id(UUID.randomUUID())
                .branch(branch)
                .active(true)
                .selfDismissalEnabled(true)
                .parentSelfDismissalManagementEnabled(true)
                .schoolSelfDismissalManagementEnabled(true)
                .build();

        when(gateConfigurationRepository.findForUpdateByBranchIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(configuration));
        when(studentIdCardService.findActiveStudentIdForToken(cardToken, organizationId, branchId))
                .thenReturn(Optional.of(studentId));
        when(studentIdCardService.findActiveCardTokenForUpdate(cardToken, organizationId, branchId))
                .thenReturn(Optional.of(new StudentIdCardService.VerifiedStudentCard(student, 1)));
        when(studentProfileRepository.findForGateMovement(studentId, branchId, organizationId))
                .thenReturn(Optional.of(student));
        when(authorizationRepository.lockByScope(organizationId, branchId, studentId))
                .thenReturn(Optional.of(authorization));
        when(gateEventRepository.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDescRecordedAtDesc(
                organizationId, branchId, studentId))
                .thenReturn(Optional.of(GateEvent.builder()
                        .eventType(GateEventType.ARRIVAL)
                        .eventTime(now.minusSeconds(60))
                        .build()));
        when(gatePolicyEvaluator.evaluate(any(StudentProfile.class), any(Instant.class), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.FAIL_CLOSED,
                        false, false, false, true, List.of(),
                        "Policy data is unavailable."));

        assertThatThrownBy(() -> service.confirmDeparture(
                new StudentDismissalConfirmRequest(cardToken, null, null), actorId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Policy data is unavailable");

        verify(gateEventRepository, never()).saveAndFlush(any(GateEvent.class));
    }

    @Test
    void branchWithoutPickupVerificationKeepsStandardDepartureButRequiresStaffConfirmation() {
        Branch branch = Branch.builder().id(branchId).timezone("UTC").build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .branch(branch)
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .isArchived(false)
                .build();
        GateConfiguration configuration = GateConfiguration.builder()
                .id(UUID.randomUUID())
                .branch(branch)
                .active(true)
                .pickupVerificationRequired(false)
                .selfDismissalEnabled(false)
                .build();
        User actor = new User();
        actor.setId(actorId);
        when(gateConfigurationRepository.findForUpdateByBranchIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(configuration));
        when(studentIdCardService.findActiveCardToken(cardToken, organizationId, branchId))
                .thenReturn(Optional.of(new StudentIdCardService.VerifiedStudentCard(student, 1)));
        when(studentIdCardService.findActiveStudentIdForToken(cardToken, organizationId, branchId))
                .thenReturn(Optional.of(studentId));
        when(studentIdCardService.findActiveCardTokenForUpdate(cardToken, organizationId, branchId))
                .thenReturn(Optional.of(new StudentIdCardService.VerifiedStudentCard(student, 1)));
        when(studentProfileRepository.findForGateMovement(studentId, branchId, organizationId))
                .thenReturn(Optional.of(student));
        when(authorizationRepository.findByOrganizationIdAndBranchIdAndStudentProfileId(
                organizationId, branchId, studentId)).thenReturn(Optional.empty());
        when(authorizationRepository.lockByScope(organizationId, branchId, studentId))
                .thenReturn(Optional.empty());
        when(gateEventRepository.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDescRecordedAtDesc(
                organizationId, branchId, studentId))
                .thenReturn(Optional.of(GateEvent.builder()
                        .eventType(GateEventType.ARRIVAL)
                        .eventTime(Instant.now().minusSeconds(60))
                        .build()));
        when(userRepository.findById(actorId)).thenReturn(Optional.of(actor));
        when(gateEventRepository.saveAndFlush(any(GateEvent.class))).thenAnswer(invocation -> {
            GateEvent event = invocation.getArgument(0);
            event.setId(UUID.randomUUID());
            return event;
        });
        when(gatePolicyEvaluator.evaluate(any(StudentProfile.class), any(Instant.class), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT,
                        true, false, false, false, List.of(),
                        "Policy allows independent departure."));

        var preview = service.preview(cardToken);

        assertThat(preview.decision().allowed()).isTrue();
        assertThat(preview.decision().explanation()).contains("Policy allows independent departure");
        var confirmation = service.confirmDeparture(
                new StudentDismissalConfirmRequest(cardToken, null, null), actorId);

        assertThat(confirmation.recorded()).isTrue();
        assertThat(confirmation.decision().code())
                .isEqualTo(StudentDismissalPolicyEvaluator.Code.ALLOWED_TO_LEAVE);
        org.mockito.ArgumentCaptor<GateEvent> saved = org.mockito.ArgumentCaptor.forClass(GateEvent.class);
        verify(gateEventRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getDismissalAuthorization()).isNull();
    }

    @Test
    void confirmsOnlyAfterCurrentPolicyAndStudentDecisionBothAllowDeparture() {
        Instant now = Instant.now();
        DayOfWeek today = now.atZone(java.time.ZoneId.of("UTC")).getDayOfWeek();
        Branch branch = Branch.builder().id(branchId).timezone("UTC").build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .firstName("Ada")
                .lastName("Learner")
                .admissionNumber("A-1")
                .branch(branch)
                .dateOfBirth(LocalDate.of(2000, 1, 1))
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .isArchived(false)
                .build();
        StudentDismissalAuthorization authorization = StudentDismissalAuthorization.builder()
                .id(UUID.randomUUID())
                .branch(branch)
                .studentProfile(student)
                .updatedAt(Instant.EPOCH)
                .build();
        GateConfiguration configuration = GateConfiguration.builder()
                .id(UUID.randomUUID())
                .branch(branch)
                .active(true)
                .selfDismissalEnabled(true)
                .parentSelfDismissalManagementEnabled(true)
                .schoolSelfDismissalManagementEnabled(true)
                .build();
        StudentDismissalDecision schoolDecision = StudentDismissalDecision.builder()
                .id(UUID.randomUUID())
                .authorization(authorization)
                .decisionSource(StudentDismissalDecisionSource.SCHOOL)
                .decisionStatus(StudentDismissalDecisionStatus.ENABLED)
                .decidedAt(Instant.EPOCH)
                .build();
        StudentDismissalDecisionWindow allowedWindow = StudentDismissalDecisionWindow.builder()
                .decision(schoolDecision)
                .dayOfWeek(today.getValue())
                .startTime(LocalTime.MIDNIGHT)
                .endTime(LocalTime.MAX)
                .build();
        GateDismissalPolicyWindow branchWindow = GateDismissalPolicyWindow.builder()
                .dayOfWeek(today.getValue())
                .startTime(LocalTime.MIDNIGHT)
                .endTime(LocalTime.MAX)
                .build();
        User actor = new User();
        actor.setId(actorId);

        when(gateConfigurationRepository.findForUpdateByBranchIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(configuration));
        when(studentIdCardService.findActiveStudentIdForToken(cardToken, organizationId, branchId))
                .thenReturn(Optional.of(studentId));
        when(studentIdCardService.findActiveCardTokenForUpdate(cardToken, organizationId, branchId))
                .thenReturn(Optional.of(new StudentIdCardService.VerifiedStudentCard(student, 1)));
        when(studentProfileRepository.findForGateMovement(studentId, branchId, organizationId))
                .thenReturn(Optional.of(student));
        when(authorizationRepository.lockByScope(organizationId, branchId, studentId))
                .thenReturn(Optional.of(authorization));
        when(gateEventRepository.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDescRecordedAtDesc(
                organizationId, branchId, studentId))
                .thenReturn(Optional.of(GateEvent.builder()
                        .eventType(GateEventType.ARRIVAL)
                        .eventTime(now.minusSeconds(60))
                        .build()));
        when(userRepository.findById(actorId)).thenReturn(Optional.of(actor));
        when(gateEventRepository.saveAndFlush(any(GateEvent.class))).thenAnswer(invocation -> {
            GateEvent event = invocation.getArgument(0);
            event.setId(UUID.randomUUID());
            return event;
        });
        when(gatePolicyEvaluator.evaluate(any(StudentProfile.class), any(Instant.class), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT,
                        true, false, false, false, List.of(),
                        "Policy allows independent departure."));

        var response = service.confirmDeparture(new StudentDismissalConfirmRequest(cardToken, null, null), actorId);

        assertThat(response.recorded()).isTrue();
        assertThat(response.decision().code())
                .isEqualTo(StudentDismissalPolicyEvaluator.Code.ALLOWED_TO_LEAVE);
        org.mockito.ArgumentCaptor<GateEvent> saved = org.mockito.ArgumentCaptor.forClass(GateEvent.class);
        verify(gateEventRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getDismissalAuthorization()).isSameAs(authorization);
        assertThat(saved.getValue().getDismissalDecisionCode()).isEqualTo("ALLOWED_TO_LEAVE");
        assertThat(saved.getValue().getDismissalDecisionSnapshot()).doesNotContainValue(cardToken);
    }

    @Test
    void manualDepartureRequiresReasonAndRecordsAuditedManualEvent() {
        Branch branch = Branch.builder().id(branchId).name("North Campus").timezone("UTC").build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .firstName("Ada")
                .lastName("Learner")
                .branch(branch)
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .isArchived(false)
                .build();
        User actor = new User();
        actor.setId(actorId);
        GateConfiguration configuration = GateConfiguration.builder()
                .id(UUID.randomUUID())
                .branch(branch)
                .active(true)
                .build();
        when(gateConfigurationRepository.findForUpdateByBranchIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(configuration));
        when(studentProfileRepository.findForGateMovement(studentId, branchId, organizationId))
                .thenReturn(Optional.of(student));
        when(authorizationRepository.lockByScope(organizationId, branchId, studentId))
                .thenReturn(Optional.empty());
        when(gateEventRepository.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDescRecordedAtDesc(
                organizationId, branchId, studentId))
                .thenReturn(Optional.of(GateEvent.builder()
                        .eventType(GateEventType.ARRIVAL)
                        .eventTime(Instant.now().minusSeconds(60))
                        .build()));
        when(gatePolicyEvaluator.evaluate(any(StudentProfile.class), any(Instant.class), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.ALLOW_INDEPENDENT,
                        true, false, false, false, List.of(),
                        "No school restriction or active pickup requirement applies."));
        when(userRepository.findById(actorId)).thenReturn(Optional.of(actor));
        when(gateEventRepository.saveAndFlush(any(GateEvent.class))).thenAnswer(invocation -> {
            GateEvent event = invocation.getArgument(0);
            event.setId(UUID.randomUUID());
            return event;
        });

        var response = service.confirmManualDeparture(
                new ManualStudentDepartureRequest(studentId, null, "Student has not received an ID card."), actorId);

        assertThat(response.recorded()).isTrue();
        org.mockito.ArgumentCaptor<GateEvent> saved = org.mockito.ArgumentCaptor.forClass(GateEvent.class);
        verify(gateEventRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getMethod()).isEqualTo(GateEventMethod.MANUAL);
        assertThat(saved.getValue().getNotes()).isEqualTo("Student has not received an ID card.");
        verify(auditService).record(actor, branchId, "GATE_INDEPENDENT_DISMISSAL", "GATE_EVENT",
                saved.getValue().getId(),
                "outcome=SUCCESS; decision=ALLOWED_TO_LEAVE; method=MANUAL; reason=Student has not received an ID card.");
    }

    @Test
    void manualDepartureRejectsPickupRequiredPolicyWithoutRecordingEvent() {
        Branch branch = Branch.builder().id(branchId).timezone("UTC").build();
        StudentProfile student = StudentProfile.builder()
                .id(studentId)
                .branch(branch)
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .isArchived(false)
                .build();
        when(gateConfigurationRepository.findForUpdateByBranchIdAndOrganizationId(branchId, organizationId))
                .thenReturn(Optional.of(GateConfiguration.builder().active(true).build()));
        when(studentProfileRepository.findForGateMovement(studentId, branchId, organizationId))
                .thenReturn(Optional.of(student));
        when(authorizationRepository.lockByScope(organizationId, branchId, studentId))
                .thenReturn(Optional.empty());
        when(gateEventRepository.findFirstByOrganizationIdAndBranchIdAndStudentProfileIdOrderByEventTimeDescRecordedAtDesc(
                organizationId, branchId, studentId))
                .thenReturn(Optional.of(GateEvent.builder()
                        .eventType(GateEventType.ARRIVAL)
                        .eventTime(Instant.now().minusSeconds(60))
                        .build()));
        when(gatePolicyEvaluator.evaluate(any(StudentProfile.class), any(Instant.class), any()))
                .thenReturn(new GatePolicyEvaluator.Evaluation(
                        GatePolicyEvaluationOutcome.REQUIRE_PICKUP,
                        false, true, false, false, List.of(),
                        "An active pickup requirement applies."));

        assertThatThrownBy(() -> service.confirmManualDeparture(
                new ManualStudentDepartureRequest(studentId, null, "No ID available."), actorId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("active pickup requirement");
        verify(gateEventRepository, never()).saveAndFlush(any(GateEvent.class));
    }

    @Test
    void manualDepartureRejectsBlankReasonBeforeLookingUpStudent() {
        assertThatThrownBy(() -> service.confirmManualDeparture(
                new ManualStudentDepartureRequest(studentId, null, "  "), actorId))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("departure reason");
        verify(studentProfileRepository, never()).findForGateMovement(any(), any(), any());
        verify(gateEventRepository, never()).saveAndFlush(any(GateEvent.class));
    }
}
