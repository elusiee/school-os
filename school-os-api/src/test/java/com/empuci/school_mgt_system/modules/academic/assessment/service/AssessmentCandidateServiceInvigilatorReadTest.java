package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.Assessment;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentCandidate;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSession;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentSessionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersion;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentVersionStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.CandidateSource;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentCandidateRepository;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentSessionRepository;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.audit.service.AuditService;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.student.entity.StudentProfile;
import com.empuci.school_mgt_system.modules.student.repository.StudentProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssessmentCandidateServiceInvigilatorReadTest {

    @Mock private AssessmentService assessmentService;
    @Mock private AssessmentSessionRepository sessionRepository;
    @Mock private AssessmentCandidateRepository candidateRepository;
    @Mock private com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentVersionRepository versionRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private AssessmentValidationService validationService;
    @Mock private ScheduleAccessService access;
    @Mock private AuditService audit;
    @Mock private AssessmentAccessService accessControl;
    @Mock private AssessmentInvigilatorAssignmentAccessService invigilatorAccess;
    @InjectMocks private AssessmentCandidateService service;

    @Test
    void assignedInvigilatorCanListOnlyIncludedCandidatesFromTheirAssignedSession() {
        UUID assessmentId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        User actor = new User();
        actor.setId(actorId);
        Assessment assessment = new Assessment();
        assessment.setId(assessmentId);
        assessment.setIsActive(true);
        AssessmentVersion version = new AssessmentVersion();
        version.setAssessment(assessment);
        version.setStatus(AssessmentVersionStatus.PUBLISHED);
        AssessmentSession session = new AssessmentSession();
        session.setId(sessionId);
        session.setVersion(version);
        session.setStatus(AssessmentSessionStatus.SCHEDULED);

        AssessmentCandidate included = candidate(true, "STU-1");
        AssessmentCandidate excluded = candidate(false, "STU-2");
        when(access.currentActor()).thenReturn(actor);
        when(invigilatorAccess.requireAssignedSession(assessmentId, sessionId, actor))
                .thenReturn(session);
        when(candidateRepository.findDetailedBySessionId(sessionId))
                .thenReturn(List.of(included, excluded));

        var result = service.listForAssignedInvigilator(assessmentId, sessionId);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().admissionNumber()).isEqualTo("STU-1");
        verify(candidateRepository).findDetailedBySessionId(sessionId);
    }

    private static AssessmentCandidate candidate(boolean included, String admissionNumber) {
        StudentProfile student = new StudentProfile();
        student.setId(UUID.randomUUID());
        student.setAdmissionNumber(admissionNumber);
        student.setFirstName("Candidate");
        student.setLastName(admissionNumber);
        return AssessmentCandidate.builder()
                .id(UUID.randomUUID())
                .studentProfile(student)
                .source(CandidateSource.CLASS_DERIVED)
                .included(included)
                .build();
    }
}
