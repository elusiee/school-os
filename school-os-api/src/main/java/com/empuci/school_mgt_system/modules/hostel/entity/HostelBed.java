package com.empuci.school_mgt_system.modules.hostel.entity;

import com.empuci.school_mgt_system.modules.hostel.enums.BedStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "hostel_beds")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class HostelBed {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false, updatable = false)
    private UUID branchId;

    @Column(name = "room_id", nullable = false, updatable = false)
    private UUID roomId;

    @Column(name = "bed_code", nullable = false, length = 40)
    private String bedCode;

    @Column(name = "bed_label", length = 100)
    private String bedLabel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    @Builder.Default
    private BedStatus status = BedStatus.AVAILABLE;

    @Column(name = "accessible", nullable = false)
    @Builder.Default
    private Boolean accessible = false;

    @Column(name = "notes", length = 500)
    private String notes;

    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    private Long version = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
        if (status == null) status = BedStatus.AVAILABLE;
        if (accessible == null) accessible = false;
        if (version == null) version = 0L;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
