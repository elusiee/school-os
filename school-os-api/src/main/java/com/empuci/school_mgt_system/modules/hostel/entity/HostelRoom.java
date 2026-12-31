package com.empuci.school_mgt_system.modules.hostel.entity;

import com.empuci.school_mgt_system.modules.hostel.enums.HostelGenderPolicy;
import com.empuci.school_mgt_system.modules.hostel.enums.RoomOperationalStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_rooms")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelRoom {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private UUID branchId;

    @Column(name = "building_id", nullable = false, updatable = false)
    private UUID buildingId;

    @Column(name = "block_id", nullable = false, updatable = false)
    private UUID blockId;

    @Column(name = "floor_id", nullable = false, updatable = false)
    private UUID floorId;

    @Column(name = "room_number", nullable = false, length = 40)
    private String roomNumber;

    @Column(name = "room_type", nullable = false, length = 40)
    @Builder.Default
    private String roomType = "DORMITORY";

    @Enumerated(EnumType.STRING)
    @Column(name = "gender_policy", length = 16)
    private HostelGenderPolicy genderPolicy;

    @Column(name = "declared_capacity", nullable = false)
    @Builder.Default
    private Integer declaredCapacity = 0;

    @Column(name = "accessible", nullable = false)
    @Builder.Default
    private Boolean accessible = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "operational_status", nullable = false, length = 24)
    @Builder.Default
    private RoomOperationalStatus operationalStatus = RoomOperationalStatus.ACTIVE;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (roomType == null || roomType.isBlank()) roomType = "DORMITORY";
        if (declaredCapacity == null) declaredCapacity = 0;
        if (accessible == null) accessible = false;
        if (operationalStatus == null) operationalStatus = RoomOperationalStatus.ACTIVE;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
