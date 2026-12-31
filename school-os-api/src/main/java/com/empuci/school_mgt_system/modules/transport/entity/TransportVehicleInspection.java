package com.empuci.school_mgt_system.modules.transport.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "transport_vehicle_inspections")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TransportVehicleInspection {

    public enum InspectionType { PRE_TRIP, PERIODIC, ROADWORTHINESS, SAFETY_AUDIT, POST_MAINTENANCE }
    public enum Result { PASS, PASS_WITH_ADVISORY, FAIL }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "inspection_type", nullable = false, length = 32)
    private InspectionType inspectionType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Result result;

    @Column(name = "inspected_at", nullable = false)
    private Instant inspectedAt;

    @Column(name = "inspector_user_id")
    private UUID inspectorUserId;

    @Column(name = "odometer_km")
    private Integer odometerKm;

    @Column(name = "next_due_date")
    private LocalDate nextDueDate;

    @Column(name = "blocks_operation", nullable = false)
    @Builder.Default
    private Boolean blocksOperation = false;

    private String findings;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (inspectedAt == null) inspectedAt = now;
        if (createdAt == null) createdAt = now;
    }
}
