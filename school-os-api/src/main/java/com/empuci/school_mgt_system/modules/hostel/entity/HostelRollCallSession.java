package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "hostel_roll_call_sessions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelRollCallSession {
    public enum SessionType { MORNING, AFTERNOON, EVENING, NIGHT, WEEKEND, CUSTOM }
    public enum Status { OPEN, CLOSED }

    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "building_id", nullable = false, updatable = false) private UUID buildingId;
    @Enumerated(EnumType.STRING) @Column(name = "session_type", nullable = false, length = 24) private SessionType sessionType;
    @Column(name = "session_date", nullable = false) private LocalDate sessionDate;
    @Column(name = "scheduled_start") private LocalTime scheduledStart;
    @Column(name = "scheduled_end") private LocalTime scheduledEnd;
    @Enumerated(EnumType.STRING) @Column(name = "status", nullable = false, length = 16) @Builder.Default private Status status = Status.OPEN;
    @Column(name = "opened_by", nullable = false, updatable = false) private UUID openedBy;
    @Column(name = "opened_at", nullable = false, updatable = false) private Instant openedAt;
    @Column(name = "closed_by") private UUID closedBy;
    @Column(name = "closed_at") private Instant closedAt;
    @Column(name = "notes", length = 500) private String notes;
    @Version @Column(name = "version", nullable = false) @Builder.Default private Long version = 0L;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() {
        Instant now = Instant.now();
        if (openedAt == null) openedAt = now;
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (status == null) status = Status.OPEN;
        if (version == null) version = 0L;
    }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
}
