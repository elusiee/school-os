package com.empuci.school_mgt_system.modules.transport.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "transport_gps_devices")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TransportGpsDevice {

    public enum DeviceType { DEDICATED_TRACKER, DRIVER_PHONE_APP }
    public enum Status { REGISTERED, ACTIVE, INACTIVE, REVOKED, RETIRED }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "branch_id")
    private UUID branchId;

    @Column(name = "provider_id")
    private UUID providerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "device_type", nullable = false, length = 24)
    private DeviceType deviceType;

    @Column(name = "vendor_code", length = 60)
    private String vendorCode;

    @Column(name = "device_identifier", nullable = false, length = 120)
    private String deviceIdentifier;

    @Column(nullable = false, length = 150)
    private String label;

    @Column(name = "credential_key_id", length = 120)
    private String credentialKeyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    @Builder.Default
    private Status status = Status.REGISTERED;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    @Builder.Default
    private Map<String, Object> metadata = Map.of();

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
        if (metadata == null) metadata = Map.of();
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
