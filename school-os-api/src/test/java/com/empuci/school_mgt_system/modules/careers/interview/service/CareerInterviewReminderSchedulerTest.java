package com.empuci.school_mgt_system.modules.careers.interview.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.careers.candidate.entity.CareerCandidateAccount;
import com.empuci.school_mgt_system.modules.careers.interview.entity.*;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewRepository;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CareerInterviewReminderSchedulerTest {

    @Mock CareerInterviewRepository interviewRepository;
    @Mock NotificationService notificationService;

    CareerInterviewReminderScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new CareerInterviewReminderScheduler(interviewRepository, notificationService);
    }

    private CareerInterview makeInterview(CareerInterviewStatus status, UUID supersededBy) {
        Organization org = Organization.builder().id(UUID.randomUUID()).name("S").build();
        CareerCandidateAccount cand = CareerCandidateAccount.builder()
                .id(UUID.randomUUID()).emailNormalized("c@x.com").firstName("A").lastName("B")
                .passwordHash("h").active(true).build();
        CareerApplication app = CareerApplication.builder()
                .id(UUID.randomUUID()).organization(org).candidate(cand).build();
        return CareerInterview.builder()
                .id(UUID.randomUUID()).application(app).organization(org).branch(null)
                .mode(CareerInterviewMode.ONLINE).status(status)
                .scheduledStartAt(Instant.now().plusSeconds(86400))
                .scheduledEndAt(Instant.now().plusSeconds(90000))
                .timezone("UTC")
                .supersededByInterviewId(supersededBy)
                .build();
    }

    @Test
    void cancelledCompletedSupersededAreNotDispatched() {
        CareerInterview cancelled = makeInterview(CareerInterviewStatus.CANCELLED, null);
        CareerInterview completed = makeInterview(CareerInterviewStatus.COMPLETED, null);
        CareerInterview superseded = makeInterview(CareerInterviewStatus.SCHEDULED, UUID.randomUUID());
        when(interviewRepository.claimDueForReminder(anyList(), any(), any(), any()))
                .thenReturn(List.of(cancelled, completed, superseded));

        scheduler.sendDueReminders();

        verify(notificationService, never()).sendEmailNotificationForOrganization(any(), any());
        verify(interviewRepository, atLeastOnce()).save(any(CareerInterview.class));
    }
}
