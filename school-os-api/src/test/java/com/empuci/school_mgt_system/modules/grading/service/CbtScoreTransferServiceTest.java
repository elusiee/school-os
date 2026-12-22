package com.empuci.school_mgt_system.modules.grading.service;

import com.empuci.school_mgt_system.common.exception.ConflictException;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.*;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.*;
import com.empuci.school_mgt_system.modules.academic.scheduling.service.ScheduleAccessService;
import com.empuci.school_mgt_system.modules.grading.repository.AssessmentConfigRepository;
import com.empuci.school_mgt_system.modules.grading.repository.StudentScoreRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CbtScoreTransferServiceTest {

    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentAttemptResultRepository resultRepository;
    @Mock private AssessmentSessionClassRepository sessionClassRepository;
    @Mock private AssessmentCbtScoreTransferRepository transferRepository;
    @Mock private StudentScoreRepository scoreRepository;
    @Mock private AssessmentConfigRepository assessmentConfigRepository;
    @Mock private ScheduleAccessService access;

    private CbtScoreTransferService service;

    @BeforeEach
    void setUp() {
        service = new CbtScoreTransferService(
                attemptRepository, resultRepository, sessionClassRepository,
                transferRepository, scoreRepository, assessmentConfigRepository, access);
    }

    @Test
    void rejectsOfficialTransferFromPracticeAttempt() {
        UUID attemptId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = new Branch();
        branch.setId(branchId);
        branch.setOrganization(organization);
        User actor = new User();
        actor.setId(UUID.randomUUID());
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        attempt.setIsPractice(true);
        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(actor);
        when(attemptRepository.findByIdAndOrganizationIdAndBranchId(
                attemptId, organizationId, branchId)).thenReturn(Optional.of(attempt));

        assertThatThrownBy(() -> service.transfer(attemptId))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Practice attempts");
    }

    @Test
    void rejectsUnapprovedAttemptResultTransfer() {
        UUID attemptId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        UUID branchId = UUID.randomUUID();
        Organization organization = new Organization();
        organization.setId(organizationId);
        Branch branch = new Branch();
        branch.setId(branchId);
        branch.setOrganization(organization);
        User actor = new User();
        actor.setId(UUID.randomUUID());
        AssessmentAttempt attempt = new AssessmentAttempt();
        attempt.setStatus(AssessmentAttemptStatus.SUBMITTED);
        attempt.setIsPractice(false);
        AssessmentAttemptResult result = new AssessmentAttemptResult();
        result.setStatus(AssessmentAttemptResultStatus.DRAFT);
        when(access.organizationId()).thenReturn(organizationId);
        when(access.branchId()).thenReturn(branchId);
        when(access.currentActor()).thenReturn(actor);
        when(attemptRepository.findByIdAndOrganizationIdAndBranchId(
                attemptId, organizationId, branchId)).thenReturn(Optional.of(attempt));
        when(resultRepository.findByAttemptId(attemptId)).thenReturn(Optional.of(result));

        assertThatThrownBy(() -> service.transfer(attemptId))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("approved");
    }
}
