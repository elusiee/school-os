package com.empuci.school_mgt_system.modules.transport.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "transport_route_stops")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TransportRouteStop {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "branch_id", nullable = false)
    private UUID branchId;

    @Column(name = "route_revision_id", nullable = false)
    private UUID routeRevisionId;

    @Column(name = "stop_sequence", nullable = false)
    private Integer stopSequence;

    @Column(name = "stop_code", nullable = false, length = 40)
    private String stopCode;

    @Column(name = "stop_name", nullable = false, length = 160)
    private String stopName;

    @Column(name = "location_label", length = 250)
    private String locationLabel;

    @Column(length = 400)
    private String address;

    @Column(precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "pickup_eligible", nullable = false)
    @Builder.Default
    private Boolean pickupEligible = true;

    @Column(name = "dropoff_eligible", nullable = false)
    @Builder.Default
    private Boolean dropoffEligible = true;

    @Column(name = "planned_am_time")
    private LocalTime plannedAmTime;

    @Column(name = "planned_pm_time")
    private LocalTime plannedPmTime;

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean isActive = true;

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
