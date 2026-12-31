package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_welfare_cases")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelWelfareCase {
    public enum Severity { LOW, MEDIUM, HIGH, CRITICAL }
    public enum Status { OPEN, UNDER_REVIEW, ACTION_TAKEN, CLOSED }

    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "case_reference", nullable = false, length = 40, updatable = false) private String caseReference;
    @Column(name = "student_profile_id") private UUID studentProfileId;
    @Column(name = "building_id") private UUID buildingId;
    @Column(name = "room_id") private UUID roomId;
    @Column(name = "case_type", nullable = false, length = 40) private String caseType;
    @Enumerated(EnumType.STRING) @Column(name = "severity", nullable = false, length = 16) @Builder.Default private Severity severity = Severity.MEDIUM;
    @Enumerated(EnumType.STRING) @Column(name = "status", nullable = false, length = 24) @Builder.Default private Status status = Status.OPEN;
    @Column(name = "occurred_at", nullable = false) private Instant occurredAt;
    @Column(name = "location_detail", length = 200) private String locationDetail;
    @Column(name = "summary", nullable = false, length = 200) private String summary;
    @Column(name = "narrative", nullable = false, columnDefinition = "TEXT") private String narrative;
    @Column(name = "actions_taken", columnDefinition = "TEXT") private String actionsTaken;
    @Column(name = "follow_up_plan", columnDefinition = "TEXT") private String followUpPlan;
    @Column(name = "assigned_to") private UUID assignedTo;
    @Column(name = "created_by", nullable = false, updatable = false) private UUID createdBy;
    @Column(name = "updated_by") private UUID updatedBy;
    @Column(name = "closed_by") private UUID closedBy;
    @Column(name = "closed_at") private Instant closedAt;
    @Column(name = "retention_until") private Instant retentionUntil;
    @Version @Column(name = "version", nullable = false) @Builder.Default private Long version = 0L;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (occurredAt == null) occurredAt = now;
        if (severity == null) severity = Severity.MEDIUM;
        if (status == null) status = Status.OPEN;
        if (version == null) version = 0L;
    }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
}
