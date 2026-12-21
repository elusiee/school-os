package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "assessment_session_change_history")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentSessionChangeHistory {

    @Id
    @UuidGenerator
    @GeneratedValue
    private UUID id;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "previous_status", nullable = false, updatable = false, length = 20)
    private String previousStatus;

    @Column(name = "new_status", nullable = false, updatable = false, length = 20)
    private String newStatus;

    @Column(name = "previous_date", nullable = false, updatable = false)
    private LocalDate previousDate;

    @Column(name = "previous_start_time", nullable = false, updatable = false)
    private LocalTime previousStartTime;

    @Column(name = "previous_end_time", nullable = false, updatable = false)
    private LocalTime previousEndTime;

    @Column(name = "new_date", nullable = false, updatable = false)
    private LocalDate newDate;

    @Column(name = "new_start_time", nullable = false, updatable = false)
    private LocalTime newStartTime;

    @Column(name = "new_end_time", nullable = false, updatable = false)
    private LocalTime newEndTime;

    @Column(nullable = false, updatable = false, columnDefinition = "text")
    private String reason;

    @Column(name = "changed_by", nullable = false, updatable = false)
    private UUID changedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
