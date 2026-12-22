package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttempt;
import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentAttemptRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssessmentAttemptDeadlineSchedulerTest {

    @Mock private AssessmentAttemptRepository attemptRepository;
    @Mock private AssessmentAttemptService attemptService;

    @Test
    void submitsOnlyTheExpiredAttemptsReturnedByTheBoundedRepositoryQuery() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        AssessmentAttempt first = mock(AssessmentAttempt.class);
        AssessmentAttempt second = mock(AssessmentAttempt.class);
        when(first.getId()).thenReturn(firstId);
        when(second.getId()).thenReturn(secondId);
        when(attemptRepository.findTop100ByStatusAndDeadlineAtLessThanEqualOrderByDeadlineAtAsc(
                eq(AssessmentAttemptStatus.IN_PROGRESS), any(OffsetDateTime.class)))
                .thenReturn(List.of(first, second));

        new AssessmentAttemptDeadlineScheduler(attemptRepository, attemptService).submitExpiredAttempts();

        verify(attemptService).autoSubmitExpired(firstId);
        verify(attemptService).autoSubmitExpired(secondId);
        verify(attemptRepository).findTop100ByStatusAndDeadlineAtLessThanEqualOrderByDeadlineAtAsc(
                eq(AssessmentAttemptStatus.IN_PROGRESS), any(OffsetDateTime.class));
    }
}
