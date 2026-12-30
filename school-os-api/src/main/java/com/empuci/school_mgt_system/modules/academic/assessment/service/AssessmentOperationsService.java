package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentAttendanceRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentIncidentRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentIncidentResolutionRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttendanceResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttendanceRowResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptEventResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentAttemptOperationsResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentIncidentResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentOperationsSummaryResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentQuestionAnalyticsResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AssessmentOperationsService {

    private final AssessmentSessionRepository sessionRepository;
    private final AssessmentCandidateCheckInRepository checkInRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentAttemptEventRepository eventRepository;
    private final AssessmentAttemptResultRepository resultRepository;
    private final AssessmentAttemptResultMarkRepository markRepository;
    private final AssessmentAttendanceRepository attendanceRepository;
    private final AssessmentIncidentRepository incidentRepository;
    private final AssessmentCandidateRepository candidateRepository;
    private final AssessmentCandidatePaperRepository candidatePaperRepository;
    private final AssessmentDeviceLeaseRepository deviceLeaseRepository;
    private final AssessmentAccessService assessmentAccess;
    private final ScheduleAccessService access;
    private final AuditService audit;
    private final CbtNotificationService cbtNotifications;
    private final tools.jackson.databind.ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<AssessmentAttemptOperationsResponse> attempts(UUID assessmentId, UUID sessionId) {
        AssessmentSession session = requireSessionOnBranch(assessmentId, sessionId);
        AssessmentAccessService.SectionScope scope = assessmentAccess.scopeAny(
                "ASSESSMENT_ATTEMPT_RESET",
                AssessmentAccessService.VIEW_PERMISSION,
                AssessmentAccessService.INVIGILATOR_PERMISSION,
                "ASSESSMENT_MARK_SUBMIT",
                "ASSESSMENT_MODERATE_RESULTS",
                "ASSESSMENT_APPROVE_RESULTS",
                "ASSESSMENT_PUBLISH_RESULTS",
                "ASSESSMENT_CORRECT_RESULTS");
        assessmentAccess.requireVisibleSession(session, scope);
        Map<UUID, AssessmentCandidate> candidates = candidateRepository
                .findDetailedBySessionId(sessionId).stream()
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIncluded()))
                .filter(candidate -> assessmentAccess.isVisibleCandidate(candidate, scope, session))
                .collect(Collectors.toMap(AssessmentCandidate::getId, candidate -> candidate));
        List<AssessmentAttempt> attempts = attemptRepository.findBySessionId(sessionId).stream()
                .filter(attempt -> !Boolean.TRUE.equals(attempt.getIsPractice()))
                .filter(attempt -> candidates.containsKey(attempt.getCandidate().getId()))
                .toList();
        Map<UUID, Long> counts = attempts.stream().collect(Collectors.groupingBy(
                attempt -> attempt.getCandidate().getId(), Collectors.counting()));
        return attempts.stream().map(attempt -> {
            AssessmentCandidate candidate = candidates.get(attempt.getCandidate().getId());
            AssessmentAttemptResult result = resultRepository.findByAttemptId(attempt.getId()).orElse(null);
            AssessmentCandidatePaper paper = candidatePaperRepository.findById(
                    attempt.getCandidatePaperId()).orElse(null);
            int limit = paper == null ? 1 : Math.max(1, readJson(paper.getPaperJson()).path("maxAttempts").asInt(1));
            int used = Math.toIntExact(counts.getOrDefault(candidate.getId(), 0L));
            AssessmentDeviceLease lease = attempt.getDeviceLeaseId() == null ? null
                    : deviceLeaseRepository.findById(attempt.getDeviceLeaseId()).orElse(null);
            boolean released = isSecurelyReleased(attempt, lease);
            boolean protectedResult = result == null
                    || result.getStatus() == AssessmentAttemptResultStatus.APPROVED
                    || result.getStatus() == AssessmentAttemptResultStatus.PUBLISHED
                    || result.getStatus() == AssessmentAttemptResultStatus.CORRECTED;
            boolean completed = attempt.getStatus() == AssessmentAttemptStatus.SUBMITTED
                    || attempt.getStatus() == AssessmentAttemptStatus.AUTO_SUBMITTED;
            String blocked = !completed ? "Only a submitted attempt can be reset."
                    : protectedResult ? (result == null ? "The attempt has no result to preserve."
                    : "The result is approved, published or corrected.")
                    : used >= limit ? "The configured attempt limit has been reached."
                    : !released ? "Secure device release has not been confirmed."
                    : null;
            var student = candidate.getStudentProfile();
            String candidateName = String.join(" ",
                    student.getFirstName() == null ? "" : student.getFirstName(),
                    student.getOtherNames() == null ? "" : student.getOtherNames(),
                    student.getLastName() == null ? "" : student.getLastName())
                    .replaceAll("\\s+", " ").trim();
            return new AssessmentAttemptOperationsResponse(
                    attempt.getId(), candidate.getId(), candidateName, student.getAdmissionNumber(),
                    session.getVersion().getAssessment().getName(),
                    session.getAssessmentDate() + " " + session.getStartTime() + " · "
                            + session.getSubject().getName(),
                    "Version " + session.getVersion().getVersionNumber(),
                    attempt.getAttemptNumber(), used, limit, used < limit ? used + 1 : null,
                    attempt.getStatus(), result == null ? null : result.getStatus(),
                    lease == null ? null : lease.getStatus(), released, blocked == null, blocked,
                    attempt.getDeadlineAt());
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<AssessmentAttemptEventResponse> attemptEvents(
            UUID assessmentId, UUID sessionId, UUID attemptId) {
        AssessmentSession session = requireVisibleSession(
                assessmentId, sessionId, AssessmentAccessService.VIEW_PERMISSION);
        AssessmentAccessService.SectionScope scope =
                assessmentAccess.scope(AssessmentAccessService.VIEW_PERMISSION);
        AssessmentAttempt attempt = attemptRepository.findByIdAndOrganizationIdAndBranchId(
                        attemptId, access.organizationId(), access.branchId())
                .filter(value -> value.getSession().getId().equals(sessionId)
                        && value.getSession().getId().equals(session.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Assessment attempt not found."));
        assessmentAccess.requireVisibleCandidate(
                attempt.getCandidate(), scope);
        return eventRepository.findByAttemptIdOrderByOccurredAtAsc(attemptId).stream()
                .map(event -> new AssessmentAttemptEventResponse(
                        event.getId(), event.getAttemptId(), event.getEventType(),
                        objectMapper.convertValue(readJson(event.getDetailsJson()),
                                new tools.jackson.core.type.TypeReference<>() {}),
                        event.getOccurredAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AssessmentAttendanceRowResponse> attendance(UUID assessmentId, UUID sessionId) {
        AssessmentSession session = requireSession(
                assessmentId, sessionId, AssessmentAccessService.INVIGILATOR_PERMISSION);
        AssessmentAccessService.SectionScope scope =
                assessmentAccess.scope(AssessmentAccessService.INVIGILATOR_PERMISSION);
        List<AssessmentCandidate> candidates = candidateRepository.findDetailedBySessionId(sessionId).stream()
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIncluded()))
                .filter(candidate -> assessmentAccess.isVisibleCandidate(candidate, scope, session))
                .toList();
        List<UUID> candidateIds = candidates.stream().map(AssessmentCandidate::getId).toList();
        Set<UUID> checkedInCandidateIds = checkInRepository.findAllById(candidateIds).stream()
                .map(AssessmentCandidateCheckIn::getCandidateId)
                .collect(Collectors.toSet());
        Map<UUID, AssessmentAttendance> attendanceByCandidate = attendanceRepository
                .findBySessionIdOrderByOccurredAtDesc(sessionId).stream()
                .filter(attendance -> candidateIds.contains(attendance.getCandidateId()))
                .collect(Collectors.toMap(
                        AssessmentAttendance::getCandidateId,
                        attendance -> attendance,
                        (first, ignored) -> first));
        return candidates.stream().map(candidate -> {
            var student = candidate.getStudentProfile();
            AssessmentAttendance attendance = attendanceByCandidate.get(candidate.getId());
            return new AssessmentAttendanceRowResponse(
                    candidate.getId(), student.getId(), student.getAdmissionNumber(),
                    ((student.getFirstName() == null ? "" : student.getFirstName()) + " "
                            + (student.getLastName() == null ? "" : student.getLastName())).trim(),
                    checkedInCandidateIds.contains(candidate.getId()),
                    attendance == null ? null : attendance.getStatus(),
                    attendance == null ? null : attendance.getOccurredAt(),
                    attendance == null ? null : attendance.getExplanation());
        }).toList();
    }

    @Transactional(readOnly = true)
    public AssessmentOperationsSummaryResponse summary(UUID assessmentId, UUID sessionId) {
        AssessmentSession session = requireVisibleSession(
                assessmentId, sessionId, AssessmentAccessService.VIEW_PERMISSION);
        AssessmentAccessService.SectionScope scope =
                assessmentAccess.scope(AssessmentAccessService.VIEW_PERMISSION);
        List<AssessmentCandidate> candidates = candidateRepository.findBySessionId(sessionId).stream()
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIncluded()))
                .filter(candidate -> assessmentAccess.isVisibleCandidate(candidate, scope, session))
                .toList();
        Set<UUID> visibleCandidateIds = candidates.stream()
                .map(AssessmentCandidate::getId)
                .collect(Collectors.toSet());
        Set<UUID> checkedInCandidateIds = checkInRepository.findAllById(
                        candidates.stream().map(AssessmentCandidate::getId).toList())
                .stream()
                .map(AssessmentCandidateCheckIn::getCandidateId)
                .collect(Collectors.toSet());
        long candidateCount = candidates.size();
        long checkedIn = checkedInCandidateIds.size();
        List<AssessmentAttempt> attempts = attemptRepository.findBySessionId(sessionId).stream()
                .filter(attempt -> !Boolean.TRUE.equals(attempt.getIsPractice()))
                .filter(attempt -> visibleCandidateIds.contains(attempt.getCandidate().getId()))
                .toList();
        long inProgress = attempts.stream()
                .filter(attempt -> attempt.getStatus() == AssessmentAttemptStatus.IN_PROGRESS)
                .count();
        long submitted = attempts.stream()
                .filter(attempt -> attempt.getStatus() == AssessmentAttemptStatus.SUBMITTED
                        || attempt.getStatus() == AssessmentAttemptStatus.AUTO_SUBMITTED)
                .count();
        long absent = attendanceRepository.findBySessionIdOrderByOccurredAtDesc(sessionId).stream()
                .filter(row -> visibleCandidateIds.contains(row.getCandidateId()))
                .filter(row -> row.getStatus() == AssessmentAttendanceStatus.ABSENT)
                .count();
        List<AssessmentIncident> incidents = incidentRepository.findBySessionIdOrderByOccurredAtDesc(sessionId);
        if (scope.subjectTeacherScoped()) {
            incidents = incidents.stream()
                    .filter(incident -> incident.getCandidateId() != null
                            && visibleCandidateIds.contains(incident.getCandidateId()))
                    .toList();
        }
        long open = incidents.stream()
                .filter(row -> row.getStatus() == AssessmentIncidentStatus.OPEN
                        || row.getStatus() == AssessmentIncidentStatus.INVESTIGATING)
                .count();
        return new AssessmentOperationsSummaryResponse(
                sessionId, candidateCount, checkedIn, inProgress, submitted,
                absent, incidents.size(), open, OffsetDateTime.now());
    }

    @Transactional
    public AssessmentAttendanceResponse recordAttendance(
            UUID assessmentId, UUID sessionId, AssessmentAttendanceRequest request) {
        AssessmentSession session = requireSession(
                assessmentId, sessionId, AssessmentAccessService.INVIGILATOR_PERMISSION);
        AssessmentAccessService.SectionScope scope =
                assessmentAccess.scope(AssessmentAccessService.INVIGILATOR_PERMISSION);
        AssessmentCandidate candidate = candidateRepository
                .findById(request.candidateId())
                .filter(value -> value.getSession() != null
                        && value.getSession().getId().equals(sessionId)
                        && Boolean.TRUE.equals(value.getIncluded()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Candidate is not allocated to this session."));
        assessmentAccess.requireVisibleCandidate(candidate, scope);
        AssessmentAttendance attendance = attendanceRepository
                .findBySessionIdAndCandidateId(sessionId, candidate.getId())
                .orElseGet(() -> {
                    AssessmentAttendance value = new AssessmentAttendance();
                    value.setId(java.util.UUID.randomUUID());
                    value.setOrganizationId(access.organizationId());
                    value.setBranchId(access.branchId());
                    value.setSessionId(sessionId);
                    value.setCandidateId(candidate.getId());
                    return value;
                });
        String explanation = request.explanation() == null ? null : request.explanation().trim();
        attendance.setStatus(request.status());
        attendance.setOccurredAt(OffsetDateTime.now());
        attendance.setRecordedBy(access.currentActor().getId());
        attendance.setExplanation(explanation);
        attendance = attendanceRepository.save(attendance);
        audit.record(access.currentActor(), access.branchId(), "ASSESSMENT_ATTENDANCE_RECORDED",
                "ASSESSMENT_CANDIDATE", candidate.getId(),
                "sessionId=" + sessionId + "; status=" + request.status());
        return new AssessmentAttendanceResponse(
                attendance.getId(), candidate.getId(), attendance.getStatus(),
                attendance.getOccurredAt(), attendance.getRecordedBy(), attendance.getExplanation());
    }

    @Transactional
    public AssessmentIncidentResponse recordIncident(
            UUID assessmentId, UUID sessionId, AssessmentIncidentRequest request) {
        AssessmentSession session = requireSession(
                assessmentId, sessionId, AssessmentAccessService.INVIGILATOR_PERMISSION);
        AssessmentAccessService.SectionScope scope =
                assessmentAccess.scope(AssessmentAccessService.INVIGILATOR_PERMISSION);
        if (request.incidentType() == null) {
            throw new IllegalArgumentException("An incident type is required.");
        }
        User actor = access.currentActor();
        AssessmentIncident incident = new AssessmentIncident();
        if (request.candidateId() != null) {
            AssessmentCandidate candidate = candidateRepository.findById(request.candidateId())
                    .filter(value -> value.getSession() != null
                            && value.getSession().getId().equals(sessionId)
                            && Boolean.TRUE.equals(value.getIncluded()))
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Candidate is not allocated to this session."));
            assessmentAccess.requireVisibleCandidate(candidate, scope);
        }
        if (request.attemptId() != null) {
            AssessmentAttempt attempt = attemptRepository
                    .findByIdAndOrganizationIdAndBranchId(
                            request.attemptId(), access.organizationId(), access.branchId())
                    .filter(value -> value.getSession() != null
                            && value.getSession().getId().equals(sessionId))
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Attempt is not bound to this assessment session."));
            assessmentAccess.requireVisibleCandidate(attempt.getCandidate(), scope);
            if (request.candidateId() != null
                    && !attempt.getCandidate().getId().equals(request.candidateId())) {
                throw new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT,
                        "Candidate and attempt identifiers do not match.");
            }
        }
        incident.setOrganizationId(access.organizationId());
        incident.setBranchId(access.branchId());
        incident.setSessionId(sessionId);
        incident.setCandidateId(request.candidateId());
        incident.setAttemptId(request.attemptId());
        incident.setIncidentType(request.incidentType());
        incident.setStatus(AssessmentIncidentStatus.OPEN);
        incident.setObservedFacts(request.observedFacts().trim());
        incident.setAllegation(request.allegation() == null
                ? null : request.allegation().trim());
        incident.setReportedBy(actor.getId());
        incident.setOccurredAt(OffsetDateTime.now());
        incident = incidentRepository.save(incident);
        audit.record(actor, access.branchId(), "ASSESSMENT_INCIDENT_REPORTED",
                "ASSESSMENT_INCIDENT", incident.getId(),
                "sessionId=" + sessionId + "; type=" + request.incidentType());
        cbtNotifications.notifyIncident(
                session.getVersion().getAssessment().getOrganization(),
                session.getVersion().getAssessment().getBranch(),
                incident);
        return incidentResponse(incident);
    }

    @Transactional(readOnly = true)
    public List<AssessmentIncidentResponse> incidents(UUID assessmentId, UUID sessionId) {
        requireSession(assessmentId, sessionId, AssessmentAccessService.INVIGILATOR_PERMISSION);
        return incidentRepository.findBySessionIdOrderByOccurredAtDesc(sessionId).stream()
                .map(this::incidentResponse)
                .toList();
    }

    @Transactional
    public AssessmentIncidentResponse resolveIncident(
            UUID assessmentId, UUID sessionId, UUID incidentId,
            AssessmentIncidentResolutionRequest request) {
        requireSession(assessmentId, sessionId, "ASSESSMENT_CONFIG_MANAGE");
        if (request.status() == AssessmentIncidentStatus.OPEN
                || request.status() == AssessmentIncidentStatus.INVESTIGATING) {
            throw new IllegalArgumentException("A resolved incident must be resolved or dismissed.");
        }
        AssessmentIncident incident = incidentRepository.findById(incidentId)
                .filter(value -> value.getSessionId().equals(sessionId)
                        && value.getOrganizationId().equals(access.organizationId())
                        && value.getBranchId().equals(access.branchId()))
                .orElseThrow(() -> new ResourceNotFoundException("Assessment incident not found."));
        User actor = access.currentActor();
        OffsetDateTime now = OffsetDateTime.now();
        incident.setStatus(request.status());
        incident.setOutcome(request.outcome().trim());
        incident.setResolvedBy(actor.getId());
        incident.setResolvedAt(now);
        incident = incidentRepository.save(incident);
        audit.record(actor, access.branchId(), "ASSESSMENT_INCIDENT_RESOLVED",
                "ASSESSMENT_INCIDENT", incident.getId(),
                "sessionId=" + sessionId + "; status=" + request.status());
        AssessmentSession session = sessionRepository.findDetailedById(sessionId).orElseThrow();
        cbtNotifications.notifyIncidentResolved(
                session.getVersion().getAssessment().getOrganization(),
                session.getVersion().getAssessment().getBranch(),
                incident);
        return incidentResponse(incident);
    }

    @Transactional(readOnly = true)
    public List<AssessmentQuestionAnalyticsResponse> questionAnalytics(
            UUID assessmentId, UUID sessionId) {
        AssessmentSession session = requireVisibleSession(
                assessmentId, sessionId, AssessmentAccessService.VIEW_PERMISSION);
        AssessmentAccessService.SectionScope scope =
                assessmentAccess.scope(AssessmentAccessService.VIEW_PERMISSION);
        Set<UUID> visibleCandidateIds = candidateRepository.findBySessionId(sessionId).stream()
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIncluded()))
                .filter(candidate -> assessmentAccess.isVisibleCandidate(candidate, scope, session))
                .map(AssessmentCandidate::getId)
                .collect(Collectors.toSet());
        Map<Integer, List<AssessmentAttemptResultMark>> marksByQuestion = new TreeMap<>();
        for (AssessmentAttempt attempt : attemptRepository.findBySessionId(sessionId)) {
            if (Boolean.TRUE.equals(attempt.getIsPractice())
                    || !visibleCandidateIds.contains(attempt.getCandidate().getId())) continue;
            resultRepository.findByAttemptId(attempt.getId()).ifPresent(result ->
                    markRepository.findByResultIdOrderByQuestionNumberAsc(result.getId())
                            .forEach(mark -> marksByQuestion
                                    .computeIfAbsent(mark.getQuestionNumber(), key -> new ArrayList<>())
                                    .add(mark)));
        }
        return marksByQuestion.entrySet().stream().map(entry -> {
            var marks = entry.getValue();
            long manual = marks.stream()
                    .filter(mark -> mark.getMarkingStatus() == AssessmentAttemptMarkingStatus.MANUAL_REVIEW_REQUIRED)
                    .count();
            long auto = marks.size() - manual;
            BigDecimal awarded = marks.stream()
                    .filter(mark -> mark.getAwardedMarks() != null)
                    .map(AssessmentAttemptResultMark::getAwardedMarks)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(
                            Math.max(1, marks.stream().filter(mark -> mark.getAwardedMarks() != null).count())),
                            2, RoundingMode.HALF_UP);
            BigDecimal maximum = marks.stream()
                    .map(AssessmentAttemptResultMark::getMaximumMarks)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(marks.size()), 2, RoundingMode.HALF_UP);
            BigDecimal percent = maximum.signum() == 0 ? BigDecimal.ZERO
                    : awarded.divide(maximum, 4, RoundingMode.HALF_UP)
                            .multiply(BigDecimal.valueOf(100))
                            .setScale(2, RoundingMode.HALF_UP);
            return new AssessmentQuestionAnalyticsResponse(
                    entry.getKey(), marks.size(), auto, manual, awarded, maximum, percent);
        }).toList();
    }

    private AssessmentSession requireSession(
            UUID assessmentId, UUID sessionId, String permissionCode) {
        return requireSession(assessmentId, sessionId, permissionCode, true);
    }

    private AssessmentSession requireVisibleSession(
            UUID assessmentId, UUID sessionId, String permissionCode) {
        return requireSession(assessmentId, sessionId, permissionCode, false);
    }

    private AssessmentSession requireSession(
            UUID assessmentId, UUID sessionId, String permissionCode, boolean requireAllSections) {
        AssessmentSession session = requireSessionOnBranch(assessmentId, sessionId);
        AssessmentAccessService.SectionScope scope = assessmentAccess.scope(permissionCode);
        assessmentAccess.requireVisibleSession(session, scope);
        if (requireAllSections) {
            assessmentAccess.requireAllVisibleSessionSections(session, scope);
        }
        return session;
    }

    private AssessmentSession requireSessionOnBranch(UUID assessmentId, UUID sessionId) {
        AssessmentSession session = sessionRepository.findDetailedById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment session not found."));
        if (session.getVersion() == null
                || session.getVersion().getAssessment() == null
                || !assessmentId.equals(session.getVersion().getAssessment().getId())
                || session.getVersion().getAssessment().getOrganization() == null
                || !access.organizationId().equals(session.getVersion().getAssessment().getOrganization().getId())
                || session.getVersion().getAssessment().getBranch() == null
                || !access.branchId().equals(session.getVersion().getAssessment().getBranch().getId())) {
            throw new ResourceNotFoundException("Assessment session not found on this branch.");
        }
        return session;
    }

    private AssessmentIncidentResponse incidentResponse(AssessmentIncident incident) {
        return new AssessmentIncidentResponse(
                incident.getId(), incident.getCandidateId(), incident.getAttemptId(),
                incident.getIncidentType(), incident.getStatus(), incident.getObservedFacts(),
                incident.getAllegation(), incident.getOutcome(), incident.getReportedBy(),
                incident.getReportedByDeviceId(), incident.getComputerId(),
                incident.getSourceAttemptEventId(), incident.getOccurredAt(), incident.getResolvedAt());
    }

    private boolean isSecurelyReleased(AssessmentAttempt attempt, AssessmentDeviceLease lease) {
        return lease != null
                && lease.getStatus() == AssessmentDeviceLeaseStatus.RELEASED
                && lease.getSession().getId().equals(attempt.getSession().getId())
                && lease.getCandidate().getId().equals(attempt.getCandidate().getId())
                && lease.getOrganizationId().equals(attempt.getOrganizationId())
                && lease.getBranchId().equals(attempt.getBranchId())
                && attempt.getId().equals(lease.getSubmissionReference())
                && lease.getSubmissionConfirmedAt() != null
                && lease.getReleaseConfirmedAt() != null
                && "SECURE_DEVICE_RELEASE".equals(lease.getReleaseReason())
                && lease.getCandidateTokenHash() == null
                && lease.getCandidateTokenExpiresAt() == null;
    }

    private tools.jackson.databind.JsonNode readJson(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (Exception exception) {
            throw new IllegalStateException("Invalid assessment JSON.", exception);
        }
    }
}
