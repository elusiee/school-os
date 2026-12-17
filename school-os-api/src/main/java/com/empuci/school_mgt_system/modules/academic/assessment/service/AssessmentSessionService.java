package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.AssessmentSessionRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.BulkAssessmentSessionsRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentInvigilatorResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentSessionResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.ClassSectionRefResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentInvigilator;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentVersionRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.academic.scheduling.validation.ScheduleRules;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AssessmentSessionService {

    private final AssessmentService assessmentService;
    private final AssessmentVersionRepository versionRepository;
    private final AssessmentSessionRepository sessionRepository;
    private final AssessmentValidationService validationService;
    private final ScheduleAccessService access;
    private final AuditService audit;
    private final AssessmentAccessService accessControl;

    @Transactional(readOnly = true)
    public List<AssessmentSessionResponse> list(UUID assessmentId, UUID versionId) {
        Assessment assessment = assessmentService.requireAssessment(assessmentId);
        AssessmentVersion version = versionId == null
                ? defaultVersion(assessment)
                : versionRepository.findByIdAndAssessmentId(versionId, assessmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment version not found."));
        AssessmentAccessService.SectionScope scope =
                accessControl.scope(AssessmentAccessService.VIEW_PERMISSION);
        return sessionRepository.findDetailedByVersionId(version.getId()).stream()
                .filter(session -> accessControl.isVisibleSession(session, scope))
                .map(session -> toResponse(session, scope)).toList();
    }

    @Transactional
    public AssessmentSessionResponse create(UUID assessmentId, AssessmentSessionRequest request) {
        Assessment assessment = assessmentService.lockAssessment(assessmentId, "ASSESSMENT_UPDATE");
        requireTargetSections(request.classSectionIds());
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        AssessmentSession session = build(version, request);
        session = sessionRepository.save(session);
        validationService.assertValid(assessment, version);
        audit.record(access.currentActor(), "CREATE", "ASSESSMENT_SESSION", session.getId(),
                "Assessment session added: " + assessment.getName());
        return toResponse(loadDetailed(session.getId()));
    }

    @Transactional
    public List<AssessmentSessionResponse> bulkCreate(UUID assessmentId,
                                                      BulkAssessmentSessionsRequest request) {
        Assessment assessment = assessmentService.lockAssessment(assessmentId, "ASSESSMENT_UPDATE");
        for (AssessmentSessionRequest sessionRequest : request.sessions()) {
            requireTargetSections(sessionRequest.classSectionIds());
        }
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        List<AssessmentSession> saved = new ArrayList<>();
        for (AssessmentSessionRequest sessionRequest : request.sessions()) {
            saved.add(sessionRepository.save(build(version, sessionRequest)));
        }
        validationService.assertValid(assessment, version);
        audit.record(access.currentActor(), "BULK_CREATE", "ASSESSMENT_SESSION", null,
                saved.size() + " sessions added to " + assessment.getName() + ".");
        return saved.stream()
                .map(session -> toResponse(loadDetailed(session.getId())))
                .toList();
    }

    @Transactional
    public AssessmentSessionResponse update(UUID assessmentId, UUID sessionId,
                                            AssessmentSessionRequest request) {
        Assessment assessment = assessmentService.lockAssessment(assessmentId, "ASSESSMENT_UPDATE");
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        AssessmentSession session = sessionRepository.findByIdAndVersionId(sessionId, version.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assessment session not found in the current draft."));

        accessControl.requireAllVisibleSessionSections(
                session, accessControl.scope("ASSESSMENT_UPDATE"));
        requireTargetSections(request.classSectionIds());
        session.setSubject(access.subject(request.subjectId()));
        session.setAssessmentDate(request.assessmentDate());
        session.setStartTime(request.startTime());
        session.setEndTime(request.endTime());
        session.setVenue(request.venueId() == null ? null : access.venue(request.venueId()));
        session.setNotes(request.notes());
        replaceClasses(session, request.classSectionIds());

        validationService.assertValid(assessment, version);
        AssessmentSession saved = sessionRepository.save(session);
        audit.record(access.currentActor(), "UPDATE", "ASSESSMENT_SESSION", saved.getId(),
                "Assessment session updated: " + assessment.getName());
        return toResponse(loadDetailed(saved.getId()));
    }

    @Transactional
    public void delete(UUID assessmentId, UUID sessionId) {
        Assessment assessment = assessmentService.lockAssessment(assessmentId, "ASSESSMENT_UPDATE");
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        AssessmentSession session = sessionRepository.findByIdAndVersionId(sessionId, version.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assessment session not found in the current draft."));
        accessControl.requireAllVisibleSessionSections(
                session, accessControl.scope("ASSESSMENT_UPDATE"));
        sessionRepository.delete(session);
        audit.record(access.currentActor(), "DELETE", "ASSESSMENT_SESSION", sessionId,
                "Assessment session removed: " + assessment.getName());
    }

    private AssessmentVersion defaultVersion(Assessment assessment) {
        return versionRepository.findFirstByAssessmentIdOrderByVersionNumberDesc(assessment.getId())
                .orElseThrow(() -> new ResourceNotFoundException("This assessment has no versions."));
    }

    /** Client-supplied section ids must be inside the caller's own resource scope. */
    private void requireTargetSections(java.util.List<UUID> sectionIds) {
        if (sectionIds == null || sectionIds.isEmpty()) return;
        AssessmentAccessService.SectionScope scope = accessControl.scopeAny("ASSESSMENT_UPDATE");
        for (UUID sectionId : sectionIds) {
            if (!scope.allows(sectionId)) {
                throw new ResourceNotFoundException("Class section not found on this branch.");
            }
        }
    }

    private AssessmentSession build(AssessmentVersion version, AssessmentSessionRequest request) {
        AssessmentSession session = AssessmentSession.builder()
                .version(version)
                .subject(access.subject(request.subjectId()))
                .assessmentDate(request.assessmentDate())
                .startTime(request.startTime())
                .endTime(request.endTime())
                .venue(request.venueId() == null ? null : access.venue(request.venueId()))
                .notes(request.notes())
                .build();
        replaceClasses(session, request.classSectionIds());
        return session;
    }

//    private void replaceClasses(AssessmentSession session, List<UUID> classSectionIds) {
//        if (session.getClassSections() == null) {
//            session.setClassSections(new LinkedHashSet<>());
//        }
//        session.getClassSections().clear();
//        if (classSectionIds == null) {
//            return;
//        }
//        for (UUID id : classSectionIds.stream().distinct().toList()) {
//            session.getClassSections().add(AssessmentSessionClass.builder()
//                    .session(session)
//                    .classSection(access.classSection(id))
//                    .build());
//        }
//    }

    private void replaceClasses(AssessmentSession session, List<UUID> classSectionIds) {
        if (session.getClassSections() == null) {
            session.setClassSections(new LinkedHashSet<>());
        }
        session.getClassSections().clear();
        if (session.getId() != null) {
            sessionRepository.saveAndFlush(session);
        }
        if (classSectionIds == null) {
            return;
        }
        for (UUID id : classSectionIds.stream().distinct().toList()) {
            session.getClassSections().add(AssessmentSessionClass.builder()
                    .session(session)
                    .classSection(access.classSection(id))
                    .build());
        }
    }

    private AssessmentSession loadDetailed(UUID sessionId) {
        return sessionRepository.findDetailedById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Assessment session not found."));
    }

    public static AssessmentSessionResponse toResponse(AssessmentSession session) {
        return toResponse(session, null);
    }

    /** A non-null scope hides section references and candidate counts from other sections. */
    public static AssessmentSessionResponse toResponse(
            AssessmentSession session, AssessmentAccessService.SectionScope scope) {
        AssessmentVersion version = session.getVersion();
        Assessment assessment = version == null ? null : version.getAssessment();
        var visibleCandidates = AssessmentAccessService.filterCandidates(session.getCandidates(), scope);
        long candidates = visibleCandidates.stream()
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIncluded())).count();
        List<ClassSectionRefResponse> classes = session.getClassSections() == null
                ? List.of()
                : session.getClassSections().stream()
                .filter(link -> scope == null || scope.allows(link.getClassSection().getId()))
                .map(link -> new ClassSectionRefResponse(
                        link.getClassSection().getId(), link.getClassSection().getName()))
                .toList();
        List<AssessmentInvigilatorResponse> invigilators = session.getInvigilators() == null
                ? List.of()
                : session.getInvigilators().stream()
                .map(AssessmentSessionService::toInvigilatorResponse)
                .toList();
        return new AssessmentSessionResponse(
                session.getId(),
                assessment == null ? null : assessment.getName(),
                assessment == null ? null : assessment.getAssessmentType().name(),
                session.getSubject().getId(),
                session.getSubject().getName(),
                session.getSubject().getCode(),
                session.getAssessmentDate(),
                session.getStartTime(),
                session.getEndTime(),
                ScheduleRules.durationMinutes(session.getStartTime(), session.getEndTime()),
                session.getVenue() == null ? null : session.getVenue().getId(),
                session.getVenue() == null ? null : session.getVenue().getName(),
                session.getStatus().name(),
                session.getNotes(),
                classes,
                candidates,
                invigilators);
    }

    public static AssessmentInvigilatorResponse toInvigilatorResponse(AssessmentInvigilator invigilator) {
        return new AssessmentInvigilatorResponse(
                invigilator.getId(),
                invigilator.getUser().getId(),
                ScheduleAccessService.displayName(invigilator.getUser()),
                invigilator.getInvigilatorRole().name());
    }
}
