package com.empuci.school_mgt_system.modules.hostel.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_inspections")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelInspection {
    public enum Outcome { PASS, FAIL, NEEDS_ATTENTION }

    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "organization_id", nullable = false, updatable = false) private UUID organizationId;
    @Column(name = "branch_id", nullable = false, updatable = false) private UUID branchId;
    @Column(name = "building_id", nullable = false, updatable = false) private UUID buildingId;
    @Column(name = "room_id", updatable = false) private UUID roomId;
    @Column(name = "bed_id", updatable = false) private UUID bedId;
    @Column(name = "inspection_type", nullable = false, length = 40, updatable = false) private String inspectionType;
    @Enumerated(EnumType.STRING) @Column(name = "outcome", nullable = false, length = 24, updatable = false) private Outcome outcome;
    @Column(name = "findings", columnDefinition = "TEXT", updatable = false) private String findings;
    @Column(name = "inspected_by", nullable = false, updatable = false) private UUID inspectedBy;
    @Column(name = "inspected_at", nullable = false, updatable = false) private Instant inspectedAt;
    @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;

    @PrePersist void onCreate() {
        Instant now = Instant.now();
        if (inspectedAt == null) inspectedAt = now;
        if (createdAt == null) createdAt = now;
    }
}
