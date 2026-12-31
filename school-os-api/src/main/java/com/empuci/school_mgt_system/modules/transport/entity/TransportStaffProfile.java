package com.empuci.school_mgt_system.modules.transport.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transport_staff_profiles")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class TransportStaffProfile {

    public enum StaffRoleType { DRIVER, ATTENDANT, DUAL_DRIVER_ATTENDANT }
    public enum EmploymentType { SCHOOL_EMPLOYED, CONTRACTED }
    public enum Status { ACTIVE, SUSPENDED, INACTIVE, TERMINATED }

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "home_branch_id", nullable = false)
    private UUID homeBranchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "staff_role_type", nullable = false, length = 32)
    private StaffRoleType staffRoleType;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", nullable = false, length = 24)
    private EmploymentType employmentType;

    @Column(name = "provider_id")
    private UUID providerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    @Builder.Default
    private Status status = Status.ACTIVE;

    @Column(name = "employee_reference", length = 60)
    private String employeeReference;

    @Column(name = "emergency_contact_name", length = 150)
    private String emergencyContactName;

    @Column(name = "emergency_contact_phone", length = 60)
    private String emergencyContactPhone;

    private String notes;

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
