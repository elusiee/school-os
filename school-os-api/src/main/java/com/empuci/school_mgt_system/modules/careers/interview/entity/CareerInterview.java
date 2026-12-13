package com.empuci.school_mgt_system.modules.careers.interview.entity;

import com.empuci.school_mgt_system.modules.careers.application.entity.CareerApplication;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "career_interview")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CareerInterview {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private CareerApplication application;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id")
    private Branch branch;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CareerInterviewMode mode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    @Builder.Default
    private CareerInterviewStatus status = CareerInterviewStatus.DRAFT;

    @Column(name = "scheduled_start_at", nullable = false)
    private Instant scheduledStartAt;

    @Column(name = "scheduled_end_at", nullable = false)
    private Instant scheduledEndAt;

    @Column(nullable = false, length = 100)
    private String timezone;

    @Column(columnDefinition = "TEXT")
    private String location;

    @Column(name = "meeting_url", columnDefinition = "TEXT")
    private String meetingUrl;

    @Column(name = "meeting_details", columnDefinition = "TEXT")
    private String meetingDetails;

    @Column(name = "instructions_for_candidate", columnDefinition = "TEXT")
    private String instructionsForCandidate;

    @Column(name = "internal_notes", columnDefinition = "TEXT")
    private String internalNotes;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason_internal", columnDefinition = "TEXT")
    private String cancellationReasonInternal;

    @Column(name = "cancellation_message_for_candidate", columnDefinition = "TEXT")
    private String cancellationMessageForCandidate;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "attendance_outcome", length = 40)
    private CareerInterviewAttendanceOutcome attendanceOutcome;

    @Column(name = "candidate_confirmed_at")
    private Instant candidateConfirmedAt;

    @Column(name = "reminder_scheduled_at")
    private Instant reminderScheduledAt;

    @Column(name = "reminder_sent_at")
    private Instant reminderSentAt;

    @Column(name = "reminder_status", length = 20)
    private String reminderStatus; // NOT_SENT, CLAIMED, DISPATCHED, FAILED_RETRYABLE

    @Column(name = "reminder_claimed_at")
    private Instant reminderClaimedAt;

    @Column(name = "reminder_claim_token", length = 64)
    private String reminderClaimToken;

    @Column(name = "reminder_dispatched_at")
    private Instant reminderDispatchedAt;

    @Column(name = "reminder_failed_at")
    private Instant reminderFailedAt;

    @Column(name = "reminder_last_error", columnDefinition = "TEXT")
    private String reminderLastError;

    @Column(name = "reminder_attempt_count", nullable = false)
    @Builder.Default
    private Integer reminderAttemptCount = 0;

    @Column(name = "superseded_by_interview_id")
    private UUID supersededByInterviewId;

    @Column(name = "supersedes_interview_id")
    private UUID supersedesInterviewId;

    @Column(name = "evaluation_template_version_id")
    private UUID evaluationTemplateVersionId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
