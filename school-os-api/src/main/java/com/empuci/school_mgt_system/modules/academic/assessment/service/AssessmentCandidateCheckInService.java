package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateCheckInResponse;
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
        UUID organizationId = access.organizationId();
        UUID branchId = access.branchId();
        var actor = access.currentActor();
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
                .checkedInAt(checkedInAt)
                .build());
        audit.record(actor, branchId, "ASSESSMENT_CANDIDATE_CHECKED_IN",
                "ASSESSMENT_CANDIDATE", candidate.getId(),
                "sessionId=" + sessionId + "; cardVersion=" + verifiedCard.cardVersion());

        return new AssessmentCandidateCheckInResponse(
                candidate.getId(),
                sessionId,
                student.getId(),
                student.getAdmissionNumber(),
                student.getFirstName() + " " + student.getLastName(),
                actor.getId(),
                checkIn.getCheckedInAt(),
                checkIn.getStudentIdCardVersion());
    }
}
