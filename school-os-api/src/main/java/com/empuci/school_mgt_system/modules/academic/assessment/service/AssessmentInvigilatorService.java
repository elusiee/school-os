package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentInvigilatorRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentInvigilatorResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.InvigilatorRole;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentInvigilatorRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AssessmentInvigilatorService {

    private final AssessmentService assessmentService;
    private final AssessmentSessionRepository sessionRepository;
    private final AssessmentInvigilatorRepository invigilatorRepository;
    private final AssessmentValidationService validationService;
    private final ScheduleAccessService access;
    private final AuditService audit;
    private final AssessmentAccessService accessControl;

    @Transactional(readOnly = true)
    public List<AssessmentInvigilatorResponse> list(UUID assessmentId, UUID sessionId) {
        Assessment assessment = assessmentService.requireAssessment(assessmentId);
        AssessmentVersion version = assessmentService.requireCurrentVersion(assessment);
        AssessmentSession session = requireSession(sessionId, version.getId());
        accessControl.requireAllVisibleSessionSections(
                session, accessControl.scope(AssessmentAccessService.INVIGILATOR_PERMISSION));
        return invigilatorRepository.findBySessionId(session.getId()).stream()
                .map(AssessmentSessionService::toInvigilatorResponse).toList();
    }

    @Transactional
    public List<AssessmentInvigilatorResponse> assign(UUID assessmentId, UUID sessionId,
                                                      AssessmentInvigilatorRequest request) {
        Assessment assessment = assessmentService.lockAssessment(
                assessmentId, AssessmentAccessService.INVIGILATOR_PERMISSION);
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        AssessmentSession session = requireSession(sessionId, version.getId());
        accessControl.requireAllVisibleSessionSections(
                session, accessControl.scope(AssessmentAccessService.INVIGILATOR_PERMISSION));
        var user = access.staff(request.userId());
        if (Boolean.FALSE.equals(user.getIsActive())) {
            throw new ConflictException("Inactive staff members cannot be assigned as invigilators.");
        }

        InvigilatorRole role = request.role() == null ? InvigilatorRole.INVIGILATOR : request.role();
        if (role == InvigilatorRole.CHIEF) {
            for (AssessmentInvigilator existing : invigilatorRepository.findBySessionId(sessionId)) {
                if (existing.getInvigilatorRole() == InvigilatorRole.CHIEF) {
                    existing.setInvigilatorRole(InvigilatorRole.INVIGILATOR);
                    invigilatorRepository.save(existing);
                }
            }
        }

        AssessmentInvigilator invigilator = invigilatorRepository
                .findBySessionIdAndUserId(sessionId, user.getId())
                .orElseGet(() -> AssessmentInvigilator.builder()
                        .session(session)
                        .user(user)
                        .build());
        invigilator.setInvigilatorRole(role);
        invigilatorRepository.save(invigilator);
        validationService.assertDraftValid(assessment, version);
        audit.record(access.currentActor(), "ASSIGN_INVIGILATOR", "ASSESSMENT_SESSION", sessionId,
                "Invigilator assigned to " + assessment.getName() + ".");
        return invigilatorRepository.findBySessionId(sessionId).stream()
                .map(AssessmentSessionService::toInvigilatorResponse).toList();
    }

    @Transactional
    public void remove(UUID assessmentId, UUID sessionId, UUID invigilatorId) {
        Assessment assessment = assessmentService.lockAssessment(
                assessmentId, AssessmentAccessService.INVIGILATOR_PERMISSION);
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        AssessmentSession session = requireSession(sessionId, version.getId());
        accessControl.requireAllVisibleSessionSections(
                session, accessControl.scope(AssessmentAccessService.INVIGILATOR_PERMISSION));
        AssessmentInvigilator invigilator = invigilatorRepository
                .findByIdAndSessionId(invigilatorId, session.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Invigilator assignment not found."));
        invigilatorRepository.delete(invigilator);
        audit.record(access.currentActor(), "REMOVE_INVIGILATOR", "ASSESSMENT_SESSION", sessionId,
                "Invigilator removed from " + assessment.getName() + ".");
    }

    private AssessmentSession requireSession(UUID sessionId, UUID versionId) {
        return sessionRepository.findByIdAndVersionId(sessionId, versionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assessment session not found in the current draft."));
    }
}
