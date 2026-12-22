package com.empuci.school_mgt_system.modules.academic.assessment.service;

import com.empuci.school_mgt_system.modules.academic.assessment.entity.AssessmentAttemptStatus;
import com.empuci.school_mgt_system.modules.academic.assessment.repository.AssessmentAttemptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
public class AssessmentAttemptDeadlineScheduler {

    private final AssessmentAttemptRepository attemptRepository;
    private final AssessmentAttemptService attemptService;

    @Scheduled(fixedDelayString = "${app.assessment.attempt-deadline-poll-ms:15000}")
    public void submitExpiredAttempts() {
        attemptRepository.findTop100ByStatusAndDeadlineAtLessThanEqualOrderByDeadlineAtAsc(
                        AssessmentAttemptStatus.IN_PROGRESS, OffsetDateTime.now())
                .forEach(attempt -> attemptService.autoSubmitExpired(attempt.getId()));
    }
}
