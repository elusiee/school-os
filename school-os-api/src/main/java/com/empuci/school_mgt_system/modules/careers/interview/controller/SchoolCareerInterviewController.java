package com.empuci.school_mgt_system.modules.careers.interview.controller;

import com.empuci.school_mgt_system.modules.careers.interview.dto.*;
import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterview;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewInterviewerRepository;
import com.empuci.school_mgt_system.modules.careers.interview.repository.CareerInterviewStatusHistoryRepository;
import com.empuci.school_mgt_system.modules.careers.interview.service.CareerInterviewService;
import com.empuci.school_mgt_system.modules.subscriptionbilling.security.RequiresEntitlement;
import com.empuci.school_mgt_system.modules.subscriptionbilling.service.PlanEntitlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@RequiresEntitlement(code = PlanEntitlementService.RECRUITMENT, displayName = "recruitment and careers")
public class SchoolCareerInterviewController {

    private final CareerInterviewService service;
    private final CareerInterviewInterviewerRepository interviewerRepo;
    private final CareerInterviewStatusHistoryRepository historyRepo;

    public record InterviewerDto(UUID userId) {}
    public record StatusHistoryDto(UUID id, String fromStatus, String toStatus, UUID changedBy, String note, Instant changedAt) {}
    public record InterviewResponse(
            UUID id, UUID applicationId, String applicationCandidateName, String vacancyTitle,
            String mode, String status,
            Instant scheduledStartAt, Instant scheduledEndAt, String timezone,
            String location, String meetingUrl, String meetingDetails,
            String instructionsForCandidate, String internalNotes,
            Instant cancelledAt, String cancellationMessageForCandidate,
            Instant completedAt, String attendanceOutcome,
            Instant candidateConfirmedAt, Instant reminderSentAt,
            UUID supersededByInterviewId, UUID supersedesInterviewId,
            List<UUID> interviewerUserIds, List<StatusHistoryDto> history
    ) {
        public static InterviewResponse from(CareerInterview i, List<UUID> interviewerIds, List<com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterviewStatusHistory> hist) {
            String candName = null;
            String vacTitle = null;
            if (i.getApplication() != null && i.getApplication().getCandidate() != null) {
                var c = i.getApplication().getCandidate();
                candName = ((c.getFirstName() == null ? "" : c.getFirstName()) + " " + (c.getLastName() == null ? "" : c.getLastName())).trim();
                if (candName.isEmpty()) candName = c.getEmailNormalized();
            }
            if (i.getApplication() != null && i.getApplication().getVacancy() != null) {
                vacTitle = i.getApplication().getVacancy().getTitle();
            }
            return new InterviewResponse(
                    i.getId(), i.getApplication().getId(), candName, vacTitle,
                    i.getMode().name(), i.getStatus().name(),
                    i.getScheduledStartAt(), i.getScheduledEndAt(), i.getTimezone(),
                    i.getLocation(), i.getMeetingUrl(), i.getMeetingDetails(),
                    i.getInstructionsForCandidate(), i.getInternalNotes(),
                    i.getCancelledAt(), i.getCancellationMessageForCandidate(),
                    i.getCompletedAt(), i.getAttendanceOutcome() == null ? null : i.getAttendanceOutcome().name(),
                    i.getCandidateConfirmedAt(), i.getReminderSentAt(),
                    i.getSupersededByInterviewId(), i.getSupersedesInterviewId(),
                    interviewerIds,
                    hist.stream().map(h -> new StatusHistoryDto(h.getId(), h.getFromStatus(), h.getToStatus(), h.getChangedBy(), h.getNote(), h.getChangedAt())).toList()
            );
        }
    }

    @GetMapping("/careers/recruitment/applications/{applicationId}/interviews")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_VIEW') or @authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_ASSIGNED_VIEW') or @authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_MANAGE')")
    public ResponseEntity<List<InterviewResponse>> listForApplication(@PathVariable UUID applicationId) {
        List<CareerInterview> list = service.listForApplication(applicationId);
        return ResponseEntity.ok(list.stream().map(i -> InterviewResponse.from(i,
                interviewerRepo.findByInterviewId(i.getId()).stream().map(x -> x.getUserId()).toList(),
                historyRepo.findByInterviewIdOrderByChangedAtDesc(i.getId()))).toList());
    }

    @PostMapping("/careers/recruitment/applications/{applicationId}/interviews")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_MANAGE')")
    public ResponseEntity<InterviewResponse> create(@PathVariable UUID applicationId, @Valid @RequestBody InterviewCreateRequest req) {
        CareerInterview i = service.create(applicationId, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(InterviewResponse.from(i,
                interviewerRepo.findByInterviewId(i.getId()).stream().map(x -> x.getUserId()).toList(),
                historyRepo.findByInterviewIdOrderByChangedAtDesc(i.getId())));
    }

    @GetMapping("/careers/recruitment/interviews")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_VIEW') or @authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_ASSIGNED_VIEW') or @authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_MANAGE')")
    public ResponseEntity<List<InterviewResponse>> listSchool(@RequestParam(required = false) String from,
                                                             @RequestParam(required = false) String to) {
        Instant f = from != null ? Instant.parse(from) : Instant.now().minus(30, ChronoUnit.DAYS);
        Instant t = to != null ? Instant.parse(to) : Instant.now().plus(90, ChronoUnit.DAYS);
        List<CareerInterview> list = service.listSchoolInterviews(f, t);
        return ResponseEntity.ok(list.stream().map(i -> InterviewResponse.from(i,
                interviewerRepo.findByInterviewId(i.getId()).stream().map(x -> x.getUserId()).toList(),
                historyRepo.findByInterviewIdOrderByChangedAtDesc(i.getId()))).toList());
    }

    @GetMapping("/careers/recruitment/interviews/{interviewId}")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_VIEW') or @authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_ASSIGNED_VIEW') or @authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_MANAGE')")
    public ResponseEntity<InterviewResponse> get(@PathVariable UUID interviewId) {
        CareerInterview i = service.get(interviewId);
        return ResponseEntity.ok(InterviewResponse.from(i,
                interviewerRepo.findByInterviewId(i.getId()).stream().map(x -> x.getUserId()).toList(),
                historyRepo.findByInterviewIdOrderByChangedAtDesc(i.getId())));
    }

    @PostMapping("/careers/recruitment/interviews/{interviewId}/send-invitation")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_MANAGE')")
    public ResponseEntity<InterviewResponse> sendInvitation(@PathVariable UUID interviewId) {
        CareerInterview i = service.scheduleSendInvitation(interviewId);
        return ResponseEntity.ok(InterviewResponse.from(i,
                interviewerRepo.findByInterviewId(i.getId()).stream().map(x -> x.getUserId()).toList(),
                historyRepo.findByInterviewIdOrderByChangedAtDesc(i.getId())));
    }

    @PostMapping("/careers/recruitment/interviews/{interviewId}/reschedule")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_MANAGE')")
    public ResponseEntity<InterviewResponse> reschedule(@PathVariable UUID interviewId, @Valid @RequestBody InterviewRescheduleRequest req) {
        CareerInterview i = service.reschedule(interviewId, req);
        return ResponseEntity.ok(InterviewResponse.from(i,
                interviewerRepo.findByInterviewId(i.getId()).stream().map(x -> x.getUserId()).toList(),
                historyRepo.findByInterviewIdOrderByChangedAtDesc(i.getId())));
    }

    @PostMapping("/careers/recruitment/interviews/{interviewId}/cancel")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_MANAGE')")
    public ResponseEntity<InterviewResponse> cancel(@PathVariable UUID interviewId, @RequestBody(required = false) InterviewCancelRequest req) {
        InterviewCancelRequest body = req == null ? new InterviewCancelRequest(null, null) : req;
        CareerInterview i = service.cancel(interviewId, body);
        return ResponseEntity.ok(InterviewResponse.from(i,
                interviewerRepo.findByInterviewId(i.getId()).stream().map(x -> x.getUserId()).toList(),
                historyRepo.findByInterviewIdOrderByChangedAtDesc(i.getId())));
    }

    @PostMapping("/careers/recruitment/interviews/{interviewId}/complete")
    @PreAuthorize("@authorizationEvaluator.hasPermission(authentication, 'CAREER_INTERVIEW_MANAGE')")
    public ResponseEntity<InterviewResponse> complete(@PathVariable UUID interviewId, @Valid @RequestBody InterviewCompleteRequest req) {
        CareerInterview i = service.complete(interviewId, req);
        return ResponseEntity.ok(InterviewResponse.from(i,
                interviewerRepo.findByInterviewId(i.getId()).stream().map(x -> x.getUserId()).toList(),
                historyRepo.findByInterviewIdOrderByChangedAtDesc(i.getId())));
    }
}
