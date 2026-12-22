package com.empuci.school_mgt_system.modules.academic.assessment.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "assessment_attempt_events")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentAttemptEvent {
    @Id
    @UuidGenerator
    private UUID id;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "branch_id", nullable = false)
    private UUID branchId;
    @Column(name = "attempt_id", nullable = false)
    private UUID attemptId;
    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details_json", nullable = false, columnDefinition = "jsonb")
    private String detailsJson = "{}";
    @CreationTimestamp
    @Column(name = "occurred_at", updatable = false, nullable = false)
    private OffsetDateTime occurredAt;
}
