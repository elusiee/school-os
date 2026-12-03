package com.empuci.school_mgt_system.modules.gate.entity;

import com.empuci.school_mgt_system.modules.gate.enums.PickupReleaseMethod;
import com.empuci.school_mgt_system.modules.gate.enums.PickupReleaseStatus;
import com.empuci.school_mgt_system.modules.identity.entity.User;
import com.empuci.school_mgt_system.modules.organization.entity.Branch;
import com.empuci.school_mgt_system.modules.organization.entity.Organization;
import com.empuci.school_mgt_system.security.TenantEntityListener;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pickup_release_records")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EntityListeners(TenantEntityListener.class)
public class PickupReleaseRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id", nullable = false)
    @JsonIgnore
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "branch_id", nullable = false)
    @JsonIgnore
    private Branch branch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "gate_event_id", nullable = false)
    @JsonIgnore
    private GateEvent gateEvent;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "authorization_id", nullable = false)
    @JsonIgnore
    private PickupAuthorization authorization;

    @Column(name = "collector_id")
    private UUID collectorId;

    @Column(name = "collector_name", nullable = false, length = 150)
    private String collectorName;

    @Column(name = "collector_verification_method", nullable = false, length = 30)
    private String collectorVerificationMethod;

    @Column(name = "release_method", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private PickupReleaseMethod releaseMethod = PickupReleaseMethod.PICKUP_CODE;

    @Column(name = "release_time", nullable = false)
    private Instant releaseTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recording_staff_id", nullable = false)
    @JsonIgnore
    private User recordingStaff;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "status", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private PickupReleaseStatus status = PickupReleaseStatus.COMPLETED;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
