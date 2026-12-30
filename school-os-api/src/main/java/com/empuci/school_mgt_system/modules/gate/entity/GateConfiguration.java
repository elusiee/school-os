package com.empuci.school_mgt_system.modules.gate.entity;

import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.TenantEntityListener;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "gate_configurations")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EntityListeners(TenantEntityListener.class)
public class GateConfiguration {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id", nullable = false)
    private Branch branch;

    @Column(name = "arrival_start_time", nullable = false)
    private LocalTime arrivalStartTime;

    @Column(name = "expected_arrival_time", nullable = false)
    private LocalTime expectedArrivalTime;

    @Column(name = "grace_period_minutes", nullable = false)
    private Integer gracePeriodMinutes = 15;

    @Column(name = "dismissal_time", nullable = false)
    private LocalTime dismissalTime;

    @Column(name = "early_departure_minutes", nullable = false)
    private Integer earlyDepartureMinutes = 60;

    @Column(name = "pickup_verification_required", nullable = false)
    private Boolean pickupVerificationRequired = true;

    @Column(name = "self_dismissal_enabled", nullable = false)
    @Builder.Default
    private Boolean selfDismissalEnabled = false;

    @Column(name = "parent_self_dismissal_management_enabled", nullable = false)
    @Builder.Default
    private Boolean parentSelfDismissalManagementEnabled = false;

    @Column(name = "school_self_dismissal_management_enabled", nullable = false)
    @Builder.Default
    private Boolean schoolSelfDismissalManagementEnabled = false;

    @Column(name = "self_dismissal_minimum_age")
    private Short selfDismissalMinimumAge;

    @Column(name = "self_dismissal_maximum_age")
    private Short selfDismissalMaximumAge;

    @Column(name = "pickup_credential_ttl_minutes", nullable = false)
    private Integer pickupCredentialTtlMinutes = 30;

    @Column(name = "pickup_credential_code_length", nullable = false)
    @Builder.Default
    private Integer pickupCredentialCodeLength = 6;

    @Column(name = "pickup_credential_secret_length", nullable = false)
    @Builder.Default
    private Integer pickupCredentialSecretLength = 6;

    @Column(name = "collector_verification_required", nullable = false)
    private Boolean collectorVerificationRequired = true;

    @Column(name = "parent_notifications_enabled", nullable = false)
    private Boolean parentNotificationsEnabled = true;

    @Column(name = "exceptional_release_policy", nullable = false, length = 20)
    private String exceptionalReleasePolicy = "STAFF_ONLY";

    @Column(name = "school_day_start_time", nullable = false)
    private LocalTime schoolDayStartTime = LocalTime.of(7, 0);

    @Column(name = "school_day_end_time", nullable = false)
    private LocalTime schoolDayEndTime = LocalTime.of(15, 0);

    @Column(name = "is_active", nullable = false)
    private Boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
