package com.empuci.school_mgt_system.modules.grading.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/** School-level policy controlling whether parents can view report cards with outstanding fees. */
@Entity
@Table(name = "rc_fee_access_policies")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReportCardFeeAccessPolicy {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, unique = true)
    private UUID organizationId;

    @Builder.Default
    @Column(name = "allow_part_payment_access", nullable = false)
    private boolean allowPartPaymentAccess = true;

    @Builder.Default
    @Column(name = "allow_owing_school_fees", nullable = false)
    private boolean allowOwingSchoolFees = true;

    @Builder.Default
    @Column(name = "allow_owing_other_fees", nullable = false)
    private boolean allowOwingOtherFees = true;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
