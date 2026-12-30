package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.common.exception.ResourceNotFoundException;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.request.CandidateAllocationRequest;
import com.empuci.school_mgt_system.modules.academic.assessment.dto.response.AssessmentCandidateResponse;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionClass;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.CandidateSource;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.student.entity.EnrollmentStatus;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Class-derived and individual assessment candidate allocation. Class-derived candidates are
 * refreshed from the existing enrollment relationship; individual overrides are kept
 * distinguishable and are never silently rewritten after publication (published versions are
 * immutable).
 */
@Service
@RequiredArgsConstructor
public class AssessmentCandidateService {

    private final AssessmentService assessmentService;
    private final AssessmentSessionRepository sessionRepository;
    private final AssessmentCandidateRepository candidateRepository;
    private final com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentVersionRepository versionRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final AssessmentValidationService validationService;
    private final ScheduleAccessService access;
    private final AuditService audit;
    private final AssessmentAccessService accessControl;
    private final AssessmentInvigilatorAssignmentAccessService invigilatorAccess;

    @Transactional(readOnly = true)
    public List<AssessmentCandidateResponse> list(UUID assessmentId, UUID sessionId) {
        Assessment assessment = assessmentService.requireAssessment(assessmentId);
        AssessmentVersion version = versionRepository
                .findFirstByAssessmentIdOrderByVersionNumberDesc(assessment.getId())
                .orElseThrow(() -> new ResourceNotFoundException("This assessment has no versions."));
        AssessmentSession session = requireSession(sessionId, version.getId());
        accessControl.requireVisibleSession(session, AssessmentAccessService.CANDIDATE_PERMISSION);
        return accessControl.visibleCandidates(
                        candidateRepository.findDetailedBySessionId(session.getId()),
                        AssessmentAccessService.CANDIDATE_PERMISSION, session)
                .stream()
                .map(AssessmentCandidateService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<AssessmentCandidateResponse> listForAssignedInvigilator(
            UUID assessmentId, UUID sessionId) {
        AssessmentSession session = invigilatorAccess.requireAssignedSession(
                assessmentId, sessionId, access.currentActor());
        AssessmentVersion version = session.getVersion();
        Assessment assessment = version.getAssessment();
        if (!Boolean.TRUE.equals(assessment.getIsActive())
                || version.getStatus() != AssessmentVersionStatus.PUBLISHED
                || session.getStatus() != AssessmentSessionStatus.SCHEDULED) {
            throw new ConflictException(
                    "Candidates can only be viewed for an active assessment with a published, scheduled session.");
        }
        return candidateRepository.findDetailedBySessionId(sessionId).stream()
                .filter(candidate -> Boolean.TRUE.equals(candidate.getIncluded()))
                .map(AssessmentCandidateService::toResponse)
                .toList();
    }

    @Transactional
    public List<AssessmentCandidateResponse> allocate(UUID assessmentId, UUID sessionId,
                                                      CandidateAllocationRequest request) {
        Assessment assessment = assessmentService.lockAssessment(
                assessmentId, AssessmentAccessService.CANDIDATE_PERMISSION);
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        AssessmentSession session = requireSession(sessionId, version.getId());
        accessControl.requireVisibleSession(session, AssessmentAccessService.CANDIDATE_PERMISSION);

        if (request.classSectionIds() != null) {
            AssessmentAccessService.SectionScope scope =
                    accessControl.scope(AssessmentAccessService.CANDIDATE_PERMISSION);
            accessControl.requireAllVisibleSessionSections(session, scope);
            requireTargetSections(request.classSectionIds(), scope,
                    session.getSubject() == null ? null : session.getSubject().getId());
            replaceClasses(session, request.classSectionIds());
            sessionRepository.save(session);
        }
        boolean derive = Boolean.TRUE.equals(request.recreateClassDerived())
                || request.classSectionIds() != null;
        AssessmentAccessService.SectionScope candidateScope =
                accessControl.scope(AssessmentAccessService.CANDIDATE_PERMISSION);
        if (derive) {
            accessControl.requireAllVisibleSessionSections(session, candidateScope);
        }

        Map<UUID, AssessmentCandidate> byStudent = new LinkedHashMap<>();
        for (AssessmentCandidate candidate : candidateRepository.findBySessionId(sessionId)) {
            byStudent.put(candidate.getStudentProfile().getId(), candidate);
        }

        if (derive) {
            Set<UUID> derivedIds = new LinkedHashSet<>();
            for (AssessmentSessionClass link : session.getClassSections()) {
                for (StudentProfile student : studentProfileRepository
                        .findByCurrentClassSectionIdAndEnrollmentStatus(
                                link.getClassSection().getId(), EnrollmentStatus.ACTIVE)) {
                    derivedIds.add(student.getId());
                    AssessmentCandidate candidate = byStudent.get(student.getId());
                    if (candidate == null) {
                        candidate = candidateRepository.save(AssessmentCandidate.builder()
                                .session(session)
                                .studentProfile(student)
                                .source(CandidateSource.CLASS_DERIVED)
                                .included(true)
                                .build());
                        byStudent.put(student.getId(), candidate);
                    } else if (candidate.getSource() == CandidateSource.CLASS_DERIVED) {
                        candidate.setIncluded(true);
                    }
                }
            }
            for (AssessmentCandidate candidate : byStudent.values()) {
                if (candidate.getSource() == CandidateSource.CLASS_DERIVED
                        && !derivedIds.contains(candidate.getStudentProfile().getId())
                        && accessControl.isVisibleCandidate(candidate, candidateScope)) {
                    candidate.setIncluded(false);
                }
            }
        }

        if (request.addStudentProfileIds() != null) {
            for (UUID studentId : request.addStudentProfileIds().stream().distinct().toList()) {
                StudentProfile student = requireStudent(studentId, candidateScope, session);
                AssessmentCandidate candidate = byStudent.get(studentId);
                if (candidate == null) {
                    candidate = candidateRepository.save(AssessmentCandidate.builder()
                            .session(session)
                            .studentProfile(student)
                            .source(CandidateSource.INDIVIDUAL)
                            .included(true)
                            .build());
                    byStudent.put(studentId, candidate);
                } else {
                    candidate.setIncluded(true);
                    if (candidate.getSource() == CandidateSource.CLASS_DERIVED) {
                        candidate.setSource(CandidateSource.INDIVIDUAL);
                    }
                }
            }
        }

        if (request.excludeStudentProfileIds() != null) {
            for (UUID studentId : request.excludeStudentProfileIds().stream().distinct().toList()) {
                AssessmentCandidate candidate = byStudent.get(studentId);
                if (candidate != null) {
                    accessControl.requireVisibleCandidate(candidate, candidateScope);
                    candidate.setIncluded(false);
                }
            }
        }

        candidateRepository.saveAll(byStudent.values());
        candidateRepository.flush();

        long included = candidateRepository.countBySessionIdAndIncludedTrue(sessionId);
        validationService.assertCandidateCapacity(session, included);
        validationService.assertDraftValid(assessment, version);
        audit.record(access.currentActor(), "ALLOCATE_CANDIDATES", "ASSESSMENT_SESSION", sessionId,
                included + " candidates allocated to " + assessment.getName() + ".");
        return accessControl.visibleCandidates(
                        candidateRepository.findDetailedBySessionId(sessionId),
                        AssessmentAccessService.CANDIDATE_PERMISSION, session)
                .stream()
                .map(AssessmentCandidateService::toResponse).toList();
    }

    @Transactional
    public void remove(UUID assessmentId, UUID sessionId, UUID candidateId) {
        Assessment assessment = assessmentService.lockAssessment(
                assessmentId, AssessmentAccessService.CANDIDATE_PERMISSION);
        AssessmentVersion version = assessmentService.workingVersion(assessment);
        AssessmentSession session = requireSession(sessionId, version.getId());
        AssessmentCandidate candidate = candidateRepository.findById(candidateId)
                .filter(value -> value.getSession().getId().equals(session.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Candidate allocation not found."));
        accessControl.requireVisibleCandidate(candidate, AssessmentAccessService.CANDIDATE_PERMISSION);
        if (candidate.getSource() == CandidateSource.INDIVIDUAL) {
            candidateRepository.delete(candidate);
        } else {
            candidate.setIncluded(false);
            candidateRepository.save(candidate);
        }
        audit.record(access.currentActor(), "REMOVE_CANDIDATE", "ASSESSMENT_SESSION", sessionId,
                "Candidate allocation removed.");
    }

    private void replaceClasses(AssessmentSession session, List<UUID> classSectionIds) {
        if (session.getClassSections() == null) {
            session.setClassSections(new LinkedHashSet<>());
        }
        session.getClassSections().clear();
        if (session.getId() != null) {
            sessionRepository.saveAndFlush(session);
        }
        for (UUID id : classSectionIds.stream().distinct().toList()) {
            session.getClassSections().add(AssessmentSessionClass.builder()
                    .session(session)
                    .classSection(access.classSection(id))
                    .build());
        }
    }

    private StudentProfile requireStudent(
            UUID studentId, AssessmentAccessService.SectionScope scope, AssessmentSession session) {
        StudentProfile student = studentProfileRepository.findByIdAndBranchId(
                        studentId, access.branchId())
                .orElseThrow(() -> new ResourceNotFoundException("Student not found on this branch."));
        if (student.getOrganization() == null
                || !access.organizationId().equals(student.getOrganization().getId())
                || student.getEnrollmentStatus() != EnrollmentStatus.ACTIVE
                || Boolean.TRUE.equals(student.getIsArchived())
                || !scope.allows(student.getCurrentClassSection() == null
                        ? null : student.getCurrentClassSection().getId(),
                        session.getSubject() == null ? null : session.getSubject().getId())) {
            throw new ResourceNotFoundException(
                    "Student is not eligible or not found on this branch.");
        }
        if (student.getCurrentClassSection() == null
                || student.getCurrentClassSection().getAcademicSession() == null
                || session.getVersion() == null
                || session.getVersion().getAssessment() == null
                || session.getVersion().getAssessment().getAcademicSession() == null
                || !student.getCurrentClassSection().getAcademicSession().getId()
                    .equals(session.getVersion().getAssessment().getAcademicSession().getId())) {
            throw new ResourceNotFoundException(
                    "Student is not enrolled in the assessment academic session.");
        }
        boolean assignedToSession = session.getClassSections() != null
                && session.getClassSections().stream()
                    .anyMatch(link -> link.getClassSection() != null
                        && link.getClassSection().getId()
                            .equals(student.getCurrentClassSection().getId()));
        if (!assignedToSession) {
            throw new ResourceNotFoundException(
                    "Student's class section is not assigned to this assessment session.");
        }
        return student;
    }

    private void requireTargetSections(
            List<UUID> sectionIds,
            AssessmentAccessService.SectionScope scope,
            UUID subjectId) {
        if (sectionIds == null || sectionIds.isEmpty()) {
            return;
        }
        if (sectionIds.stream().distinct().anyMatch(sectionId -> !scope.allows(sectionId, subjectId))) {
            throw new ResourceNotFoundException("Class section not found on this branch.");
        }
    }

    private AssessmentSession requireSession(UUID sessionId, UUID versionId) {
        return sessionRepository.findByIdAndVersionId(sessionId, versionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Assessment session not found in the current draft."));
    }

    static AssessmentCandidateResponse toResponse(AssessmentCandidate candidate) {
        return new AssessmentCandidateResponse(
                candidate.getId(),
                candidate.getStudentProfile().getId(),
                candidate.getStudentProfile().getAdmissionNumber(),
                candidate.getStudentProfile().getFirstName(),
                candidate.getStudentProfile().getLastName(),
                candidate.getSource().name(),
                candidate.getIncluded());
    }
}
