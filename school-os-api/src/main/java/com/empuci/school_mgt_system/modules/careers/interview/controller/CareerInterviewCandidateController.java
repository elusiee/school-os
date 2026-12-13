package com.empuci.school_mgt_system.modules.careers.interview.controller;

import com.empuci.school_mgt_system.modules.careers.candidate.security.CareerCandidatePrincipal;
import com.empuci.school_mgt_system.modules.careers.interview.entity.CareerInterview;
import com.empuci.school_mgt_system.modules.careers.interview.service.CareerInterviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/careers/me/interviews")
@RequiredArgsConstructor
public class CareerInterviewCandidateController {

    private final CareerInterviewService service;

    public record CandidateInterviewResponse(
            UUID id, UUID applicationId, String vacancyTitle, String schoolName,
            String mode, String status, String friendlyStatus,
            Instant scheduledStartAt, Instant scheduledEndAt, String timezone,
            String location, String meetingUrl, String meetingDetails,
            String instructionsForCandidate, Instant candidateConfirmedAt
    ) {
        public static CandidateInterviewResponse from(CareerInterview i) {
            String friendly = switch (i.getStatus()) {
                case DRAFT -> "Draft";
                case SCHEDULED -> "Scheduled";
                case INVITATION_SENT -> "Invitation sent";
                case CONFIRMED -> "Confirmed";
                case RESCHEDULED -> "Rescheduled";
                case CANCELLED -> "Cancelled";
                case COMPLETED -> "Completed";
                case CANDIDATE_ABSENT -> "Marked absent";
                case INTERVIEWER_ABSENT -> "Interviewer absent";
            };
            return new CandidateInterviewResponse(
                    i.getId(),
                    i.getApplication() != null ? i.getApplication().getId() : null,
                    i.getApplication() != null && i.getApplication().getVacancy() != null ? i.getApplication().getVacancy().getTitle() : null,
                    i.getApplication() != null && i.getApplication().getOrganization() != null ? i.getApplication().getOrganization().getName() : null,
                    i.getMode().name(), i.getStatus().name(), friendly,
                    i.getScheduledStartAt(), i.getScheduledEndAt(), i.getTimezone(),
                    i.getLocation(), i.getMeetingUrl(), i.getMeetingDetails(),
                    i.getInstructionsForCandidate(), i.getCandidateConfirmedAt()
            );
        }
    }

    @GetMapping
    public ResponseEntity<List<CandidateInterviewResponse>> list(@AuthenticationPrincipal CareerCandidatePrincipal principal) {
        if (principal == null) return ResponseEntity.status(401).build();
        List<CareerInterview> list = service.listForCandidateByPrincipal(principal.candidateId());
        return ResponseEntity.ok(list.stream().map(CandidateInterviewResponse::from).toList());
    }

    @GetMapping("/{interviewId}")
    public ResponseEntity<CandidateInterviewResponse> get(@PathVariable UUID interviewId, @AuthenticationPrincipal CareerCandidatePrincipal principal) {
        if (principal == null) return ResponseEntity.status(401).build();
        try {
            var i = service.getForCandidate(interviewId, principal.candidateId());
            return ResponseEntity.ok(CandidateInterviewResponse.from(i));
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/{interviewId}/confirm")
    public ResponseEntity<CandidateInterviewResponse> confirm(@PathVariable UUID interviewId, @AuthenticationPrincipal CareerCandidatePrincipal principal) {
        if (principal == null) return ResponseEntity.status(401).build();
        try {
            var i = service.candidateConfirm(interviewId, principal.candidateId());
            return ResponseEntity.ok(CandidateInterviewResponse.from(i));
        } catch (Exception e) {
            throw e;
        }
    }
}
