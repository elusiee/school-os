package com.empuci.school_mgt_system.modules.careers.interview.service;

import com.empuci.school_mgt_system.common.notification.NotificationService;
import com.empuci.school_mgt_system.common.notification.dto.EmailContext;
import com.empuci.school_mgt_system.common.notification.model.NotificationModel;
import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterview;
import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterviewStatus;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class CareerInterviewReminderScheduler {

    private final CareerInterviewRepository interviewRepository;
    private final NotificationService notificationService;

    @Scheduled(fixedDelayString = "${app.careers.interview.reminder.poll-ms:300000}")
    @Transactional
    public void sendDueReminders() {
        Instant now = Instant.now();
        Instant from = now.plus(23, ChronoUnit.HOURS);
        Instant to = now.plus(25, ChronoUnit.HOURS);
        // Lease timeout: reclaim CLAIMED rows older than this (configurable via property, default 10 minutes).
        long claimTimeoutMinutes = Long.parseLong(System.getProperty("app.careers.interview.reminder.claim-timeout-minutes",
                System.getenv().getOrDefault("APP_CAREERS_INTERVIEW_REMINDER_CLAIM_TIMEOUT_MINUTES", "10")));
        Instant claimedBefore = now.minus(claimTimeoutMinutes, ChronoUnit.MINUTES);
        List<String> statuses = List.of(
                CareerInterviewStatus.SCHEDULED.name(),
                CareerInterviewStatus.INVITATION_SENT.name(),
                CareerInterviewStatus.CONFIRMED.name());
        List<CareerInterview> claimed = interviewRepository.claimDueForReminder(statuses, from, to, claimedBefore);
        for (CareerInterview i : claimed) {
            try {
                if (i.getScheduledStartAt() != null && i.getScheduledStartAt().isBefore(now)) {
                    i.setReminderStatus("FAILED_RETRYABLE");
                    i.setReminderFailedAt(Instant.now());
                    i.setReminderLastError("Interview start time already passed");
                    i.setReminderClaimToken(null);
                    interviewRepository.save(i);
                    continue;
                }
                if (i.getStatus() == CareerInterviewStatus.CANCELLED || i.getStatus() == CareerInterviewStatus.RESCHEDULED
                        || i.getStatus() == CareerInterviewStatus.COMPLETED || i.getStatus() == CareerInterviewStatus.CANDIDATE_ABSENT
                        || i.getStatus() == CareerInterviewStatus.INTERVIEWER_ABSENT || i.getSupersededByInterviewId() != null) {
                    i.setReminderStatus("FAILED_RETRYABLE");
                    i.setReminderFailedAt(Instant.now());
                    i.setReminderLastError("Interview no longer eligible for reminder");
                    i.setReminderClaimToken(null);
                    interviewRepository.save(i);
                    continue;
                }
                if (i.getApplication() == null || i.getApplication().getCandidate() == null || i.getApplication().getCandidate().getEmailNormalized() == null
                        || i.getApplication().getCandidate().getEmailNormalized().isBlank()) {
                    i.setReminderStatus("FAILED_PERMANENT");
                    i.setReminderFailedAt(Instant.now());
                    i.setReminderLastError("Missing candidate email");
                    i.setReminderClaimToken(null);
                    interviewRepository.save(i);
                    continue;
                }
                String claimToken = UUID.randomUUID().toString();
                i.setReminderStatus("CLAIMED");
                i.setReminderClaimedAt(Instant.now());
                i.setReminderClaimToken(claimToken);
                i.setReminderAttemptCount((i.getReminderAttemptCount() == null ? 0 : i.getReminderAttemptCount()) + 1);
                interviewRepository.saveAndFlush(i);

                Map<String, Object> vars = new HashMap<>();
                String fn = i.getApplication().getCandidate().getFirstName() == null ? "" : i.getApplication().getCandidate().getFirstName();
                String ln = i.getApplication().getCandidate().getLastName() == null ? "" : i.getApplication().getCandidate().getLastName();
                vars.put("candidateName", (fn + " " + ln).trim().isEmpty() ? "Candidate" : (fn + " " + ln).trim());
                vars.put("vacancyTitle", i.getApplication().getVacancy() != null ? i.getApplication().getVacancy().getTitle() : "Vacancy");
                vars.put("schoolName", i.getApplication().getOrganization() != null ? i.getApplication().getOrganization().getName() : "School");
                vars.put("mode", i.getMode() != null ? i.getMode().name() : "");
                vars.put("dateTimeLabel", i.getScheduledStartAt().toString() + " - " + i.getScheduledEndAt().toString());
                vars.put("timezone", i.getTimezone());
                vars.put("location", i.getLocation());
                vars.put("meetingUrl", i.getMeetingUrl());
                // DISPATCHED = handed to async sender (NotificationService); not proof of external delivery.
                notificationService.sendEmailNotificationForOrganization(
                        new NotificationModel(i.getApplication().getCandidate().getEmailNormalized(), EmailContext.CAREER_INTERVIEW_REMINDER, null, vars),
                        i.getOrganization().getId());
                // Ownership check: if claim token changed (stale worker), do not overwrite state.
                CareerInterview reloaded = interviewRepository.findById(i.getId()).orElse(i);
                if (reloaded.getReminderClaimToken() == null || !reloaded.getReminderClaimToken().equals(claimToken)) {
                    log.warn("Skipping reminder state update for interview {} due to claim token mismatch (stale worker)", i.getId());
                    continue;
                }
                reloaded.setReminderStatus("DISPATCHED");
                reloaded.setReminderDispatchedAt(Instant.now());
                reloaded.setReminderSentAt(Instant.now());
                reloaded.setReminderLastError(null);
                interviewRepository.save(reloaded);
            } catch (Exception e) {
                log.error("Failed to dispatch interview reminder for interview {}", i.getId(), e);
                try {
                    CareerInterview reloaded = interviewRepository.findById(i.getId()).orElse(i);
                    reloaded.setReminderStatus("FAILED_RETRYABLE");
                    reloaded.setReminderFailedAt(Instant.now());
                    reloaded.setReminderLastError(e.getMessage() != null && e.getMessage().length() > 500 ? e.getMessage().substring(0, 500) : e.getMessage());
                    reloaded.setReminderClaimToken(null);
                    interviewRepository.save(reloaded);
                } catch (Exception ignored) {
                    log.error("Failed to persist reminder failure state for interview {}", i.getId(), ignored);
                }
            }
        }
    }
}
