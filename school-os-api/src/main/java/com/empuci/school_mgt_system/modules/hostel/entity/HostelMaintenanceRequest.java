package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_maintenance_requests")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelMaintenanceRequest {
    public enum Priority { LOW, MEDIUM, HIGH, URGENT }
    public enum Status { OPEN, ASSIGNED, IN_PROGRESS, COMPLETED, CANCELLED }

    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "building_id", nullable = false, updatable = false) private UUID buildingId;
    @Column(name = "room_id") private UUID roomId;
    @Column(name = "bed_id") private UUID bedId;
    @Column(name = "title", nullable = false, length = 150) private String title;
    @Column(name = "description", nullable = false, columnDefinition = "TEXT") private String description;
    @Enumerated(EnumType.STRING) @Column(name = "priority", nullable = false, length = 16) @Builder.Default private Priority priority = Priority.MEDIUM;
    @Enumerated(EnumType.STRING) @Column(name = "status", nullable = false, length = 24) @Builder.Default private Status status = Status.OPEN;
    @Column(name = "blocks_capacity", nullable = false) @Builder.Default private Boolean blocksCapacity = false;
    @Column(name = "reported_by", nullable = false, updatable = false) private UUID reportedBy;
    @Column(name = "assigned_to") private UUID assignedTo;
    @Column(name = "estimated_cost", precision = 12, scale = 2) private BigDecimal estimatedCost;
    @Column(name = "actual_cost", precision = 12, scale = 2) private BigDecimal actualCost;
    @Column(name = "resolution_notes", columnDefinition = "TEXT") private String resolutionNotes;
    @Column(name = "completed_by") private UUID completedBy;
    @Column(name = "completed_at") private Instant completedAt;
    @Column(name = "cleared_for_use", nullable = false) @Builder.Default private Boolean clearedForUse = false;
    @Column(name = "cleared_by") private UUID clearedBy;
    @Column(name = "cleared_at") private Instant clearedAt;
    @Version @Column(name = "version", nullable = false) @Builder.Default private Long version = 0L;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    @PrePersist void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (priority == null) priority = Priority.MEDIUM;
        if (status == null) status = Status.OPEN;
        if (blocksCapacity == null) blocksCapacity = false;
        if (clearedForUse == null) clearedForUse = false;
        if (version == null) version = 0L;
    }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
}
