package com.empuci.school_mgt_system.modules.transport.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transport_vehicles")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TransportVehicle {

    public enum OwnershipType { SCHOOL_OWNED, PROVIDER_OWNED }
    public enum VehicleType { BUS, MINIBUS, COASTER, VAN, CAR, ACCESSIBLE_VAN, OTHER }
    public enum FuelType { PETROL, DIESEL, ELECTRIC, HYBRID, CNG, OTHER }
    public enum Status { ACTIVE, MAINTENANCE, OUT_OF_SERVICE, RETIRED }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "home_branch_id", nullable = false)
    private UUID homeBranchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "ownership_type", nullable = false, length = 24)
    private OwnershipType ownershipType;

    @Column(name = "provider_id")
    private UUID providerId;

    @Column(name = "registration_number", nullable = false, length = 60)
    private String registrationNumber;

    @Column(name = "fleet_code", length = 40)
    private String fleetCode;

    @Column(name = "vin_or_chassis", length = 80)
    private String vinOrChassis;

    @Column(length = 80)
    private String make;

    @Column(length = 80)
    private String model;

    @Column(name = "model_year")
    private Integer modelYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", nullable = false, length = 24)
    @Builder.Default
    private VehicleType vehicleType = VehicleType.BUS;

    @Column(name = "seating_capacity", nullable = false)
    private Integer seatingCapacity;

    @Column(nullable = false)
    @Builder.Default
    private Boolean accessible = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "fuel_type", length = 24)
    private FuelType fuelType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    @Builder.Default
    private Status status = Status.ACTIVE;

    private String notes;

    @Version
    private Long version;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "updated_by")
    private UUID updatedBy;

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
