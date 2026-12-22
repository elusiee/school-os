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
@Table(name = "assessment_incidents")
@Getter
@Setter
@NoArgsConstructor
public class AssessmentIncident {
    @Id
    @UuidGenerator
    private UUID id;
    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;
    @Column(name = "branch_id", nullable = false)
    private UUID branchId;
    @Column(name = "session_id", nullable = false)
    private UUID sessionId;
    @Column(name = "candidate_id")
    private UUID candidateId;
    @Column(name = "attempt_id")
    private UUID attemptId;
    @Enumerated(EnumType.STRING)
    @Column(name = "incident_type", nullable = false, length = 32)
    private AssessmentIncidentType incidentType;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AssessmentIncidentStatus status = AssessmentIncidentStatus.OPEN;
    @Column(name = "observed_facts", columnDefinition = "text", nullable = false)
    private String observedFacts;
    @Column(columnDefinition = "text")
    private String allegation;
    @Column(columnDefinition = "text")
    private String outcome;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "restricted_evidence_asset_ids", columnDefinition = "jsonb", nullable = false)
    private String restrictedEvidenceAssetIds = "[]";
    @Column(name = "reported_by")
    private UUID reportedBy;
    @Column(name = "reported_by_device_id")
    private UUID reportedByDeviceId;
    @Column(name = "computer_id")
    private UUID computerId;
    @Column(name = "source_attempt_event_id")
    private UUID sourceAttemptEventId;
    @Column(name = "resolved_by")
    private UUID resolvedBy;
    @Column(name = "occurred_at", nullable = false)
    private OffsetDateTime occurredAt;
    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;
    @CreationTimestamp
    @Column(name = "created_at", updatable = false, nullable = false)
    private OffsetDateTime createdAt;
}
