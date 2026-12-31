package com.empuci.school_mgt_system.modules.transport.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "transport_vehicle_maintenance_records")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TransportVehicleMaintenanceRecord {

    public enum MaintenanceType { PREVENTIVE, CORRECTIVE, BREAKDOWN_REPAIR, INSPECTION_FOLLOWUP, RECALL }
    public enum Severity { LOW, MEDIUM, HIGH, CRITICAL }
    public enum Status { REPORTED, SCHEDULED, IN_PROGRESS, COMPLETED, CANCELLED }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "maintenance_type", nullable = false, length = 32)
    private MaintenanceType maintenanceType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    @Builder.Default
    private Severity severity = Severity.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    @Builder.Default
    private Status status = Status.REPORTED;

    @Column(name = "blocks_operation", nullable = false)
    @Builder.Default
    private Boolean blocksOperation = false;

    @Column(name = "cleared_for_use", nullable = false)
    @Builder.Default
    private Boolean clearedForUse = false;

    @Column(nullable = false, length = 400)
    private String summary;

    private String details;

    @Column(name = "scheduled_date")
    private LocalDate scheduledDate;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "resolution_notes")
    private String resolutionNotes;

    @Column(name = "reported_by")
    private UUID reportedBy;

    @Column(name = "cleared_by")
    private UUID clearedBy;

    @Column(name = "cleared_at")
    private Instant clearedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
