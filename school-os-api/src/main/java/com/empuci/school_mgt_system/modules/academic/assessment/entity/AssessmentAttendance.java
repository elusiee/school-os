package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "assessment_attendance")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentAttendance {
    @Id
    @UuidGenerator
    private UUID id;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "branch_id", nullable = false)
    private UUID branchId;
    @Column(name = "session_id", nullable = false)
    private UUID sessionId;
    @Column(name = "candidate_id", nullable = false)
    private UUID candidateId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private AssessmentAttendanceStatus status;
    @Column(name = "occurred_at", nullable = false)
    private OffsetDateTime occurredAt;
    @Column(name = "recorded_by", nullable = false)
    private UUID recordedBy;
    @Column(columnDefinition = "text")
    private String explanation;
    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    private OffsetDateTime createdAt;
}
