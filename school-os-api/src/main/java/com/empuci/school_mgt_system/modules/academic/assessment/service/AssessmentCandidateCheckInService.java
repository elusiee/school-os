package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateCheckInResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateCheckInStatusResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateIdentityPreviewResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCheckInVerificationMethod;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidateCheckIn;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceLease;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentDeviceLeaseStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateCheckInRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentAttemptRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentDeviceLeaseRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.gate.service.StudentIdCardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AssessmentCandidateCheckInService {

    private final AssessmentCandidateRepository candidateRepository;
    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentCandidateCheckInRepository checkInRepository;
    private final AssessmentDeviceLeaseRepository leaseRepository;
    private final StudentIdCardService studentIdCardService;
    private final AssessmentAccessService accessControl;
    private final AssessmentInvigilatorAssignmentAccessService invigilatorAccess;
    private final ScheduleAccessService access;
    private final AuditService audit;

    @Transactional
    public AssessmentCandidateIdentityPreviewResponse previewIdentity(
            UUID assessmentId, UUID sessionId, String studentCardToken) {
        var actor = access.currentActor();
        AssessmentSession session = requireEligibleSession(assessmentId, sessionId, actor, true);
        var verifiedCard = studentIdCardService.verifyActiveCardToken(
                studentCardToken, access.organizationId(), access.branchId());
        var student = verifiedCard.studentProfile();
        AssessmentCandidate candidate = candidateRepository
                .findForCheckIn(sessionId, student.getId())
                .filter(value -> Boolean.TRUE.equals(value.getIncluded()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Candidate is not allocated to this assessment session."));
        if (checkInRepository.existsById(candidate.getId())) {
            throw new ConflictException("Candidate has already been checked in to this session.");
        }

        var assessment = session.getVersion().getAssessment();
        var classSection = student.getCurrentClassSection();
        AssessmentDeviceLease lease = leaseRepository
                .findFirstBySessionIdAndCandidate_IdAndStatusNotOrderByAssignedAtDesc(
                        sessionId, candidate.getId(), AssessmentDeviceLeaseStatus.RELEASED)
                .orElse(null);
        var computer = lease == null ? null : lease.getComputer();
        var assignedVenue = computer == null ? null : computer.getVenue();
        var venue = assignedVenue == null ? session.getVenue() : assignedVenue;
        audit.record(actor, access.branchId(), "ASSESSMENT_CANDIDATE_IDENTITY_PREVIEWED",
                "ASSESSMENT_CANDIDATE", candidate.getId(),
                "sessionId=" + sessionId + "; cardVersion=" + verifiedCard.cardVersion());

        return new AssessmentCandidateIdentityPreviewResponse(
                candidate.getId(),
                student.getId(),
                fullStudentName(student),
                student.getAdmissionNumber(),
                classSection == null || classSection.getClasses() == null
                        ? null : classSection.getClasses().getName(),
                classSection == null ? null : classSection.getName(),
                student.getBranch() == null ? null : student.getBranch().getName(),
                student.getEnrollmentStatus() == null ? null : student.getEnrollmentStatus().name(),
                student.getProfilePhotoAssetId() != null,
                assessment.getName(),
                assessment.getAssessmentType() == null ? null : assessment.getAssessmentType().name(),
                assessment.getAcademicSession() == null ? null : assessment.getAcademicSession().getName(),
                assessment.getTerm() == null ? null : assessment.getTerm().getName(),
                session.getAssessmentDate(),
                session.getStartTime(),
                session.getEndTime(),
                venue == null ? null : venue.getName(),
                computer == null ? null : computer.getDisplayName(),
                computer == null ? null : computer.getCode(),
                computer == null ? null : computer.getSeatLabel(),
                studentIdCardService.assessmentPresentation(verifiedCard));
    }

    @Transactional
    public void rejectIdentity(UUID assessmentId, UUID sessionId, UUID candidateId) {
        var actor = access.currentActor();
        requireEligibleSession(assessmentId, sessionId, actor, false);
        AssessmentCandidate candidate = candidateRepository.findForManualCheckIn(sessionId, candidateId)
                .filter(value -> Boolean.TRUE.equals(value.getIncluded()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Candidate is not allocated to this assessment session."));
        audit.record(actor, access.branchId(), "ASSESSMENT_CANDIDATE_IDENTITY_REJECTED",
                "ASSESSMENT_CANDIDATE", candidate.getId(), "sessionId=" + sessionId);
    }

    @Transactional(readOnly = true)
    public com.empuci.school_mgt_system.modules.media.service.AssetService.AssetContent identityPreviewPhoto(
            UUID assessmentId, UUID sessionId, UUID candidateId) {
        var actor = access.currentActor();
        requireEligibleSession(assessmentId, sessionId, actor, false);
        AssessmentCandidate candidate = candidateRepository.findByIdAndSessionIdAndIncludedTrue(candidateId, sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Candidate is not allocated to this assessment session."));
        return studentIdCardService.assessmentProfilePhoto(candidate.getStudentProfile());
    }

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
        Map<UUID, AssessmentAttemptStatus> latestAttemptStatusByCandidate = new HashMap<>();
        List<UUID> candidateIds = visibleCandidates.stream().map(AssessmentCandidate::getId).toList();
        if (!candidateIds.isEmpty()) {
            attemptRepository.findBySessionIdAndCandidateIdInOrderByAttemptNumberDesc(
                            sessionId, candidateIds)
                    .forEach(attempt -> latestAttemptStatusByCandidate.putIfAbsent(
                            attempt.getCandidate().getId(), attempt.getStatus()));
        }
        return visibleCandidates.stream()
                .map(candidate -> {
                    AssessmentCandidateCheckIn checkIn = checkIns.get(candidate.getId());
                    var student = candidate.getStudentProfile();
                    AssessmentAttemptStatus attemptStatus =
                            latestAttemptStatusByCandidate.get(candidate.getId());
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
                            checkIn == null ? null : checkIn.getManualReason(),
                            attemptStatus == AssessmentAttemptStatus.SUBMITTED
                                    || attemptStatus == AssessmentAttemptStatus.AUTO_SUBMITTED);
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
        AssessmentSession session = invigilatorAccess.requireAssignedSession(
                assessmentId, sessionId, actor);
        var version = session.getVersion();
        var assessment = version == null ? null : version.getAssessment();
        if (!Boolean.TRUE.equals(assessment.getIsActive())
                || version.getStatus() != AssessmentVersionStatus.PUBLISHED
                || session.getStatus() != AssessmentSessionStatus.SCHEDULED) {
            throw new ConflictException(
                    "Candidates can only be checked in to an active assessment with a published, scheduled session.");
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

    private static String fullStudentName(com.empuci.school_mgt_system.modules.student.entity.StudentProfile student) {
        return java.util.stream.Stream.of(student.getFirstName(), student.getOtherNames(), student.getLastName())
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(" "));
    }
}
