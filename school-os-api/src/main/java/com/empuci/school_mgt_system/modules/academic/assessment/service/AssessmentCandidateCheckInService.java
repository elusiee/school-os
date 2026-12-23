package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateCheckInResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateCheckInStatusResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCheckInVerificationMethod;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidateCheckIn;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateCheckInRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AssessmentCandidateCheckInService {

    private final AssessmentSessionRepository sessionRepository;
    private final AssessmentCandidateRepository candidateRepository;
    private final AssessmentCandidateCheckInRepository checkInRepository;
    private final AssessmentInvigilatorRepository invigilatorRepository;
    private final StudentIdCardService studentIdCardService;
    private final AssessmentAccessService accessControl;
    private final ScheduleAccessService access;
    private final AuditService audit;

    @Transactional
    public AssessmentCandidateCheckInResponse checkIn(
            UUID assessmentId, UUID sessionId, String studentCardToken) {
        return checkIn(assessmentId, sessionId, studentCardToken, true);
    }

    @Transactional
    public AssessmentCandidateCheckInResponse checkIn(
            UUID assessmentId, UUID sessionId, String studentCardToken,
            boolean visualConfirmed) {
        if (!visualConfirmed) {
            throw new IllegalArgumentException(
                    "Invigilator visual confirmation is required for card check-in.");
        }
        var actor = access.currentActor();
        AssessmentSession session = requireEligibleSession(assessmentId, sessionId, actor, true);
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();

        var verifiedCard = studentIdCardService.verifyActiveCardToken(
                studentCardToken, organizationId, branchId);
        var student = verifiedCard.studentProfile();
        AssessmentCandidate candidate = candidateRepository
                .findForCheckIn(sessionId, student.getId())
                .filter(value -> Boolean.TRUE.equals(value.getIncluded()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Candidate is not allocated to this assessment session."));
        if (checkInRepository.existsById(candidate.getId())) {
            throw new ConflictException("Candidate has already been checked in to this session.");
        }

        OffsetDateTime checkedInAt = OffsetDateTime.now();
        AssessmentCandidateCheckIn checkIn = checkInRepository.save(AssessmentCandidateCheckIn.builder()
                .candidate(candidate)
                .checkedInBy(actor)
                .studentIdCardVersion(verifiedCard.cardVersion())
                .verificationMethod(AssessmentCheckInVerificationMethod.ID_CARD)
                .checkedInAt(checkedInAt)
                .build());
        audit.record(actor, branchId, "ASSESSMENT_CANDIDATE_CHECKED_IN",
                "ASSESSMENT_CANDIDATE", candidate.getId(),
                "sessionId=" + sessionId + "; cardVersion=" + verifiedCard.cardVersion()
                        + "; visualConfirmed=true");

        return toResponse(candidate, checkIn, actor.getId(), sessionId);
    }

    @Transactional
    public AssessmentCandidateCheckInResponse checkInManually(
            UUID assessmentId, UUID sessionId, UUID candidateId, String reason) {
        var actor = access.currentActor();
        AssessmentSession session = requireEligibleSession(assessmentId, sessionId, actor, true);
        String normalizedReason = reason == null ? "" : reason.trim();
        if (normalizedReason.isEmpty() || normalizedReason.length() > 500) {
            throw new IllegalArgumentException("A manual check-in reason between 1 and 500 characters is required.");
        }
        AssessmentCandidate candidate = candidateRepository
                .findForManualCheckIn(sessionId, candidateId)
                .filter(value -> Boolean.TRUE.equals(value.getIncluded()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Candidate is not allocated to this assessment session."));
        if (checkInRepository.existsById(candidateId)) {
            throw new ConflictException("Candidate has already been checked in to this session.");
        }

        AssessmentCandidateCheckIn checkIn = checkInRepository.save(AssessmentCandidateCheckIn.builder()
                .candidate(candidate)
                .checkedInBy(actor)
                .verificationMethod(AssessmentCheckInVerificationMethod.MANUAL_EXCEPTION)
                .manualReason(normalizedReason)
                .checkedInAt(OffsetDateTime.now())
                .build());
        audit.record(actor, access.branchId(), "ASSESSMENT_CANDIDATE_MANUAL_CHECK_IN",
                "ASSESSMENT_CANDIDATE", candidate.getId(),
                "sessionId=" + sessionId + "; reason=" + normalizedReason);
        return toResponse(candidate, checkIn, actor.getId(), sessionId);
    }

    @Transactional(readOnly = true)
    public List<AssessmentCandidateCheckInStatusResponse> listCheckInStatuses(
            UUID assessmentId, UUID sessionId) {
        var actor = access.currentActor();
        requireEligibleSession(assessmentId, sessionId, actor, false);
        var scope = accessControl.scope(AssessmentAccessService.INVIGILATOR_PERMISSION);
        List<AssessmentCandidate> visibleCandidates = candidateRepository.findDetailedBySessionId(sessionId).stream()
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIncluded()))
                .filter(candidate -> accessControl.isVisibleCandidate(candidate, scope))
                .toList();
        Map<UUID, AssessmentCandidateCheckIn> checkIns = checkInRepository.findAllById(
                        visibleCandidates.stream().map(AssessmentCandidate::getId).toList())
                .stream()
                .collect(Collectors.toMap(AssessmentCandidateCheckIn::getCandidateId, Function.identity()));
        return visibleCandidates.stream()
                .map(candidate -> {
                    AssessmentCandidateCheckIn checkIn = checkIns.get(candidate.getId());
                    var student = candidate.getStudentProfile();
                    String name = ((student.getFirstName() == null ? "" : student.getFirstName()) + " "
                            + (student.getLastName() == null ? "" : student.getLastName())).trim();
                    return new AssessmentCandidateCheckInStatusResponse(
                            candidate.getId(),
                            student.getId(),
                            student.getAdmissionNumber(),
                            name,
                            checkIn == null ? "NOT_CHECKED_IN" : "CHECKED_IN",
                            checkIn == null ? null : checkIn.getVerificationMethod().name(),
                            checkIn == null ? null : checkIn.getCheckedInAt(),
                            checkIn == null || checkIn.getCheckedInBy() == null
                                    ? null : checkIn.getCheckedInBy().getId(),
                            checkIn == null ? null : checkIn.getManualReason());
                })
                .toList();
    }

    private AssessmentSession requireEligibleSession(
            UUID assessmentId, UUID sessionId, com.empuci.school_mgt_system.modules.identity.entity.User actor,
            boolean enforceWindow) {
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        if (!Boolean.TRUE.equals(actor.getIsActive()) || Boolean.TRUE.equals(actor.getIsArchived())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only an active invigilator can check in candidates.");
        }
        AssessmentSession session = sessionRepository.findDetailedById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment session not found."));
        var version = session.getVersion();
        var assessment = version == null ? null : version.getAssessment();
        if (assessment == null
                || !assessmentId.equals(assessment.getId())
                || assessment.getOrganization() == null
                || !organizationId.equals(assessment.getOrganization().getId())
                || assessment.getBranch() == null
                || !branchId.equals(assessment.getBranch().getId())) {
            throw new ResourceNotFoundException("Assessment session not found on this branch.");
        }
        accessControl.requireVisibleSession(session, AssessmentAccessService.INVIGILATOR_PERMISSION);
        accessControl.requireAllVisibleSessionSections(
                session, accessControl.scope(AssessmentAccessService.INVIGILATOR_PERMISSION));
        if (!Boolean.TRUE.equals(assessment.getIsActive())
                || version.getStatus() != AssessmentVersionStatus.PUBLISHED
                || session.getStatus() != AssessmentSessionStatus.SCHEDULED) {
            throw new ConflictException(
                    "Candidates can only be checked in to an active assessment with a published, scheduled session.");
        }
        if (invigilatorRepository.findBySessionIdAndUserId(sessionId, actor.getId()).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only an invigilator assigned to this session can check in candidates.");
        }
        if (enforceWindow) AssessmentCheckInWindow.requireOpen(session, OffsetDateTime.now());
        return session;
    }

    private AssessmentCandidateCheckInResponse toResponse(
            AssessmentCandidate candidate, AssessmentCandidateCheckIn checkIn, UUID actorId, UUID sessionId) {
        var student = candidate.getStudentProfile();
        return new AssessmentCandidateCheckInResponse(
                candidate.getId(),
                sessionId,
                student.getId(),
                student.getAdmissionNumber(),
                student.getFirstName() + " " + student.getLastName(),
                actorId,
                checkIn.getCheckedInAt(),
                checkIn.getStudentIdCardVersion(),
                checkIn.getVerificationMethod().name(),
                checkIn.getManualReason());
    }
}
