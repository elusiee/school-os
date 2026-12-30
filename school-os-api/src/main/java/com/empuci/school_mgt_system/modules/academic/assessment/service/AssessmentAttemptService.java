package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptAnswerRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptEventRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttemptNavigationRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptAnswerResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptEventResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptResultResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptResumeResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentMarkingWorkspaceResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.security.TenantContext;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import java.math.RoundingMode;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AssessmentAttemptService {

    private static final int MAX_ANSWER_BYTES = 64 * 1024;
    private static final Set<String> CANDIDATE_EVENT_TYPES = Set.of(
            "TAB_HIDDEN", "TAB_VISIBLE", "WINDOW_BLURRED", "WINDOW_FOCUSED",
            "CONNECTIVITY_LOST", "CONNECTIVITY_RESTORED",
            "SYNC_FAILURE_THRESHOLD", "ATTEMPT_RECOVERY_FAILED", "ATTEMPT_RESUMED");
    private static final Pattern BLANK_ID = Pattern.compile("\\{\\{([0-9a-fA-F-]{36})}}");

    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentAttemptAnswerRepository answerRepository;
    private final AssessmentAttemptEventRepository eventRepository;
    private final AssessmentIncidentRepository incidentRepository;
    private final AssessmentAttemptResultRepository resultRepository;
    private final AssessmentAttemptResultMarkRepository markRepository;
    private final AssessmentAttemptResultMarkHistoryRepository markHistoryRepository;
    private final AssessmentAttemptResultCorrectionRepository correctionRepository;
    private final AssessmentCandidatePaperRepository candidatePaperRepository;
    private final AssessmentCandidateRepository candidateRepository;
    private final AssessmentDeviceLeaseRepository deviceLeaseRepository;
    private final AssessmentDeviceService deviceService;
    private final AssessmentObjectiveMarkingService objectiveMarker;
    private final AssessmentAccessService assessmentAccess;
    private final ScheduleAccessService access;
    private final AuditService audit;
    private final ObjectMapper objectMapper;

    @Transactional
    public AssessmentAttemptResponse start(
            UUID sessionId, String candidateToken, String deviceToken) {
        return startAttempt(sessionId, candidateToken, deviceToken, false);
    }

    @Transactional
    public AssessmentAttemptResponse startPractice(
            UUID sessionId, String candidateToken, String deviceToken) {
        return startAttempt(sessionId, candidateToken, deviceToken, true);
    }

    private AssessmentAttemptResponse startAttempt(
            UUID sessionId, String candidateToken, String deviceToken, boolean practice) {
        AssessmentDeviceLease lease = deviceService.requireCandidateAccessForAttempt(
                candidateToken, deviceToken, sessionId);
        if (lease.getPracticeMode() == null) {
            throw new ConflictException(
                    "The redeemed assignment has no saved practice/official mode. Ask an assessment administrator to use secure recovery.");
        }
        if (lease.getPracticeMode() != practice) {
            throw new ConflictException("The selected start mode does not match this assignment.");
        }
        requireEligiblePublishedScheduledSession(lease);
        UUID candidateId = lease.getCandidate().getId();
        AssessmentCandidate candidate = candidateRepository.findForAttemptPolicy(
                        sessionId, candidateId, lease.getOrganizationId(), lease.getBranchId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Candidate is not allocated to this sitting."));
        AssessmentAttempt active = attemptRepository.findActiveForUpdate(
                sessionId, candidateId, AssessmentAttemptStatus.IN_PROGRESS).orElse(null);
        if (active != null) {
            if (lease.getStatus() != AssessmentDeviceLeaseStatus.IN_USE) {
                throw new ConflictException(
                        "The device assignment and active attempt are inconsistent. Ask an assessment administrator to use secure recovery.");
            }
            requireSameLease(active, lease);
            if (practice != Boolean.TRUE.equals(active.getIsPractice())) {
                throw new ConflictException(
                        "The active attempt mode does not match this assignment. Ask an assessment administrator to use secure recovery.");
            }
            return response(active);
        }
        if (lease.getStatus() != AssessmentDeviceLeaseStatus.CREDENTIAL_REDEEMED) {
            throw new ConflictException(
                    "The device assignment is not awaiting an attempt start. Ask an assessment administrator to use secure recovery.");
        }
        boolean attemptAlreadyExistsForLease = attemptRepository
                .findBySessionIdAndCandidateIdOrderByAttemptNumberDesc(sessionId, candidateId).stream()
                .anyMatch(value -> lease.getId().equals(value.getDeviceLeaseId()));
        if (attemptAlreadyExistsForLease) {
            throw new ConflictException(
                    "This redeemed assignment already has an attempt. Ask an assessment administrator to use secure recovery.");
        }
        AssessmentCandidatePaper paper = candidatePaperRepository
                .findByCandidateIdAndSnapshotVersionId(
                        candidateId, candidate.getSession().getVersion().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidate paper is not published."));
        long count = practice
                ? 0
                : attemptRepository.countBySessionIdAndCandidateIdAndIsPracticeFalse(sessionId, candidateId);
        int maxAttempts = practice ? 1 : maxAttempts(paper);
        if (!practice && count >= maxAttempts) {
            throw new ConflictException("The configured attempt limit has been reached.");
        }
        OffsetDateTime now = OffsetDateTime.now();
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setOrganizationId(lease.getOrganizationId());
        attempt.setBranchId(lease.getBranchId());
        attempt.setSession(candidate.getSession());
        attempt.setCandidate(candidate);
        attempt.setCandidatePaperId(paper.getId());
        attempt.setDeviceLeaseId(lease.getId());
        attempt.setAttemptNumber(Math.toIntExact(count + 1));
        attempt.setStatus(AssessmentAttemptStatus.IN_PROGRESS);
        attempt.setIsPractice(practice);
        attempt.setStartedAt(now);
        attempt.setDeadlineAt(resolveDeadline(paper, now));
        attempt = attemptRepository.save(attempt);
        recordEvent(attempt, "ATTEMPT_STARTED", Map.of("attemptNumber", attempt.getAttemptNumber()));
        deviceService.confirmAttemptStarted(candidateId, sessionId, lease.getComputer().getId());
        return response(attempt);
    }

    @Transactional
    public void resetAttempt(UUID attemptId, String reason) {
        String normalizedReason = reason == null ? null : reason.trim();
        if (normalizedReason == null || normalizedReason.length() < 10 || normalizedReason.length() > 500) {
            throw new IllegalArgumentException("A meaningful reset reason between 10 and 500 characters is required.");
        }
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        var actor = access.currentActor();
        AssessmentAttempt referenced = attemptRepository
                .findByIdAndOrganizationIdAndBranchId(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        AssessmentCandidate candidate = candidateRepository.findForAttemptPolicy(
                        referenced.getSession().getId(), referenced.getCandidate().getId(),
                        organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment candidate not found."));
        assessmentAccess.requireVisibleCandidate(candidate, "ASSESSMENT_ATTEMPT_RESET");

        AssessmentAttempt attempt = attemptRepository.findForUpdate(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        if (!attempt.getSession().getId().equals(candidate.getSession().getId())
                || !attempt.getCandidate().getId().equals(candidate.getId())
                || !organizationId.equals(attempt.getOrganizationId())
                || !branchId.equals(attempt.getBranchId())) {
            throw new ResourceNotFoundException("Assessment attempt not found.");
        }
        if (attempt.getStatus() != AssessmentAttemptStatus.SUBMITTED
                && attempt.getStatus() != AssessmentAttemptStatus.AUTO_SUBMITTED) {
            throw new ConflictException("Only a completed attempt can be reset for a retake.");
        }
        if (Boolean.TRUE.equals(attempt.getIsPractice())) {
            throw new ConflictException("Practice attempts cannot be reset or converted into official retakes.");
        }

        AssessmentAttemptResult result = resultRepository
                .findByAttemptIdAndOrganizationIdAndBranchId(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ConflictException("The completed attempt has no result to preserve."));
        if (result.getStatus() == AssessmentAttemptResultStatus.APPROVED
                || result.getStatus() == AssessmentAttemptResultStatus.PUBLISHED
                || result.getStatus() == AssessmentAttemptResultStatus.CORRECTED) {
            throw new ConflictException("An approved or published result cannot be reset.");
        }

        AssessmentCandidatePaper paper = candidatePaperRepository
                .findByIdAndCandidateIdAndSnapshotVersionId(
                        attempt.getCandidatePaperId(), candidate.getId(),
                        candidate.getSession().getVersion().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidate paper is not published."));
        if (attemptRepository.countBySessionIdAndCandidateIdAndIsPracticeFalse(
                candidate.getSession().getId(), candidate.getId()) >= maxAttempts(paper)) {
            throw new ConflictException("The configured attempt limit has been reached.");
        }
        requireSecurelyReleasedLease(attempt, candidate, organizationId, branchId);

        OffsetDateTime now = OffsetDateTime.now();
        attempt.setStatus(AssessmentAttemptStatus.RESET);
        attempt.setResetBy(actor.getId());
        attempt.setResetAt(now);
        attempt.setResetReason(normalizedReason);
        attemptRepository.save(attempt);
        recordEvent(attempt, "ATTEMPT_RESET", Map.of(
                "actorId", actor.getId().toString(),
                "reason", normalizedReason,
                "resetAt", now.toString()));
        audit.record(actor, branchId, "ASSESSMENT_ATTEMPT_RESET",
                "ASSESSMENT_ATTEMPT", attemptId,
                "candidateId=" + candidate.getId() + "; sessionId="
                        + candidate.getSession().getId() + "; reason=" + normalizedReason);
    }

    @Transactional
    public AssessmentAttemptResumeResponse resume(String candidateToken, String deviceToken) {
        AssessmentDeviceLease lease = deviceService.requireCandidateAccess(candidateToken, deviceToken);
        UUID sessionId = lease.getSession().getId();
        UUID candidateId = lease.getCandidate().getId();
        AssessmentAttempt attempt = attemptRepository.findActiveForUpdate(
                        sessionId, candidateId, AssessmentAttemptStatus.IN_PROGRESS)
                .orElseGet(() -> attemptRepository
                        .findFirstBySessionIdAndCandidateIdOrderByAttemptNumberDesc(sessionId, candidateId)
                        .filter(value -> value.getStatus() == AssessmentAttemptStatus.SUBMITTED
                                || value.getStatus() == AssessmentAttemptStatus.AUTO_SUBMITTED)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "No active examination attempt to resume.")));
        if (!lease.getId().equals(attempt.getDeviceLeaseId())
                || !lease.getOrganizationId().equals(attempt.getOrganizationId())
                || !lease.getBranchId().equals(attempt.getBranchId())
                || !lease.getCandidate().getId().equals(attempt.getCandidate().getId())
                || !lease.getSession().getId().equals(attempt.getSession().getId())) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "The active attempt does not belong to this device lease.");
        }
        if (attempt.getStatus() == AssessmentAttemptStatus.IN_PROGRESS
                && lease.getStatus() != AssessmentDeviceLeaseStatus.IN_USE) {
            throw new ConflictException(
                    "The device assignment and active attempt are inconsistent. Saved answers are preserved; ask an assessment administrator to use secure recovery.");
        }
        if (lease.getPracticeMode() != null
                && lease.getPracticeMode() != Boolean.TRUE.equals(attempt.getIsPractice())) {
            throw new ConflictException(
                    "The device assignment mode conflicts with the attempt. Saved answers are preserved; ask an assessment administrator to use secure recovery.");
        }
        if (attempt.getStatus() == AssessmentAttemptStatus.IN_PROGRESS) {
            requireEligiblePublishedScheduledSession(lease);
        }
        if (attempt.getStatus() == AssessmentAttemptStatus.IN_PROGRESS
                && !attempt.getDeadlineAt().isAfter(OffsetDateTime.now())) {
            completeSubmission(attempt);
        }
        List<AssessmentAttemptAnswerResponse> answers = answerRepository
                .findByAttemptIdOrderByQuestionNumberAsc(attempt.getId()).stream()
                .map(this::answerResponse)
                .toList();
        return new AssessmentAttemptResumeResponse(response(attempt), answers);
    }

    @Transactional
    public AssessmentAttemptAnswerResponse saveAnswer(
            UUID attemptId, AssessmentAttemptAnswerRequest request,
            String candidateToken, String deviceToken) {
        AssessmentAttempt attempt = authorizedAttempt(attemptId, candidateToken, deviceToken);
        if (attempt.getStatus() != AssessmentAttemptStatus.IN_PROGRESS) {
            throw new ConflictException("Answers cannot be changed after attempt submission.");
        }
        enforceDeadline(attempt);
        JsonNode paper = readJson(candidatePaperRepository.findById(attempt.getCandidatePaperId())
                .orElseThrow().getPaperJson());
        JsonNode question = findPaperQuestion(paper, request.questionNumber());
        UUID questionVersionId = UUID.fromString(question.path("questionVersionId").asText());
        if (!questionVersionId.equals(request.questionVersionId())) {
            throw new ConflictException("The answer does not belong to this question number.");
        }
        if (navigationMode(paper) == AssessmentNavigationMode.SEQUENTIAL
                && request.questionNumber() != attempt.getCurrentQuestionNumber()) {
            throw new ConflictException("Sequential navigation only permits saving the current question.");
        }
        validateAnswer(question, request.answer());
        String answerJson = writeJson(request.answer());
        AssessmentAttemptAnswer answer = answerRepository.findForUpdate(attemptId, request.questionNumber())
                .orElse(null);
        if (answer == null && request.syncVersion() != 0) {
            throw new ConflictException("The answer is newer than the server's saved version.");
        }
        if (answer != null && request.syncVersion() < answer.getSyncVersion()) {
            if (request.syncVersion() + 1 == answer.getSyncVersion()
                    && readJson(answer.getAnswerJson()).equals(readJson(answerJson))) {
                return answerResponse(answer);
            }
            throw new ConflictException("A newer answer version already exists.");
        }
        if (answer != null && request.syncVersion() > answer.getSyncVersion()) {
            throw new ConflictException("The client version is newer than the server answer version.");
        }
        if (answer != null && request.syncVersion() == answer.getSyncVersion()
                && readJson(answer.getAnswerJson()).equals(readJson(answerJson))) {
            return answerResponse(answer);
        }
        if (answer == null) {
            answer = new AssessmentAttemptAnswer();
            answer.setAttemptId(attemptId);
            answer.setQuestionNumber(request.questionNumber());
            answer.setQuestionVersionId(questionVersionId);
        }
        answer.setAnswerJson(answerJson);
        answer.setSyncVersion(request.syncVersion() + 1);
        answer.setClientUpdatedAt(request.clientUpdatedAt());
        answer = answerRepository.save(answer);
        recordEvent(attempt, "ANSWER_SYNCED",
                Map.of("questionNumber", request.questionNumber(), "syncVersion", answer.getSyncVersion()));
        return answerResponse(answer);
    }

    @Transactional
    public AssessmentAttemptResponse navigate(
            UUID attemptId, AssessmentAttemptNavigationRequest request,
            String candidateToken, String deviceToken) {
        AssessmentAttempt attempt = authorizedAttempt(attemptId, candidateToken, deviceToken);
        if (attempt.getStatus() != AssessmentAttemptStatus.IN_PROGRESS) {
            throw new ConflictException("The submitted attempt can no longer be navigated.");
        }
        enforceDeadline(attempt);
        JsonNode paper = readJson(candidatePaperRepository.findById(attempt.getCandidatePaperId())
                .orElseThrow().getPaperJson());
        int questionCount = questionCount(paper);
        int requestedQuestion = request.questionNumber();
        if (requestedQuestion < 1 || requestedQuestion > questionCount) {
            throw new ConflictException("The requested question is not in this candidate paper.");
        }
        AssessmentNavigationMode mode = navigationMode(paper);
        if (mode == AssessmentNavigationMode.SEQUENTIAL
                && requestedQuestion != attempt.getCurrentQuestionNumber()
                && requestedQuestion != attempt.getCurrentQuestionNumber() + 1) {
            throw new ConflictException("This paper requires sequential question navigation.");
        }
        if (requestedQuestion != attempt.getCurrentQuestionNumber()) {
            attempt.setCurrentQuestionNumber(requestedQuestion);
            attemptRepository.save(attempt);
            recordEvent(attempt, "QUESTION_NAVIGATED", Map.of(
                    "questionNumber", requestedQuestion, "navigationMode", mode.name()));
        }
        return response(attempt);
    }

    @Transactional
    public AssessmentAttemptResultResponse submit(
            UUID attemptId, String candidateToken, String deviceToken) {
        AssessmentAttempt attempt = authorizedAttempt(attemptId, candidateToken, deviceToken);
        if (attempt.getStatus() != AssessmentAttemptStatus.IN_PROGRESS) {
            return resultRepository.findByAttemptId(attemptId)
                    .map(this::resultResponse)
                    .orElseThrow(() -> new ConflictException("The submitted attempt has no result."));
        }
        return completeSubmission(attempt);
    }

    @Transactional
    public void autoSubmitExpired(UUID attemptId) {
        AssessmentAttempt referenced = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        AssessmentAttempt attempt = attemptRepository
                .findForUpdate(attemptId, referenced.getOrganizationId(), referenced.getBranchId())
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        if (attempt.getStatus() == AssessmentAttemptStatus.IN_PROGRESS
                && !attempt.getDeadlineAt().isAfter(OffsetDateTime.now())) {
            completeSubmission(attempt);
        }
    }

    private AssessmentAttemptResultResponse completeSubmission(AssessmentAttempt attempt) {
        OffsetDateTime now = OffsetDateTime.now();
        boolean expired = !attempt.getDeadlineAt().isAfter(now);
        attempt.setStatus(expired
                ? AssessmentAttemptStatus.AUTO_SUBMITTED
                : AssessmentAttemptStatus.SUBMITTED);
        attempt.setSubmittedAt(now);
        attempt = attemptRepository.save(attempt);

        AssessmentCandidatePaper candidatePaper = candidatePaperRepository
                .findById(attempt.getCandidatePaperId()).orElseThrow();
        JsonNode paper = readJson(candidatePaper.getPaperJson());
        JsonNode answerKey = readJson(candidatePaper.getAnswerKeyJson());
        Map<Integer, AssessmentAttemptAnswer> answers = new HashMap<>();
        answerRepository.findByAttemptIdOrderByQuestionNumberAsc(attempt.getId())
                .forEach(answer -> answers.put(answer.getQuestionNumber(), answer));

        AssessmentAttemptResult result = new AssessmentAttemptResult();
        result.setOrganizationId(attempt.getOrganizationId());
        result.setBranchId(attempt.getBranchId());
        result.setAttemptId(attempt.getId());
        result.setStatus(AssessmentAttemptResultStatus.DRAFT);
        BigDecimal awarded = BigDecimal.ZERO.setScale(2);
        BigDecimal maximum = BigDecimal.ZERO.setScale(2);
        List<AssessmentAttemptResultMark> marks = new ArrayList<>();

        for (JsonNode question : answerKey.path("questions")) {
            int number = question.path("number").asInt();
            UUID questionVersionId = UUID.fromString(question.path("questionVersionId").asText());
            JsonNode paperQuestion = findPaperQuestion(paper, number);
            JsonNode key = question.path("answerKey");
            JsonNode markingRules = question.path("markingRules");
            AssessmentAttemptAnswer answer = answers.get(number);
            BigDecimal questionMax = decimal(paperQuestion.path("maxMarks"), BigDecimal.valueOf(1));
            AssessmentMarkingOutcome outcome = markObjective(
                    paperQuestion.path("questionType").asText(),
                    key, markingRules, questionMax, answer == null ? null : readJson(answer.getAnswerJson()));
            maximum = maximum.add(questionMax);

            AssessmentAttemptResultMark mark = new AssessmentAttemptResultMark();
            mark.setQuestionNumber(number);
            mark.setQuestionVersionId(questionVersionId);
            mark.setMaximumMarks(outcome.maximumMarks());
            mark.setMarkingStatus(outcome.status() == AssessmentMarkingStatus.AUTO_MARKED
                    ? AssessmentAttemptMarkingStatus.AUTO_MARKED
                    : AssessmentAttemptMarkingStatus.MANUAL_REVIEW_REQUIRED);
            if (outcome.awardedMarks() != null) {
                mark.setAwardedMarks(outcome.awardedMarks());
                awarded = awarded.add(outcome.awardedMarks());
            }
            marks.add(mark);
        }
        if (maximum.signum() <= 0) {
            throw new ConflictException("The submitted paper has no questions with positive marks.");
        }
        result.setTotalAwarded(awarded.setScale(2));
        result.setTotalMaximum(maximum.setScale(2));
        result.setStatus(marks.stream()
                .anyMatch(mark -> mark.getMarkingStatus() == AssessmentAttemptMarkingStatus.MANUAL_REVIEW_REQUIRED)
                ? AssessmentAttemptResultStatus.PENDING_MODERATION
                : AssessmentAttemptResultStatus.DRAFT);
        result = resultRepository.save(result);
        for (AssessmentAttemptResultMark mark : marks) {
            mark.setResultId(result.getId());
            markRepository.save(mark);
        }
        recordEvent(attempt, expired ? "ATTEMPT_AUTO_SUBMITTED" : "ATTEMPT_SUBMITTED",
                Map.of("submissionType", expired ? "DEADLINE" : "CANDIDATE"));
        deviceService.confirmAttemptSubmission(
                attempt.getCandidate().getId(), attempt.getSession().getId(),
                leaseForAttempt(attempt).getComputer().getId(), attempt.getId());
        return resultResponse(result);
    }

    @Transactional
    public void recordEvent(UUID attemptId, AssessmentAttemptEventRequest request,
                            String candidateToken, String deviceToken) {
        AssessmentAttempt attempt = authorizedAttempt(attemptId, candidateToken, deviceToken);
        if (!CANDIDATE_EVENT_TYPES.contains(request.eventType())) {
            throw new IllegalArgumentException("The candidate cannot submit this event type.");
        }
        recordCandidateEvent(attempt, request.eventType());
    }

    @Transactional
    public AssessmentAttemptResultResponse approveResult(UUID attemptId) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        var actor = access.currentActor();
        AssessmentAttempt attempt = attemptRepository
                .findForUpdate(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        requireOfficialAttempt(attempt);
        AssessmentAttemptResult result = resultRepository.findByAttemptId(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Attempt result not found."));
        assessmentAccess.requireVisibleCandidate(
                attempt.getCandidate(), "ASSESSMENT_APPROVE_RESULTS");
        if (attempt.getStatus() != AssessmentAttemptStatus.SUBMITTED
                && attempt.getStatus() != AssessmentAttemptStatus.AUTO_SUBMITTED) {
            throw new ConflictException("Only submitted attempts can be approved.");
        }
        if (result.getStatus() == AssessmentAttemptResultStatus.PUBLISHED) {
            throw new ConflictException("A published result cannot be returned to approved state.");
        }
        if (result.getStatus() == AssessmentAttemptResultStatus.APPROVED) {
            return resultResponse(result);
        }
        boolean unresolved = markRepository.findByResultIdOrderByQuestionNumberAsc(result.getId()).stream()
                .anyMatch(mark -> mark.getMarkingStatus() == AssessmentAttemptMarkingStatus.MANUAL_REVIEW_REQUIRED
                        || (mark.getMarkingStatus() == AssessmentAttemptMarkingStatus.MANUAL_MARKED
                        && mark.getAwardedMarks() == null));
        if (unresolved) {
            throw new ConflictException("Manual-review questions must be marked before approval.");
        }
        OffsetDateTime now = OffsetDateTime.now();
        result.setStatus(AssessmentAttemptResultStatus.APPROVED);
        result.setApprovedBy(actor.getId());
        result.setApprovedAt(now);
        result = resultRepository.save(result);
        audit.record(actor, branchId, "ASSESSMENT_ATTEMPT_RESULT_APPROVED",
                "ASSESSMENT_ATTEMPT_RESULT", result.getId(),
                "attemptId=" + attemptId + "; awarded=" + result.getTotalAwarded());
        recordEvent(attempt, "RESULT_APPROVED", Map.of("resultId", result.getId().toString()));
        return resultResponse(result);
    }

    @Transactional
    public AssessmentAttemptResultMark markManually(
            UUID attemptId, int questionNumber, BigDecimal awardedMarks,
            String reason) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        var actor = access.currentActor();
        AssessmentAttempt attempt = attemptRepository
                .findForUpdate(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        requireOfficialAttempt(attempt);
        AssessmentAttemptResult result = resultRepository.findByAttemptId(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Attempt result not found."));
        if (attempt.getStatus() != AssessmentAttemptStatus.SUBMITTED
                && attempt.getStatus() != AssessmentAttemptStatus.AUTO_SUBMITTED) {
            throw new ConflictException("Only submitted attempts can be marked.");
        }
        assessmentAccess.requireVisibleCandidate(
                attempt.getCandidate(), "ASSESSMENT_MARK_SUBMIT");
        if (result.getStatus() == AssessmentAttemptResultStatus.APPROVED
                || result.getStatus() == AssessmentAttemptResultStatus.PUBLISHED
                || result.getStatus() == AssessmentAttemptResultStatus.CORRECTED) {
            throw new ConflictException("Published or approved marks cannot be changed silently.");
        }
        AssessmentAttemptResultMark mark = markRepository
                .findByResultIdAndQuestionNumber(result.getId(), questionNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Question mark not found."));
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw new IllegalArgumentException("A manual marking reason between 1 and 500 characters is required.");
        }
        awardedMarks = awardedMarks == null ? null : awardedMarks.setScale(2, RoundingMode.HALF_UP);
        if (awardedMarks == null
                || awardedMarks.signum() < 0
                || awardedMarks.compareTo(mark.getMaximumMarks()) > 0) {
            throw new IllegalArgumentException(
                    "Awarded marks must be between zero and the question maximum.");
        }
        OffsetDateTime reviewedAt = OffsetDateTime.now();
        if (markHistoryRepository != null) {
            AssessmentAttemptResultMarkHistory history = new AssessmentAttemptResultMarkHistory();
            history.setOrganizationId(organizationId);
            history.setBranchId(branchId);
            history.setMarkId(mark.getId());
            history.setResultId(result.getId());
            history.setAttemptId(attemptId);
            history.setQuestionNumber(questionNumber);
            history.setPreviousMarkingStatus(mark.getMarkingStatus());
            history.setPreviousAwardedMarks(mark.getAwardedMarks());
            history.setPreviousReviewerId(mark.getReviewerId());
            history.setPreviousReviewedAt(mark.getReviewedAt());
            history.setPreviousReviewReason(mark.getReviewReason());
            history.setNewMarkingStatus(AssessmentAttemptMarkingStatus.MANUAL_MARKED);
            history.setNewAwardedMarks(awardedMarks);
            history.setNewReviewerId(actor.getId());
            history.setNewReviewedAt(reviewedAt);
            history.setNewReviewReason(reason.trim());
            markHistoryRepository.save(history);
        }
        mark.setMarkingStatus(AssessmentAttemptMarkingStatus.MANUAL_MARKED);
        mark.setAwardedMarks(awardedMarks);
        mark.setReviewerId(actor.getId());
        mark.setReviewedAt(reviewedAt);
        mark.setReviewReason(reason.trim());
        mark = markRepository.save(mark);

        BigDecimal awarded = markRepository.findByResultIdOrderByQuestionNumberAsc(result.getId()).stream()
                .filter(value -> value.getAwardedMarks() != null)
                .map(AssessmentAttemptResultMark::getAwardedMarks)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        result.setTotalAwarded(awarded.setScale(2, RoundingMode.HALF_UP));
        boolean unresolved = markRepository.findByResultIdOrderByQuestionNumberAsc(result.getId()).stream()
                .anyMatch(value -> value.getMarkingStatus() == AssessmentAttemptMarkingStatus.MANUAL_REVIEW_REQUIRED);
        result.setStatus(unresolved
                ? AssessmentAttemptResultStatus.PENDING_MODERATION
                : AssessmentAttemptResultStatus.DRAFT);
        resultRepository.save(result);
        audit.record(actor, branchId, "ASSESSMENT_ATTEMPT_MARK_REVIEWED",
                "ASSESSMENT_ATTEMPT_RESULT_MARK", mark.getId(),
                "attemptId=" + attemptId + "; question=" + questionNumber
                        + "; awarded=" + awardedMarks);
        recordEvent(attempt, "MARK_REVIEWED",
                Map.of("questionNumber", questionNumber, "awardedMarks", awardedMarks.toPlainString()));
        return mark;
    }

    @Transactional(readOnly = true)
    public AssessmentMarkingWorkspaceResponse markingWorkspace(UUID attemptId) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        AssessmentAttempt attempt = attemptRepository
                .findByIdAndOrganizationIdAndBranchId(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        AssessmentAccessService.SectionScope reviewScope = assessmentAccess.scopeAny(
                "ASSESSMENT_VIEW",
                "ASSESSMENT_MARK_SUBMIT",
                "ASSESSMENT_MODERATE_RESULTS",
                "ASSESSMENT_APPROVE_RESULTS",
                "ASSESSMENT_PUBLISH_RESULTS",
                "ASSESSMENT_CORRECT_RESULTS");
        assessmentAccess.requireVisibleCandidate(attempt.getCandidate(), reviewScope);
        AssessmentAttemptResult result = resultRepository.findByAttemptId(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Attempt result not found."));
        AssessmentCandidatePaper candidatePaper = candidatePaperRepository
                .findById(attempt.getCandidatePaperId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidate paper not found."));
        JsonNode paper = readJson(candidatePaper.getPaperJson());
        JsonNode answerKey = readJson(candidatePaper.getAnswerKeyJson());
        Map<Integer, AssessmentAttemptAnswer> answers = new HashMap<>();
        answerRepository.findByAttemptIdOrderByQuestionNumberAsc(attemptId)
                .forEach(answer -> answers.put(answer.getQuestionNumber(), answer));
        Map<Integer, AssessmentAttemptResultMark> marks = new HashMap<>();
        markRepository.findByResultIdOrderByQuestionNumberAsc(result.getId())
                .forEach(mark -> marks.put(mark.getQuestionNumber(), mark));
        List<AssessmentMarkingWorkspaceResponse.QuestionMark> rows = new ArrayList<>();
        for (JsonNode question : paper.path("sections").isMissingNode()
                ? List.<JsonNode>of()
                : flattenPaperQuestions(paper)) {
            int number = question.path("number").asInt();
            AssessmentAttemptAnswer answer = answers.get(number);
            AssessmentAttemptResultMark mark = marks.get(number);
            if (mark == null) continue;
            rows.add(new AssessmentMarkingWorkspaceResponse.QuestionMark(
                    mark.getId(), number, mark.getQuestionVersionId(),
                    question.path("prompt"), question.path("options"),
                    answer == null ? objectMapper.createObjectNode() : readJson(answer.getAnswerJson()),
                    answerKey.path("questions").isArray()
                            ? findAnswerKeyQuestion(answerKey, number).path("markingRules")
                            : objectMapper.createObjectNode(),
                    mark.getMarkingStatus().name(),
                    mark.getAwardedMarks(), mark.getMaximumMarks(),
                    mark.getReviewerId(), mark.getReviewedAt(), mark.getReviewReason()));
        }
        var student = attempt.getCandidate().getStudentProfile();
        String candidateName = String.join(" ",
                        student.getFirstName() == null ? "" : student.getFirstName(),
                        student.getOtherNames() == null ? "" : student.getOtherNames(),
                        student.getLastName() == null ? "" : student.getLastName())
                .replaceAll("\\s+", " ").trim();
        return new AssessmentMarkingWorkspaceResponse(
                attemptId, attempt.getCandidate().getId(), candidateName,
                student.getAdmissionNumber(), result.getStatus(),
                attempt.getSubmittedAt(), result.getTotalAwarded(),
                result.getTotalMaximum(), List.copyOf(rows));
    }

    @Transactional
    public AssessmentAttemptResultResponse submitForModeration(UUID attemptId) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        var actor = access.currentActor();
        AssessmentAttempt attempt = attemptRepository
                .findForUpdate(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        requireOfficialAttempt(attempt);
        assessmentAccess.requireVisibleCandidate(
                attempt.getCandidate(), "ASSESSMENT_MARK_SUBMIT");
        AssessmentAttemptResult result = resultRepository.findByAttemptId(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Attempt result not found."));
        if (result.getStatus() == AssessmentAttemptResultStatus.APPROVED
                || result.getStatus() == AssessmentAttemptResultStatus.PUBLISHED
                || result.getStatus() == AssessmentAttemptResultStatus.CORRECTED) {
            throw new ConflictException("Approved or published results cannot be returned for marking.");
        }
        result.setStatus(AssessmentAttemptResultStatus.PENDING_MODERATION);
        resultRepository.save(result);
        audit.record(actor, branchId, "ASSESSMENT_ATTEMPT_MARKING_SUBMITTED",
                "ASSESSMENT_ATTEMPT_RESULT", result.getId(),
                "attemptId=" + attemptId);
        recordEvent(attempt, "MARKING_SUBMITTED",
                Map.of("resultStatus", "PENDING_MODERATION"));
        return resultResponse(result);
    }

    @Transactional
    public AssessmentAttemptResultResponse returnForCorrection(UUID attemptId, String reason) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        var actor = access.currentActor();
        if (reason == null || reason.isBlank() || reason.trim().length() > 2000) {
            throw new IllegalArgumentException("A moderation return reason between 1 and 2000 characters is required.");
        }
        AssessmentAttempt attempt = attemptRepository
                .findForUpdate(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        requireOfficialAttempt(attempt);
        assessmentAccess.requireVisibleCandidate(
                attempt.getCandidate(), "ASSESSMENT_MODERATE_RESULTS");
        AssessmentAttemptResult result = resultRepository.findByAttemptId(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Attempt result not found."));
        if (result.getStatus() == AssessmentAttemptResultStatus.APPROVED
                || result.getStatus() == AssessmentAttemptResultStatus.PUBLISHED
                || result.getStatus() == AssessmentAttemptResultStatus.CORRECTED) {
            throw new ConflictException("Approved or published results cannot be returned for marking.");
        }
        result.setStatus(AssessmentAttemptResultStatus.DRAFT);
        resultRepository.save(result);
        audit.record(actor, branchId, "ASSESSMENT_ATTEMPT_MARKING_RETURNED",
                "ASSESSMENT_ATTEMPT_RESULT", result.getId(),
                "attemptId=" + attemptId + "; reason=" + reason.trim());
        recordEvent(attempt, "MARKING_RETURNED",
                Map.of("reason", reason.trim()));
        return resultResponse(result);
    }

    @Transactional
    public AssessmentAttemptResultResponse correctResult(UUID attemptId, String reason,
                                                        BigDecimal correctedTotalAwarded) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        var actor = access.currentActor();
        if (reason == null || reason.isBlank() || reason.trim().length() > 2000) {
            throw new IllegalArgumentException("A correction reason between 1 and 2000 characters is required.");
        }
        AssessmentAttempt attempt = attemptRepository
                .findForUpdate(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        requireOfficialAttempt(attempt);
        assessmentAccess.requireVisibleCandidate(
                attempt.getCandidate(), "ASSESSMENT_CORRECT_RESULTS");
        AssessmentAttemptResult result = resultRepository.findByAttemptId(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Attempt result not found."));
        if (result.getStatus() != AssessmentAttemptResultStatus.APPROVED
                && result.getStatus() != AssessmentAttemptResultStatus.PUBLISHED
                && result.getStatus() != AssessmentAttemptResultStatus.CORRECTED) {
            throw new ConflictException("Only approved, published or already corrected results can be corrected.");
        }
        BigDecimal corrected = correctedTotalAwarded == null
                ? result.getTotalAwarded() : correctedTotalAwarded.setScale(2, RoundingMode.HALF_UP);
        if (corrected.signum() < 0
                || corrected.compareTo(result.getTotalMaximum()) > 0) {
            throw new IllegalArgumentException("Corrected total must be between zero and total maximum.");
        }
        AssessmentAttemptResultStatus previousStatus = result.getStatus();
        BigDecimal previousTotal = result.getTotalAwarded();
        if (correctionRepository != null) {
            AssessmentAttemptResultCorrection correction = new AssessmentAttemptResultCorrection();
            correction.setOrganizationId(organizationId);
            correction.setBranchId(branchId);
            correction.setResultId(result.getId());
            correction.setAttemptId(attemptId);
            correction.setPreviousStatus(previousStatus);
            correction.setCorrectedStatus(AssessmentAttemptResultStatus.CORRECTED);
            correction.setPreviousTotalAwarded(previousTotal);
            correction.setCorrectedTotalAwarded(corrected);
            correction.setTotalMaximum(result.getTotalMaximum());
            correction.setReason(reason.trim());
            correction.setCorrectedBy(actor.getId());
            correctionRepository.save(correction);
        }
        result.setStatus(AssessmentAttemptResultStatus.CORRECTED);
        result.setTotalAwarded(corrected);
        result.setCorrectionReason(reason.trim());
        result.setCorrectedBy(actor.getId());
        result.setCorrectedAt(OffsetDateTime.now());
        resultRepository.save(result);
        audit.record(actor, branchId, "ASSESSMENT_ATTEMPT_RESULT_CORRECTED",
                "ASSESSMENT_ATTEMPT_RESULT", result.getId(),
                "attemptId=" + attemptId + "; reason=" + reason.trim()
                        + "; previous=" + previousTotal + "; corrected=" + corrected);
        recordEvent(attempt, "RESULT_CORRECTED",
                Map.of("reason", reason.trim(), "correctedTotal", corrected.toPlainString()));
        return resultResponse(result);
    }

    @Transactional
    public AssessmentAttemptResultResponse publishResult(UUID attemptId) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        var actor = access.currentActor();
        AssessmentAttempt attempt = attemptRepository
                .findForUpdate(attemptId, organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        requireOfficialAttempt(attempt);
        AssessmentAttemptResult result = resultRepository.findByAttemptId(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Attempt result not found."));
        assessmentAccess.requireVisibleCandidate(
                attempt.getCandidate(), "ASSESSMENT_PUBLISH_RESULTS");
        if (result.getStatus() == AssessmentAttemptResultStatus.PUBLISHED) {
            return resultResponse(result);
        }
        if (result.getStatus() != AssessmentAttemptResultStatus.APPROVED) {
            throw new ConflictException("Only an approved result can be published.");
        }
        if (attempt.getStatus() != AssessmentAttemptStatus.SUBMITTED
                && attempt.getStatus() != AssessmentAttemptStatus.AUTO_SUBMITTED) {
            throw new ConflictException("Only results from submitted attempts can be published.");
        }
        OffsetDateTime now = OffsetDateTime.now();
        result.setStatus(AssessmentAttemptResultStatus.PUBLISHED);
        result.setPublishedAt(now);
        result = resultRepository.save(result);
        audit.record(actor, branchId, "ASSESSMENT_ATTEMPT_RESULT_PUBLISHED",
                "ASSESSMENT_ATTEMPT_RESULT", result.getId(),
                "attemptId=" + attemptId);
        recordEvent(attempt, "RESULT_PUBLISHED", Map.of("resultId", result.getId().toString()));
        return resultResponse(result);
    }

    private void requireEligiblePublishedScheduledSession(AssessmentDeviceLease lease) {
        AssessmentSession session = lease.getSession();
        if (session == null
                || session.getStatus() != AssessmentSessionStatus.SCHEDULED
                || session.getVersion() == null
                || session.getVersion().getStatus() != AssessmentVersionStatus.PUBLISHED
                || session.getVersion().getAssessment() == null
                || !Boolean.TRUE.equals(session.getVersion().getAssessment().getIsActive())
                || !lease.getOrganizationId().equals(session.getVersion().getAssessment().getOrganization().getId())
                || !lease.getBranchId().equals(session.getVersion().getAssessment().getBranch().getId())) {
            throw new ConflictException(
                    "The assessment session is no longer published, active and scheduled.");
        }
        if (!Boolean.TRUE.equals(lease.getCandidate().getIncluded())) {
            throw new ConflictException("The candidate is no longer eligible for this session.");
        }
    }

    private void requireOfficialAttempt(AssessmentAttempt attempt) {
        if (Boolean.TRUE.equals(attempt.getIsPractice())) {
            throw new ConflictException(
                    "Practice attempts cannot enter official marking or result workflows.");
        }
    }

    private AssessmentAttempt authorizedAttempt(UUID attemptId, String candidateToken, String deviceToken) {
        AssessmentAttempt referenced = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        AssessmentDeviceLease lease = deviceService.requireCandidateAccess(
                candidateToken, deviceToken, referenced.getSession().getId());
        if (!lease.getCandidate().getId().equals(referenced.getCandidate().getId())
                || !lease.getSession().getId().equals(referenced.getSession().getId())
                || !lease.getId().equals(referenced.getDeviceLeaseId())
                || referenced.getOrganizationId() == null
                || !referenced.getOrganizationId().equals(TenantContext.getOrganizationId())
                || !lease.getOrganizationId().equals(referenced.getOrganizationId())
                || !lease.getBranchId().equals(referenced.getBranchId())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "The attempt does not belong to this candidate and device.");
        }
        return attemptRepository.findForUpdate(
                        attemptId, referenced.getOrganizationId(), referenced.getBranchId())
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
    }

    private AssessmentAttemptResponse response(AssessmentAttempt attempt) {
        AssessmentCandidatePaper paper = candidatePaperRepository
                .findById(attempt.getCandidatePaperId()).orElseThrow();
        JsonNode paperJson = readJson(paper.getPaperJson());
        int maxAttempts = maxAttempts(paper);
        int attemptsUsed = Math.toIntExact(attemptRepository.countBySessionIdAndCandidateIdAndIsPracticeFalse(
                attempt.getSession().getId(), attempt.getCandidate().getId()));
        OffsetDateTime now = OffsetDateTime.now();
        return new AssessmentAttemptResponse(
                attempt.getId(), attempt.getSession().getId(), attempt.getCandidate().getId(),
                attempt.getAttemptNumber(), attemptsUsed, maxAttempts,
                Math.max(0, maxAttempts - attemptsUsed), attempt.getStatus(),
                Boolean.TRUE.equals(attempt.getIsPractice()), navigationMode(paperJson),
                attempt.getCurrentQuestionNumber(), attempt.getStartedAt(),
                attempt.getDeadlineAt(), now, paper.getPaperJson());
    }

    private AssessmentAttemptAnswerResponse answerResponse(AssessmentAttemptAnswer answer) {
        Map<String, Object> answerMap = objectMapper.convertValue(
                readJson(answer.getAnswerJson()), new TypeReference<>() {});
        return new AssessmentAttemptAnswerResponse(
                answer.getAttemptId(), answer.getQuestionNumber(),
                answer.getQuestionVersionId(), answerMap,
                answer.getSyncVersion(), answer.getUpdatedAt());
    }

    private AssessmentAttemptResultResponse resultResponse(AssessmentAttemptResult result) {
        AssessmentAttempt attempt = attemptRepository.findById(result.getAttemptId()).orElseThrow();
        return new AssessmentAttemptResultResponse(
                result.getId(), result.getAttemptId(), result.getStatus(),
                result.getTotalAwarded(), result.getTotalMaximum(),
                attempt.getSubmittedAt(), result.getApprovedAt(), result.getPublishedAt());
    }

    private void enforceDeadline(AssessmentAttempt attempt) {
        if (!attempt.getDeadlineAt().isAfter(OffsetDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.GONE,
                    "The server-authoritative attempt deadline has expired.");
        }
    }

    private OffsetDateTime resolveDeadline(AssessmentCandidatePaper candidatePaper, OffsetDateTime now) {
        JsonNode paper = readJson(candidatePaper.getPaperJson());
        int duration = paper.path("durationMinutes").asInt(0);
        if (duration <= 0) {
            throw new ConflictException("The published paper has no valid duration.");
        }
        return now.plusMinutes(duration);
    }

    private void recordEvent(AssessmentAttempt attempt, String type, Map<String, Object> details) {
        AssessmentAttemptEvent event = new AssessmentAttemptEvent();
        event.setOrganizationId(attempt.getOrganizationId());
        event.setBranchId(attempt.getBranchId());
        event.setAttemptId(attempt.getId());
        event.setEventType(type);
        event.setDetailsJson(writeJson(details));
        eventRepository.save(event);
    }

    private void recordCandidateEvent(AssessmentAttempt attempt, String type) {
        OffsetDateTime now = OffsetDateTime.now();
        if (eventRepository.existsByAttemptIdAndEventTypeAndOccurredAtAfter(
                attempt.getId(), type, now.minusSeconds(15))) {
            return;
        }
        AssessmentDeviceLease lease = leaseForAttempt(attempt);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("source", "CANDIDATE_CLIENT");
        details.put("candidateId", attempt.getCandidate().getId().toString());
        details.put("sessionId", attempt.getSession().getId().toString());
        details.put("deviceLeaseId", lease.getId().toString());
        details.put("computerId", lease.getComputer().getId().toString());
        AssessmentAttemptEvent event = new AssessmentAttemptEvent();
        event.setOrganizationId(attempt.getOrganizationId());
        event.setBranchId(attempt.getBranchId());
        event.setAttemptId(attempt.getId());
        event.setEventType(type);
        event.setDetailsJson(writeJson(details));
        event = eventRepository.saveAndFlush(event);

        AssessmentIncidentType incidentType = switch (type) {
            case "CONNECTIVITY_LOST" -> AssessmentIncidentType.CONNECTIVITY;
            case "SYNC_FAILURE_THRESHOLD", "ATTEMPT_RECOVERY_FAILED" ->
                    AssessmentIncidentType.TECHNICAL_COMPUTER;
            default -> null;
        };
        if (incidentType == null || incidentRepository.existsByAttemptIdAndIncidentTypeAndStatusIn(
                attempt.getId(), incidentType,
                List.of(AssessmentIncidentStatus.OPEN, AssessmentIncidentStatus.INVESTIGATING))) {
            return;
        }
        AssessmentIncident incident = new AssessmentIncident();
        incident.setOrganizationId(attempt.getOrganizationId());
        incident.setBranchId(attempt.getBranchId());
        incident.setSessionId(attempt.getSession().getId());
        incident.setCandidateId(attempt.getCandidate().getId());
        incident.setAttemptId(attempt.getId());
        incident.setIncidentType(incidentType);
        incident.setStatus(AssessmentIncidentStatus.OPEN);
        incident.setObservedFacts(switch (type) {
            case "CONNECTIVITY_LOST" ->
                    "Candidate device reported a connectivity interruption during the attempt.";
            case "SYNC_FAILURE_THRESHOLD" ->
                    "Candidate device reported repeated answer synchronization failures; technical review is required. This is not a misconduct finding.";
            default ->
                    "Candidate device reported that attempt recovery failed; technical review is required. This is not a misconduct finding.";
        });
        incident.setReportedByDeviceId(lease.getComputer().getId());
        incident.setComputerId(lease.getComputer().getId());
        incident.setSourceAttemptEventId(event.getId());
        incident.setOccurredAt(now);
        incidentRepository.save(incident);
    }

    private AssessmentNavigationMode navigationMode(JsonNode paper) {
        try {
            return AssessmentNavigationMode.valueOf(paper.path("navigationMode").asText("FREE"));
        } catch (IllegalArgumentException exception) {
            throw new ConflictException("The published paper has an invalid navigation policy.");
        }
    }

    private int questionCount(JsonNode paper) {
        int count = 0;
        for (JsonNode section : paper.path("sections")) {
            if (section.path("questions").isArray()) {
                count += section.path("questions").size();
            }
        }
        return count;
    }

    private void validateAnswer(JsonNode question, Map<String, Object> answer) {
        JsonNode node = objectMapper.valueToTree(answer);
        if (!node.isObject()) {
            throw new IllegalArgumentException("An answer must be a JSON object.");
        }
        String encoded = writeJson(answer);
        if (encoded.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_ANSWER_BYTES) {
            throw new IllegalArgumentException("The answer exceeds the 64 KiB size limit.");
        }
        String type = question.path("questionType").asText();
        if (type.isBlank()) {
            throw new ConflictException("The published question has no answer type.");
        }
        switch (type) {
            case "SINGLE_CHOICE" -> {
                onlyKeys(node, Set.of("optionId"));
                JsonNode optionId = node.get("optionId");
                if (optionId != null && !optionId.isNull()
                        && (!optionId.isTextual() || !optionIds(question).contains(optionId.asText()))) {
                    throw new IllegalArgumentException("The selected option is not part of this question.");
                }
            }
            case "MULTIPLE_CHOICE" -> {
                onlyKeys(node, Set.of("optionIds"));
                JsonNode ids = node.get("optionIds");
                if (ids != null) {
                    if (!ids.isArray() || ids.size() > optionIds(question).size()) {
                        throw new IllegalArgumentException("The selected options are invalid.");
                    }
                    Set<String> selected = new HashSet<>();
                    for (JsonNode id : ids) {
                        if (!id.isTextual() || !optionIds(question).contains(id.asText())
                                || !selected.add(id.asText())) {
                            throw new IllegalArgumentException("The selected options are invalid.");
                        }
                    }
                }
            }
            case "TRUE_FALSE" -> {
                onlyKeys(node, Set.of("value"));
                if (node.has("value") && !node.get("value").isBoolean()) {
                    throw new IllegalArgumentException("A true/false answer must be a boolean.");
                }
            }
            case "SHORT_ANSWER", "ESSAY" -> {
                onlyKeys(node, Set.of("text"));
                JsonNode text = node.get("text");
                int limit = "ESSAY".equals(type) ? 20_000 : 1_000;
                if (text != null && (!text.isTextual() || text.asText().length() > limit)) {
                    throw new IllegalArgumentException("The text answer exceeds its permitted length.");
                }
            }
            case "FILL_IN_THE_BLANK" -> validateBlanks(question, node);
            case "MATCHING" -> validateMatching(question, node);
            case "ORDERING" -> validateOrdering(question, node);
            case "NUMERICAL" -> validateNumerical(node);
            default -> throw new ConflictException("This question type is not supported for candidate answers.");
        }
    }

    private void validateBlanks(JsonNode question, JsonNode answer) {
        onlyKeys(answer, Set.of("blanks"));
        JsonNode blanks = answer.get("blanks");
        if (blanks == null) return;
        if (!blanks.isObject()) {
            throw new IllegalArgumentException("Fill-in-the-blank answers must be keyed by blank ID.");
        }
        Set<String> allowed = new HashSet<>();
        for (JsonNode block : question.path("prompt").path("blocks")) {
            for (String part : List.of(block.path("text").asText(""), block.path("latex").asText(""))) {
                var matcher = BLANK_ID.matcher(part);
                while (matcher.find()) allowed.add(matcher.group(1));
            }
        }
        if (blanks.size() > allowed.size()) {
            throw new IllegalArgumentException("The fill-in-the-blank answer has unknown fields.");
        }
        blanks.properties().forEach(entry -> {
            JsonNode value = entry.getValue();
            if (!allowed.contains(entry.getKey()) || !value.isTextual() || value.asText().length() > 1_000) {
                throw new IllegalArgumentException("The fill-in-the-blank answer is invalid.");
            }
        });
    }

    private void validateMatching(JsonNode question, JsonNode answer) {
        onlyKeys(answer, Set.of("pairs"));
        JsonNode pairs = answer.get("pairs");
        if (pairs == null) return;
        if (!pairs.isArray()) {
            throw new IllegalArgumentException("Matching answers must be an array of pairs.");
        }
        Set<String> leftAllowed = optionGroupIds(question, "leftItems");
        Set<String> rightAllowed = optionGroupIds(question, "rightItems");
        Set<String> leftSelected = new HashSet<>();
        Set<String> rightSelected = new HashSet<>();
        for (JsonNode pair : pairs) {
            if (!pair.isObject() || pair.size() != 2 || !pair.has("leftId") || !pair.has("rightId")
                    || !pair.path("leftId").isTextual() || !pair.path("rightId").isTextual()
                    || !leftAllowed.contains(pair.path("leftId").asText())
                    || !rightAllowed.contains(pair.path("rightId").asText())
                    || !leftSelected.add(pair.path("leftId").asText())
                    || !rightSelected.add(pair.path("rightId").asText())) {
                throw new IllegalArgumentException("The matching answer contains invalid or repeated items.");
            }
        }
    }

    private void validateOrdering(JsonNode question, JsonNode answer) {
        onlyKeys(answer, Set.of("order"));
        JsonNode order = answer.get("order");
        if (order == null) return;
        if (!order.isArray()) {
            throw new IllegalArgumentException("Ordering answers must be an array of item IDs.");
        }
        Set<String> allowed = optionGroupIds(question, "items");
        if (order.size() > 0 && order.size() != allowed.size()) {
            throw new IllegalArgumentException("The ordering answer must include every item exactly once.");
        }
        Set<String> selected = new HashSet<>();
        for (JsonNode id : order) {
            if (!id.isTextual() || !allowed.contains(id.asText()) || !selected.add(id.asText())) {
                throw new IllegalArgumentException("The ordering answer contains invalid or repeated items.");
            }
        }
    }

    private void validateNumerical(JsonNode answer) {
        onlyKeys(answer, Set.of("value", "unit"));
        JsonNode value = answer.get("value");
        JsonNode unit = answer.get("unit");
        if (value != null && !value.isNull()
                && (!value.isNumber() || !Double.isFinite(value.asDouble()))) {
            throw new IllegalArgumentException("A numerical answer must be a finite number.");
        }
        if (unit != null && !unit.isNull() && (!unit.isTextual() || unit.asText().length() > 80)) {
            throw new IllegalArgumentException("The numerical answer unit must be 80 characters or fewer.");
        }
    }

    private Set<String> optionIds(JsonNode question) {
        Set<String> ids = new HashSet<>();
        JsonNode options = question.path("options");
        if (options.isArray()) {
            options.forEach(option -> {
                if (option.path("id").isTextual()) ids.add(option.path("id").asText());
            });
        }
        return ids;
    }

    private Set<String> optionGroupIds(JsonNode question, String group) {
        Set<String> ids = new HashSet<>();
        JsonNode values = question.path("options").path(group);
        if (values.isArray()) {
            values.forEach(item -> {
                if (item.path("id").isTextual()) ids.add(item.path("id").asText());
            });
        }
        return ids;
    }

    private void onlyKeys(JsonNode answer, Set<String> allowed) {
        answer.properties().forEach(entry -> {
            if (!allowed.contains(entry.getKey())) {
                throw new IllegalArgumentException("The answer contains unsupported fields.");
            }
        });
    }

    private AssessmentMarkingOutcome markObjective(
            String questionType, JsonNode key, JsonNode markingRules,
            BigDecimal maximumMarks, JsonNode answer) {
        if ("ESSAY".equals(questionType)
                || "FILL_IN_THE_BLANK".equals(questionType)
                    ) {
            return objectiveMarker.manualReviewRequired(maximumMarks);
        }
        return switch (questionType) {
                case "MULTIPLE_CHOICE" -> objectiveMarker.scoreMultipleChoice(
                        maximumMarks, key, markingRules, answer);
                case "MATCHING" -> objectiveMarker.scoreMatching(
                        maximumMarks, key, markingRules, answer);
                case "ORDERING" -> objectiveMarker.scoreOrdering(
                        maximumMarks, key, markingRules, answer);
            case "SINGLE_CHOICE" -> objectiveMarker.scoreSingleChoice(
                    maximumMarks,
                    UUID.fromString(key.path("correctOptionId").asText()),
                    answer == null ? null : UUID.fromString(answer.path("optionId").asText()));
            case "TRUE_FALSE" -> objectiveMarker.scoreTrueFalse(
                    maximumMarks, key.path("value").asBoolean(), answer == null ? null : answer.path("value").asBoolean());
            case "NUMERICAL" -> objectiveMarker.scoreNumerical(
                    maximumMarks,
                    decimal(key.path("value"), null),
                    decimal(key.path("tolerance"), null),
                    key.path("unit").isMissingNode() ? null : key.path("unit").asText(),
                    answer == null ? null : decimal(answer.path("value"), null),
                    answer == null ? null : answer.path("unit").asText());
            case "SHORT_ANSWER" -> objectiveMarker.scoreShortAnswer(
                    maximumMarks,
                    toStrings(key.path("acceptedAnswers")),
                    key.path("caseSensitive").asBoolean(false),
                    key.path("manualReview").asBoolean(false),
                    answer == null ? null : answer.path("text").asText());
            default -> objectiveMarker.manualReviewRequired(maximumMarks);
        };
    }

    private JsonNode findPaperQuestion(JsonNode paper, int number) {
        for (JsonNode section : paper.path("sections")) {
            for (JsonNode question : section.path("questions")) {
                if (question.path("number").asInt() == number) return question;
            }
        }
        throw new ConflictException("The submitted question is missing from the candidate paper.");
    }

    private List<JsonNode> flattenPaperQuestions(JsonNode paper) {
        List<JsonNode> questions = new ArrayList<>();
        for (JsonNode section : paper.path("sections")) {
            for (JsonNode question : section.path("questions")) {
                questions.add(question);
            }
        }
        return questions;
    }

    private JsonNode findAnswerKeyQuestion(JsonNode answerKey, int number) {
        for (JsonNode question : answerKey.path("questions")) {
            if (question.path("number").asInt() == number) return question;
        }
        return objectMapper.createObjectNode();
    }

    private UUID findQuestionVersion(JsonNode paper, int number) {
        JsonNode question = findPaperQuestion(paper, number);
        return UUID.fromString(question.path("questionVersionId").asText());
    }

    private AssessmentDeviceLease leaseForAttempt(AssessmentAttempt attempt) {
        if (attempt.getDeviceLeaseId() == null) {
            throw new ConflictException("The attempt is not bound to a registered computer.");
        }
        return deviceLeaseRepository.findById(attempt.getDeviceLeaseId())
                .orElseThrow(() -> new ConflictException("The attempt computer lease is missing."));
    }

    private void requireSameLease(AssessmentAttempt attempt, AssessmentDeviceLease lease) {
        if (!lease.getId().equals(attempt.getDeviceLeaseId())
                || !lease.getOrganizationId().equals(attempt.getOrganizationId())
                || !lease.getBranchId().equals(attempt.getBranchId())
                || !lease.getSession().getId().equals(attempt.getSession().getId())
                || !lease.getCandidate().getId().equals(attempt.getCandidate().getId())) {
            throw new ConflictException("The active attempt belongs to a different candidate device session.");
        }
    }

    private void requireSecurelyReleasedLease(
            AssessmentAttempt attempt, AssessmentCandidate candidate, UUID organizationId, UUID branchId) {
        if (attempt.getDeviceLeaseId() == null) {
            throw new ConflictException("The completed attempt has no registered computer lease.");
        }
        AssessmentDeviceLease lease = deviceLeaseRepository
                .findForUpdate(attempt.getDeviceLeaseId(), organizationId, branchId)
                .orElseThrow(() -> new ResourceNotFoundException("The attempt computer lease was not found."));
        if (!lease.getSession().getId().equals(candidate.getSession().getId())
                || !lease.getCandidate().getId().equals(candidate.getId())
                || !lease.getOrganizationId().equals(organizationId)
                || !lease.getBranchId().equals(branchId)
                || lease.getStatus() != AssessmentDeviceLeaseStatus.RELEASED
                || !attempt.getId().equals(lease.getSubmissionReference())
                || lease.getSubmissionConfirmedAt() == null
                || lease.getReleaseConfirmedAt() == null
                || !"SECURE_DEVICE_RELEASE".equals(lease.getReleaseReason())
                || lease.getCandidateTokenHash() != null
                || lease.getCandidateTokenExpiresAt() != null) {
            throw new ConflictException(
                    "A confirmed secure release of this submitted candidate session is required.");
        }
    }

    private int maxAttempts(AssessmentCandidatePaper paper) {
        int maxAttempts = readJson(paper.getPaperJson()).path("maxAttempts").asInt(1);
        if (maxAttempts < 1) {
            throw new ConflictException("The published paper has an invalid attempt policy.");
        }
        return maxAttempts;
    }
    private JsonNode readJson(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception exception) {
            throw new IllegalStateException("Invalid assessment JSON.", exception);
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not serialize assessment data.", exception);
        }
    }

    private Map<String, Object> readJsonMap(JsonNode node) {
        Map<String, Object> values = new LinkedHashMap<>();
        node.properties().forEach(entry -> values.put(entry.getKey(), entry.getValue()));
        return values;
    }

    private BigDecimal decimal(JsonNode node, BigDecimal fallback) {
        if (node == null || node.isMissingNode() || node.isNull()) return fallback;
        try {
            return node.decimalValue();
        } catch (Exception exception) {
            return fallback;
        }
    }

    private List<String> toStrings(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node != null && node.isArray()) node.forEach(value -> values.add(value.asText()));
        return values;
    }
}
