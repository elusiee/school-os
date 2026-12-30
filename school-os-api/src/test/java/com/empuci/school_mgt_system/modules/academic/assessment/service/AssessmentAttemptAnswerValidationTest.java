package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptAnswerRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptNavigationRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AssessmentAttemptAnswerValidationTest {

    private static final UUID ORGANIZATION_ID = UUID.randomUUID();
    private static final UUID BRANCH_ID = UUID.randomUUID();
    private static final UUID SESSION_ID = UUID.randomUUID();
    private static final UUID CANDIDATE_ID = UUID.randomUUID();
    private static final UUID PAPER_ID = UUID.randomUUID();
    private static final UUID ATTEMPT_ID = UUID.randomUUID();
    private static final UUID LEASE_ID = UUID.randomUUID();
    private static final UUID QUESTION_ID = UUID.randomUUID();
    private static final UUID RESULT_ID = UUID.randomUUID();
    private static final String CANDIDATE_TOKEN = "candidate-token";
    private static final String DEVICE_TOKEN = "device-token";

    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentAttemptAnswerRepository answerRepository;
    @Mock private AssessmentAttemptEventRepository eventRepository;
    @Mock private AssessmentIncidentRepository incidentRepository;
    @Mock private AssessmentAttemptResultRepository resultRepository;
    @Mock private AssessmentAttemptResultMarkRepository markRepository;
    @Mock private AssessmentCandidatePaperRepository candidatePaperRepository;
    @Mock private AssessmentCandidateRepository candidateRepository;
    @Mock private AssessmentDeviceLeaseRepository deviceLeaseRepository;
    @Mock private AssessmentDeviceService deviceService;
    @Mock private AssessmentObjectiveMarkingService objectiveMarker;
    @Mock private AssessmentAccessService assessmentAccess;
    @Mock private ScheduleAccessService access;
    @Mock private AuditService audit;

    private AssessmentAttemptService service;
    private AssessmentAttemptAnswerValidationTest.Scenario scenario;

    @BeforeEach
    void setUp() {
        service = new AssessmentAttemptService(
                attemptRepository, answerRepository, eventRepository, incidentRepository,
                resultRepository, markRepository, null, null, candidatePaperRepository, candidateRepository,
                deviceLeaseRepository, deviceService, objectiveMarker, assessmentAccess,
                access, audit, new ObjectMapper());
        scenario = scenario("SINGLE_CHOICE",
                "[{\"id\":\"option-a\"},{\"id\":\"option-b\"}]", "{}");
        TenantContext.setOrganizationId(ORGANIZATION_ID);
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    @ParameterizedTest
    @MethodSource("validAnswerCases")
    void persistsValidatedAnswersForEverySupportedQuestionType(
            String questionType, String optionsJson, String promptJson, Map<String, Object> answer) {
        scenario = scenario(questionType, optionsJson, promptJson);

        var saved = service.saveAnswer(ATTEMPT_ID,
                request(answer, 0), CANDIDATE_TOKEN, DEVICE_TOKEN);

        assertThat(saved.answer()).isEqualTo(answer);
        assertThat(saved.syncVersion()).isEqualTo(1);
        verify(answerRepository).save(any(AssessmentAttemptAnswer.class));
    }

    @Test
    void rejectsTamperedOptionIdsAndUnexpectedAnswerFields() {
        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("optionId", "not-in-paper"), 0), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not part of this question");
        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("optionId", "option-a", "answerKey", "forged"), 0),
                CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unsupported fields");
        verify(answerRepository, never()).save(any());
    }

    @Test
    void readsMarkingWorkspaceWithoutLockingAttemptInReadOnlyTransaction() {
        AssessmentAttempt attempt = scenario.attempt();
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        attempt.setSubmittedAt(OffsetDateTime.now());
        StudentProfile student = new StudentProfile();
        student.setFirstName("Ada");
        student.setOtherNames("");
        student.setLastName("Learner");
        student.setAdmissionNumber("ADM-1");
        attempt.getCandidate().setStudentProfile(student);

        AssessmentAttemptResult result = new AssessmentAttemptResult();
        result.setId(RESULT_ID);
        result.setStatus(AssessmentAttemptResultStatus.DRAFT);
        result.setTotalAwarded(new BigDecimal("0.00"));
        result.setTotalMaximum(new BigDecimal("2.00"));
        AssessmentCandidatePaper paper = scenario.paper();
        paper.setAnswerKeyJson("{\"questions\":[]}");
        when(attemptRepository.findByIdAndOrganizationIdAndBranchId(
                ATTEMPT_ID, ORGANIZATION_ID, BRANCH_ID)).thenReturn(Optional.of(attempt));
        when(resultRepository.findByAttemptId(ATTEMPT_ID)).thenReturn(Optional.of(result));
        when(candidatePaperRepository.findById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(markRepository.findByResultIdOrderByQuestionNumberAsc(RESULT_ID)).thenReturn(List.of());
        when(answerRepository.findByAttemptIdOrderByQuestionNumberAsc(ATTEMPT_ID)).thenReturn(List.of());
        when(access.organizationId()).thenReturn(ORGANIZATION_ID);
        when(access.branchId()).thenReturn(BRANCH_ID);

        var workspace = service.markingWorkspace(ATTEMPT_ID);

        assertThat(workspace.attemptId()).isEqualTo(ATTEMPT_ID);
        assertThat(workspace.candidateName()).isEqualTo("Ada Learner");
        verify(attemptRepository).findByIdAndOrganizationIdAndBranchId(
                ATTEMPT_ID, ORGANIZATION_ID, BRANCH_ID);
        verify(attemptRepository, never()).findForUpdate(
                ATTEMPT_ID, ORGANIZATION_ID, BRANCH_ID);
    }

    @Test
    void enforcesTextAndSerializedAnswerSizeLimits() {
        scenario = scenario("SHORT_ANSWER", "[]", "{}");
        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("text", "x".repeat(1_001)), 0), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("permitted length");
        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("text", "x".repeat(70_000)), 0), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("64 KiB");
        verify(answerRepository, never()).save(any());
    }

    @Test
    void enforcesEssayBlankAndNumericalInputConstraints() {
        scenario = scenario("ESSAY", "[]", "{}");
        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("text", "x".repeat(20_001)), 0), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("permitted length");

        scenario = scenario("FILL_IN_THE_BLANK", "[]",
                "{\"blocks\":[{\"text\":\"{{9ac10e37-62b8-4eab-9c44-327a9817761a}}\"}]}");
        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("blanks", Map.of(
                        "9ac10e37-62b8-4eab-9c44-327a9817761a", "x".repeat(1_001))), 0),
                CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("answer is invalid");

        scenario = scenario("NUMERICAL", "[]", "{}");
        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("value", "3.14"), 0), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("finite number");
        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("unit", "u".repeat(81)), 0), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("80 characters");
        verify(answerRepository, never()).save(any());
    }

    @Test
    void acceptsAnIdenticalRetryAfterTheServerSavedButTheResponseWasLost() {
        scenario = scenario("SINGLE_CHOICE",
                "[{\"id\":\"option-a\"},{\"id\":\"option-b\"}]", "{}");
        AssessmentAttemptAnswer existing = new AssessmentAttemptAnswer();
        existing.setAttemptId(ATTEMPT_ID);
        existing.setQuestionNumber(1);
        existing.setQuestionVersionId(QUESTION_ID);
        existing.setAnswerJson("{\"optionId\":\"option-a\"}");
        existing.setSyncVersion(2);
        when(answerRepository.findForUpdate(ATTEMPT_ID, 1)).thenReturn(Optional.of(existing));

        var retried = service.saveAnswer(ATTEMPT_ID,
                request(Map.of("optionId", "option-a"), 1), CANDIDATE_TOKEN, DEVICE_TOKEN);

        assertThat(retried.syncVersion()).isEqualTo(2);
        assertThat(retried.answer()).containsEntry("optionId", "option-a");
        verify(answerRepository, never()).save(any());
    }

    @Test
    void allowsLegitimateNextUpdateAtTheServerVersionAndRejectsFutureVersions() {
        AssessmentAttemptAnswer existing = new AssessmentAttemptAnswer();
        existing.setAttemptId(ATTEMPT_ID);
        existing.setQuestionNumber(1);
        existing.setQuestionVersionId(QUESTION_ID);
        existing.setAnswerJson("{\"optionId\":\"option-a\"}");
        existing.setSyncVersion(3);
        when(answerRepository.findForUpdate(ATTEMPT_ID, 1)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("optionId", "option-a"), 99), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("newer than the server");
        var updated = service.saveAnswer(ATTEMPT_ID,
                request(Map.of("optionId", "option-b"), 3), CANDIDATE_TOKEN, DEVICE_TOKEN);
        assertThat(updated.answer()).containsEntry("optionId", "option-b");
        assertThat(updated.syncVersion()).isEqualTo(4);
        verify(answerRepository).save(existing);
    }

    @Test
    void refusesStaleOrConflictingAnswerVersionsWithoutOverwritingServerState() {
        scenario = scenario("SINGLE_CHOICE",
                "[{\"id\":\"option-a\"},{\"id\":\"option-b\"}]", "{}");
        AssessmentAttemptAnswer existing = new AssessmentAttemptAnswer();
        existing.setAttemptId(ATTEMPT_ID);
        existing.setQuestionNumber(1);
        existing.setQuestionVersionId(QUESTION_ID);
        existing.setAnswerJson("{\"optionId\":\"option-b\"}");
        existing.setSyncVersion(3);
        when(answerRepository.findForUpdate(ATTEMPT_ID, 1)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("optionId", "option-a"), 2), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("newer answer version");
        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("optionId", "option-a"), 0), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("newer answer version");
        verify(answerRepository, never()).save(any());
    }

    @Test
    void concurrentConflictingUpdatesSerializeAndTheSecondRequestCannotOverwrite() {
        scenario = scenario("SINGLE_CHOICE",
                "[{\"id\":\"option-a\"},{\"id\":\"option-b\"}]", "{}");
        AssessmentAttemptAnswer existing = new AssessmentAttemptAnswer();
        existing.setAttemptId(ATTEMPT_ID);
        existing.setQuestionNumber(1);
        existing.setQuestionVersionId(QUESTION_ID);
        existing.setAnswerJson("{\"optionId\":\"option-a\"}");
        existing.setSyncVersion(3);
        when(answerRepository.findForUpdate(ATTEMPT_ID, 1))
                .thenReturn(Optional.of(existing));
        when(answerRepository.save(existing)).thenAnswer(invocation -> invocation.getArgument(0));

        var first = service.saveAnswer(ATTEMPT_ID,
                request(Map.of("optionId", "option-b"), 3), CANDIDATE_TOKEN, DEVICE_TOKEN);
        assertThat(first.syncVersion()).isEqualTo(4);

        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("optionId", "option-a"), 3), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("newer answer version");
        assertThat(existing.getAnswerJson()).isEqualTo("{\"optionId\":\"option-b\"}");
        verify(answerRepository, times(1)).save(existing);
    }

    @Test
    void rejectsWritesOutsideTheActiveDeviceLease() {
        when(deviceService.requireCandidateAccess(CANDIDATE_TOKEN, DEVICE_TOKEN, SESSION_ID))
                .thenReturn(scenario.lease());
        when(scenario.lease().getId()).thenReturn(UUID.randomUUID());

        assertThatThrownBy(() -> service.saveAnswer(ATTEMPT_ID,
                request(Map.of("optionId", "option-a"), 0), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        verify(answerRepository, never()).save(any());
    }

    @Test
    void calculatesRequiredResultTotalsBeforePersistingTheResult() {
        AssessmentCandidatePaper paper = candidatePaperRepository.findById(PAPER_ID).orElseThrow();
        String correctOptionId = UUID.randomUUID().toString();
        paper.setAnswerKeyJson("""
                {"questions":[
                  {"number":1,"questionVersionId":"%s","answerKey":{"correctOptionId":"%s"},"markingRules":{}},
                  {"number":2,"questionVersionId":"%s","answerKey":{"correctOptionId":"%s"},"markingRules":{}}
                ]}
                """.formatted(QUESTION_ID, correctOptionId, QUESTION_ID, correctOptionId));
        when(answerRepository.findByAttemptIdOrderByQuestionNumberAsc(ATTEMPT_ID)).thenReturn(List.of());
        when(objectiveMarker.scoreSingleChoice(any(BigDecimal.class), any(UUID.class), isNull()))
                .thenReturn(new AssessmentMarkingOutcome(
                        AssessmentMarkingStatus.AUTO_MARKED, BigDecimal.ONE, BigDecimal.ONE));
        when(attemptRepository.save(any(AssessmentAttempt.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(resultRepository.save(any(AssessmentAttemptResult.class))).thenAnswer(invocation -> {
            AssessmentAttemptResult result = invocation.getArgument(0);
            assertThat(result.getTotalAwarded()).isEqualByComparingTo("2.00");
            assertThat(result.getTotalMaximum()).isEqualByComparingTo("2.00");
            result.setId(RESULT_ID);
            return result;
        });

        var response = service.submit(ATTEMPT_ID, CANDIDATE_TOKEN, DEVICE_TOKEN);

        verify(resultRepository).save(any(AssessmentAttemptResult.class));
        assertThat(response.awardedMarks()).isEqualByComparingTo("2.00");
        assertThat(response.maximumMarks()).isEqualByComparingTo("2.00");

        ArgumentCaptor<AssessmentAttemptResultMark> markCaptor =
                ArgumentCaptor.forClass(AssessmentAttemptResultMark.class);
        verify(markRepository, times(2)).save(markCaptor.capture());
        assertThat(markCaptor.getAllValues()).allSatisfy(mark -> assertThat(mark.getResultId()).isEqualTo(RESULT_ID));
    }

    @Test
    void sequentialNavigationIsEnforcedByTheServer() {
        scenario = scenario("SINGLE_CHOICE",
                "[{\"id\":\"option-a\"}]", "{}", "SEQUENTIAL");

        var moved = service.navigate(ATTEMPT_ID,
                new AssessmentAttemptNavigationRequest(2), CANDIDATE_TOKEN, DEVICE_TOKEN);

        assertThat(moved.currentQuestionNumber()).isEqualTo(2);
        assertThat(scenario.attempt().getCurrentQuestionNumber()).isEqualTo(2);
        assertThatThrownBy(() -> service.navigate(ATTEMPT_ID,
                new AssessmentAttemptNavigationRequest(1), CANDIDATE_TOKEN, DEVICE_TOKEN))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("sequential question");
    }

    private static Stream<org.junit.jupiter.params.provider.Arguments> validAnswerCases() {
        String blankId = "9ac10e37-62b8-4eab-9c44-327a9817761a";
        return Stream.of(
                org.junit.jupiter.params.provider.Arguments.of(
                        "SINGLE_CHOICE", "[{\"id\":\"option-a\"}]", "{}",
                        Map.of("optionId", "option-a")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MULTIPLE_CHOICE", "[{\"id\":\"option-a\"},{\"id\":\"option-b\"}]", "{}",
                        Map.of("optionIds", List.of("option-a", "option-b"))),
                org.junit.jupiter.params.provider.Arguments.of(
                        "TRUE_FALSE", "[]", "{}", Map.of("value", false)),
                org.junit.jupiter.params.provider.Arguments.of(
                        "SHORT_ANSWER", "[]", "{}", Map.of("text", "A short response")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "ESSAY", "[]", "{}", Map.of("text", "Equation: x^2 + y^2 = z^2")),
                org.junit.jupiter.params.provider.Arguments.of(
                        "FILL_IN_THE_BLANK", "[]",
                        "{\"blocks\":[{\"type\":\"paragraph\",\"text\":\"Value {{"
                                + blankId + "}}\"}]}",
                        Map.of("blanks", Map.of(blankId, "42"))),
                org.junit.jupiter.params.provider.Arguments.of(
                        "MATCHING",
                        "{\"leftItems\":[{\"id\":\"left\"}],\"rightItems\":[{\"id\":\"right\"}]}",
                        "{}", Map.of("pairs", List.of(Map.of("leftId", "left", "rightId", "right")))),
                org.junit.jupiter.params.provider.Arguments.of(
                        "ORDERING", "{\"items\":[{\"id\":\"item-a\"},{\"id\":\"item-b\"}]}",
                        "{}", Map.of("order", List.of("item-b", "item-a"))),
                org.junit.jupiter.params.provider.Arguments.of(
                        "NUMERICAL", "[]", "{}", Map.of("value", 3.14, "unit", "cm"))
        );
    }

    private AssessmentAttemptAnswerRequest request(Map<String, Object> answer, long syncVersion) {
        return new AssessmentAttemptAnswerRequest(1, QUESTION_ID, answer, syncVersion, OffsetDateTime.now());
    }

    private Scenario scenario(String type, String options, String prompt) {
        return scenario(type, options, prompt, "FREE");
    }

    private Scenario scenario(String type, String options, String prompt, String navigationMode) {
        AssessmentSession session = new AssessmentSession();
        session.setId(SESSION_ID);
        AssessmentCandidate candidate = new AssessmentCandidate();
        candidate.setId(CANDIDATE_ID);
        candidate.setSession(session);
        AssessmentDeviceLease lease = mock(AssessmentDeviceLease.class);
        AssessmentComputer computer = mock(AssessmentComputer.class);
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setId(ATTEMPT_ID);
        attempt.setOrganizationId(ORGANIZATION_ID);
        attempt.setBranchId(BRANCH_ID);
        attempt.setSession(session);
        attempt.setCandidate(candidate);
        attempt.setCandidatePaperId(PAPER_ID);
        attempt.setDeviceLeaseId(LEASE_ID);
        attempt.setStatus(AssessmentAttemptStatus.IN_PROGRESS);
        attempt.setStartedAt(OffsetDateTime.now().minusMinutes(1));
        attempt.setDeadlineAt(OffsetDateTime.now().plusHours(1));
        attempt.setCurrentQuestionNumber(1);
        AssessmentCandidatePaper paper = new AssessmentCandidatePaper();
        paper.setId(PAPER_ID);
        paper.setPaperJson("""
                {"durationMinutes":60,"maxAttempts":1,"navigationMode":"%s","sections":[{"questions":[
                {"number":1,"questionVersionId":"%s","questionType":"%s","options":%s,"prompt":%s}
                ,{"number":2,"questionVersionId":"%s","questionType":"%s","options":%s,"prompt":%s}
                ]}]}
                """.formatted(navigationMode, QUESTION_ID, type, options, prompt,
                QUESTION_ID, type, options, prompt));
        when(attemptRepository.findForUpdate(ATTEMPT_ID, ORGANIZATION_ID, BRANCH_ID))
                .thenReturn(Optional.of(attempt));
        when(attemptRepository.findById(ATTEMPT_ID)).thenReturn(Optional.of(attempt));
        when(deviceService.requireCandidateAccess(CANDIDATE_TOKEN, DEVICE_TOKEN, SESSION_ID))
                .thenReturn(lease);
        when(lease.getId()).thenReturn(LEASE_ID);
        when(lease.getOrganizationId()).thenReturn(ORGANIZATION_ID);
        when(lease.getBranchId()).thenReturn(BRANCH_ID);
        when(lease.getSession()).thenReturn(session);
        when(lease.getCandidate()).thenReturn(candidate);
        when(lease.getComputer()).thenReturn(computer);
        when(computer.getId()).thenReturn(UUID.randomUUID());
        when(candidatePaperRepository.findById(PAPER_ID)).thenReturn(Optional.of(paper));
        when(deviceLeaseRepository.findById(LEASE_ID)).thenReturn(Optional.of(lease));
        when(attemptRepository.countBySessionIdAndCandidateId(SESSION_ID, CANDIDATE_ID)).thenReturn(1L);
        when(attemptRepository.countBySessionIdAndCandidateIdAndIsPracticeFalse(
                SESSION_ID, CANDIDATE_ID)).thenReturn(1L);
        when(answerRepository.findForUpdate(ATTEMPT_ID, 1)).thenReturn(Optional.empty());
        when(answerRepository.save(any(AssessmentAttemptAnswer.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        return new Scenario(attempt, lease, paper);
    }

    private record Scenario(
            AssessmentAttempt attempt, AssessmentDeviceLease lease, AssessmentCandidatePaper paper) {
    }
}
